package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws nebulae, star clusters and galaxies (Phase 9) from the same spot in vanilla's sky pass as the stars.
 *
 * Plain idea: every frame we check which objects are on screen and should show (naked-eye ones always at night,
 * as dim little smudges; the rest only through the spyglass). Each gets a pixel-art picture ({@link DeepSkyPainter})
 * painted for the current zoom and for which way north points on screen. Painting happens on a helper thread, so
 * zooming never stalls a frame; until a new picture is ready the old one keeps showing. Pictures are drawn as
 * upright squares, NEAREST-sampled like the planets.
 */
public final class DeepSkyRenderer {
	static final int MAX_QUADS = 128;
	private static final int VERTEX_SIZE = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
	/** Texel size in design pixels (1440p). playtest, 2026-11-25: 3 px, like a vanilla star's pixel. */
	private static final float TEXEL_PIXELS = 3.0F;
	/** Scale steps: a picture is repainted once the zoom has moved 1/5 of a doubling. */
	private static final float SCALE_STEPS_PER_DOUBLING = 5.0F;
	/** Repaint when north on screen has turned more than this. */
	private static final double ANGLE_STEP = Math.toRadians(1.5);
	/** A view counts as scoped (pictures for every object) from this scope level. */
	private static final float SCOPED_LEVEL = 0.5F;
	/** Naked-eye smudges: only the brightest bands (the Magellanic Clouds lean on the Milky Way map's own glow). */
	private static final float NAKED_GAIN = 0.55F;
	private static final float CLOUD_NAKED_GAIN = 0.3F;
	/** Overall picture brightness (additive), before the setting. */
	private static final float BRIGHTNESS = 0.85F;
	/** Pictures not drawn for this long are freed. */
	private static final long FORGET_NANOS = 20_000_000_000L;

	private static final ExecutorService PAINTER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Real Night Sky deep-sky painter");
		t.setDaemon(true);
		return t;
	});

	/** Something drawn this frame, for clicks and the selection marker. */
	public record Shown(Entry entry, double[] worldDir, double radiusRadians) {}

	/** One object's picture on the GPU and what it was painted for. */
	private static final class Sprite {
		final Identifier id;
		@Nullable DynamicTexture texture;
		int size;
		DeepSkyPainter.@Nullable Request painted;
		@Nullable CompletableFuture<DeepSkyPainter.Picture> job;
		DeepSkyPainter.@Nullable Request jobRequest;
		long lastUsed;

		Sprite(Entry entry) {
			this.id = RealNightSkyClient.id("dynamic/dso_" + entry.id());
		}
	}

	private static @Nullable GpuBuffer buffer;
	private static final Map<String, Sprite> sprites = new HashMap<>();
	private static final List<Sprite> drawnSprites = new ArrayList<>();
	private static final List<Shown> shown = new ArrayList<>();
	private static int quads;
	/** Stars inside pictures, drawn as star squares (playtest, 2026-11-25: painted ones shrank while zooming). */
	private static @Nullable GpuBuffer sparkleBuffer;
	private static int sparkleCapacity;
	private static int sparkleQuads;
	/** Sparkle size in design pixels before the zoom growth (a faint catalog star is 3). */
	private static final float SPARKLE_PIXELS = 1.6F;
	private static final float BIG_SPARKLE_PIXELS = 2.6F;

	private DeepSkyRenderer() {}

	/**
	 * Before the sky pass (uploads allowed): decides what shows, collects finished paintings, starts new ones, and
	 * writes this frame's quads.
	 *
	 * @param forward camera look direction (world)
	 * @param fovRadians vertical field of view
	 * @param heightFactor 0 on the ground .. 1 at the mountaintop bonus, from eye height only (the spyglass doesn't raise it)
	 * @param sizeScale  star size scale this frame (resolution × zoom growth), for the sparkles
	 */
	static void prepare(DeepSkyCatalog catalog, Mat3 toWorld, org.joml.Vector3fc forward, float fovRadians, float unitsPerPixel,
			float baseSizeScale, float sizeScale, float scopeLevel, float gain, float duskLimit, float heightFactor, boolean sqrt) {
		quads = 0;
		sparkleQuads = 0;
		shown.clear();
		drawnSprites.clear();
		RealNightSkyConfig config = RealNightSkyConfig.get();
		if (!config.showDeepSky) {
			return;
		}
		if (buffer == null) {
			buffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky deep sky", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
				(long) MAX_QUADS * 4 * VERTEX_SIZE);
		}
		boolean scoped = scopeLevel >= SCOPED_LEVEL;
		float scopeFade = Math.min(1.0F, Math.max(0.0F, (scopeLevel - SCOPED_LEVEL) * 4.0F));
		double pxPerRadian = SpriteWriter.RADIUS / unitsPerPixel;
		double pxPerArcmin = pxPerRadian / 3437.747;
		float texelPx = Math.max(2.0F, Math.round(TEXEL_PIXELS * baseSizeScale));
		float wanted = (float) (texelPx / pxPerArcmin);
		// Quantize the scale so pictures repaint in steps, not every frame of a zoom.
		float scaleStep = (float) Math.pow(2.0, Math.floor(Math.log(wanted) / Math.log(2.0) * SCALE_STEPS_PER_DOUBLING) / SCALE_STEPS_PER_DOUBLING);
		double viewCos = Math.cos(Math.min(Math.PI / 2, fovRadians * 1.1));
		double[] pole = toWorld.apply(0, 0, 1);
		long now = System.nanoTime();
		float brightness = BRIGHTNESS * config.deepSkyBrightness / 100.0F;
		if (sparkleBuffer == null) {
			sparkleCapacity = 0;
			for (Entry e : catalog.entries) {
				if (DeepSkyPainter.draws(e.painter())) {
					sparkleCapacity += DeepSkyPainter.maxSparkles(e.painter(), e.major(), e.minor(), e.positionAngle());
				}
			}
			sparkleCapacity = Math.max(1, sparkleCapacity);
			sparkleBuffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky deep-sky stars", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
				(long) sparkleCapacity * 4 * VERTEX_SIZE);
		}
		List<Object[]> withSparkles = new ArrayList<>();

		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(MAX_QUADS * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			SpriteWriter w = HorizonFade.world(new SpriteWriter(builder, sqrt, unitsPerPixel, 1.0F));
			for (Entry e : catalog.entries) {
				if (!DeepSkyPainter.draws(e.painter()) || quads >= MAX_QUADS) {
					continue;
				}
				if (!scoped && !e.nakedEye()) {
					continue;
				}
				double[] dir = toWorld.apply(e.direction()[0], e.direction()[1], e.direction()[2]);
				// Quick reject far off screen before working out the drawn size (Phase 16: ~725 objects a frame). The margin
				// covers any boost: a boosted picture is only ~24 texels, and real sizes are at most the major axis.
				double quick = dir[0] * forward.x() + dir[1] * forward.y() + dir[2] * forward.z();
				if (quick < Math.cos(Math.min(Math.PI, Math.acos(viewCos) + Math.toRadians((e.major() + 60.0F * wanted) / 60.0)))) {
					continue;
				}
				float radiusArcmin = DeepSkyPainter.drawnRadiusArcmin(e.painter(), e.major(), e.minor(), e.positionAngle(), scaleStep);
				double radiusRad = Math.toRadians(radiusArcmin / 60.0);
				double cos = dir[0] * forward.x() + dir[1] * forward.y() + dir[2] * forward.z();
				if (cos < Math.cos(Math.acos(viewCos) + radiusRad)) {
					continue; // off screen
				}
				// How it fades in at dusk (and out at dawn): like a star of its brightness, but big faint glows need a dark sky.
				float shown = StarVisibility.duskVisibility(DeepSkyVisibility.twilightMagnitude(e.magnitude(), e.major(), e.minor(), gain), duskLimit);
				if (!e.nakedEye()) {
					shown *= scopeFade;
				}
				// Faint from the ground, brighter from mountaintops; big ones (the Magellanic Clouds) stay dimmer.
				shown *= DeepSkyVisibility.level(e.major(), heightFactor, scoped) * DeepSkyVisibility.faintness(e.magnitude(), e.major(), e.minor())
					* (e.redGlow() ? DeepSkyVisibility.RED_GLOW : 1.0F);
				if (shown <= 0.01F) {
					continue;
				}
				float paintGain = scoped ? 1.0F : (e.id().endsWith("mc") ? CLOUD_NAKED_GAIN : NAKED_GAIN);
				// North and east on screen, as unit vectors in the quad's axes (x right, y up).
				Vector3f[] axes = SpriteWriter.screenAxes((float) dir[0], (float) dir[1], (float) dir[2]);
				double[] north = tangentNorth(dir, pole);
				double[] east = cross(north, dir);
				double nX = dot(north, axes[0]), nY = dot(north, axes[1]);
				double eX = dot(east, axes[0]), eY = dot(east, axes[1]);
				double angle = Math.round(Math.atan2(nX, nY) / ANGLE_STEP) * ANGLE_STEP;
				boolean mirrored = eX * nY - nX * eY < 0;
				float nx = (float) Math.sin(angle), ny = (float) Math.cos(angle);
				float ex = mirrored ? -ny : ny, ey = mirrored ? nx : -nx;
				float scale = DeepSkyPainter.fitScale(e.painter(), e.major(), e.minor(), e.positionAngle(), scaleStep);
				int windowSize = 0, offsetX = 0, offsetY = 0;
				if (scoped && scale > scaleStep * 1.001F) {
					// Phase 13: too big for one picture at this zoom (the LMC from 40×, Andromeda at 80×). Rather than
					// let the texels grow, paint only the part around the view, at the true 3 px texels.
					scale = scaleStep;
					windowSize = windowTexels(texelPx);
					int[] offset = windowOffset(forward, dir, axes, scale, windowSize, radiusArcmin);
					offsetX = offset[0];
					offsetY = offset[1];
				}
				DeepSkyPainter.Request request = new DeepSkyPainter.Request(e.painter(), e.major(), e.minor(), e.positionAngle(), scale,
					ex, ey, nx, ny, paintGain, sqrt, windowSize, offsetX, offsetY);
				if (scoped) {
					withSparkles.add(new Object[] {e, dir, east, north, brightness * shown, scale});
				}
				Sprite sprite = sprites.computeIfAbsent(e.id(), k -> new Sprite(e));
				sprite.lastUsed = now;
				collect(sprite);
				if (sprite.job == null && !request.equals(sprite.painted)) {
					sprite.jobRequest = request;
					sprite.job = CompletableFuture.supplyAsync(() -> DeepSkyPainter.paint(request), PAINTER).exceptionally(t -> {
						RealNightSkyClient.LOGGER.error("Couldn't paint {}", e.id(), t);
						return null;
					});
				}
				DeepSkyPainter.Request painted = sprite.painted;
				if (sprite.texture == null || painted == null) {
					shown(e, dir, radiusRad);
					continue;
				}
				// Draw the picture at the scale it was painted for (it may lag the zoom by a frame or two); a window is
				// drawn centered where it was cut from.
				float sidePx = (float) (sprite.size * painted.arcminPerTexel() * pxPerArcmin);
				double[] at = dir;
				if (painted.windowSize() > 0) {
					double k = painted.arcminPerTexel() * Math.PI / 10800.0;
					double ax = painted.offsetX() * k, ay = painted.offsetY() * k;
					double[] c = {dir[0] + ax * axes[0].x() + ay * axes[1].x(), dir[1] + ax * axes[0].y() + ay * axes[1].y(),
						dir[2] + ax * axes[0].z() + ay * axes[1].z()};
					double length = Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]);
					at = new double[] {c[0] / length, c[1] / length, c[2] / length};
				}
				w.image((float) at[0], (float) at[1], (float) at[2], sidePx, sidePx, brightness * shown, 0xFFFFFF);
				quads++;
				drawnSprites.add(sprite);
				shown(e, dir, radiusRad);
			}
			try (MeshData mesh = builder.build()) {
				if (mesh != null) {
					RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(0, mesh.vertexBuffer().remaining()), mesh.vertexBuffer());
				}
			}
		}
		writeSparkles(withSparkles, unitsPerPixel, sizeScale, sqrt);
		forgetOld(now);
	}

	/** Largest window (texels) painted for an object bigger than the screen (Phase 13). */
	static final int WINDOW_MAX = 1536;
	/** The window covers the screen's diagonal this many times over, so it still fills the view between re-centerings. */
	private static final float WINDOW_MARGIN = 1.4F;

	/** Window size in texels for this screen: its diagonal plus a margin, a multiple of 8 (quarter steps stay even). */
	static int windowTexels(float texelPx) {
		Minecraft minecraft = Minecraft.getInstance();
		double diagonal = Math.hypot(minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
		int texels = (int) Math.ceil(diagonal / Math.max(1.0F, texelPx) * WINDOW_MARGIN);
		return Math.min(WINDOW_MAX, (texels + 7) / 8 * 8);
	}

	/**
	 * Where to center the window: the view's center, in texels from the object's center along the picture's screen
	 * axes, rounded to a quarter of the window so it's repainted only after the view has moved that far, and kept
	 * within the object.
	 */
	static int[] windowOffset(org.joml.Vector3fc forward, double[] dir, Vector3f[] axes, float arcminPerTexel, int windowSize,
			float radiusArcmin) {
		double toward = forward.x() * dir[0] + forward.y() * dir[1] + forward.z() * dir[2];
		if (toward < 0.05) {
			return new int[] {0, 0};
		}
		double radiansPerTexel = arcminPerTexel * Math.PI / 10800.0;
		double x = (forward.x() * axes[0].x() + forward.y() * axes[0].y() + forward.z() * axes[0].z()) / toward / radiansPerTexel;
		double y = (forward.x() * axes[1].x() + forward.y() * axes[1].y() + forward.z() * axes[1].z()) / toward / radiansPerTexel;
		int step = windowSize / 4;
		double limit = radiusArcmin / arcminPerTexel;
		x = Math.max(-limit, Math.min(limit, x));
		y = Math.max(-limit, Math.min(limit, y));
		return new int[] {(int) Math.round(x / step) * step, (int) Math.round(y / step) * step};
	}

	/**
	 * The stars inside this frame's pictures, as star squares at their true places on the sky, each at its own
	 * rotation, sized with the zoom like every other star.
	 */
	private static void writeSparkles(List<Object[]> objects, float unitsPerPixel, float sizeScale, boolean sqrt) {
		GpuBuffer target = sparkleBuffer;
		if (objects.isEmpty() || target == null) {
			return;
		}
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(sparkleCapacity * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			SpriteWriter w = HorizonFade.world(new SpriteWriter(builder, sqrt, unitsPerPixel, sizeScale));
			double radiansPerArcmin = Math.PI / 10800.0;
			for (Object[] o : objects) {
				Entry e = (Entry) o[0];
				double[] dir = (double[]) o[1], east = (double[]) o[2], north = (double[]) o[3];
				float level = (Float) o[4];
				float[] s = DeepSkyPainter.sparkles(e.painter(), e.major(), e.minor(), e.positionAngle(), (Float) o[5]);
				for (int k = 0; k + 4 < s.length && sparkleQuads < sparkleCapacity; k += 5) {
					// Picture x is west, y south: east = −x, north = −y (arcminutes).
					double de = -s[k] * radiansPerArcmin, dn = -s[k + 1] * radiansPerArcmin;
					float x = (float) (dir[0] + de * east[0] + dn * north[0]);
					float y = (float) (dir[1] + de * east[1] + dn * north[1]);
					float z = (float) (dir[2] + de * east[2] + dn * north[2]);
					float side = s[k + 2] > 0.5F ? BIG_SPARKLE_PIXELS : SPARKLE_PIXELS;
					int h = (k / 5 + 1) * 0x9E3779B1 ^ e.id().hashCode();
					h ^= h >>> 15;
					float angle = (h & 0xFFFF) / 65536.0F * (float) (Math.PI / 2);
					w.rect(x, y, z, side, side, angle, level * s[k + 4], (int) s[k + 3]);
					sparkleQuads++;
				}
			}
			try (MeshData mesh = builder.build()) {
				if (mesh != null) {
					RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target.slice(0, mesh.vertexBuffer().remaining()), mesh.vertexBuffer());
				} else {
					sparkleQuads = 0;
				}
			}
		}
	}

	static @Nullable GpuBuffer sparkleBuffer() {
		return sparkleBuffer;
	}

	static int sparkleQuads() {
		return sparkleQuads;
	}

	static int sparkleCapacity() {
		return sparkleCapacity;
	}

	private static void shown(Entry e, double[] dir, double radiusRad) {
		shown.add(new Shown(e, dir, radiusRad));
	}

	/** Uploads a finished painting (render thread). */
	private static void collect(Sprite sprite) {
		CompletableFuture<DeepSkyPainter.Picture> job = sprite.job;
		if (job == null || !job.isDone()) {
			return;
		}
		sprite.job = null;
		DeepSkyPainter.Picture picture = job.getNow(null);
		if (picture == null) {
			sprite.painted = sprite.jobRequest; // don't retry a failing paint every frame
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (sprite.texture == null || sprite.size != picture.size()) {
			minecraft.getTextureManager().release(sprite.id);
			sprite.texture = new DynamicTexture(() -> "Real Night Sky " + sprite.id.getPath(), picture.size(), picture.size(), true);
			minecraft.getTextureManager().register(sprite.id, sprite.texture);
			sprite.size = picture.size();
		}
		NativeImage image = sprite.texture.getPixels();
		if (image == null) {
			return;
		}
		int size = picture.size();
		int[] pixels = picture.pixels();
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, pixels[y * size + x]);
			}
		}
		sprite.texture.upload();
		sprite.painted = sprite.jobRequest;
	}

	private static void forgetOld(long now) {
		sprites.values().removeIf(s -> {
			if (now - s.lastUsed > FORGET_NANOS && s.job == null) {
				Minecraft.getInstance().getTextureManager().release(s.id);
				return true;
			}
			return false;
		});
	}

	/** North along the sky at {@code dir}: the pole's direction with the part along {@code dir} removed. */
	private static double[] tangentNorth(double[] dir, double[] pole) {
		double k = dot(pole, dir);
		double[] n = {pole[0] - k * dir[0], pole[1] - k * dir[1], pole[2] - k * dir[2]};
		double len = Math.sqrt(dot(n, n));
		if (len < 1e-9) {
			return new double[] {0, 1, 0};
		}
		return new double[] {n[0] / len, n[1] / len, n[2] / len};
	}

	private static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	private static double dot(double[] a, Vector3f b) {
		return a[0] * b.x + a[1] * b.y + a[2] * b.z;
	}

	private static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static @Nullable GpuBuffer buffer() {
		return buffer;
	}

	static int quads() {
		return quads;
	}

	/** The texture of the {@code i}-th quad this frame. */
	static @Nullable DynamicTexture texture(int i) {
		return drawnSprites.get(i).texture;
	}

	/** Objects on screen this frame (including ones still waiting for their first picture). */
	public static List<Shown> shown() {
		return shown;
	}

	public static @Nullable Shown shown(Entry entry) {
		for (Shown s : shown) {
			if (s.entry() == entry) {
				return s;
			}
		}
		return null;
	}

	static void close() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
		if (sparkleBuffer != null) {
			sparkleBuffer.close();
			sparkleBuffer = null;
		}
		sparkleQuads = 0;
		for (Sprite sprite : sprites.values()) {
			Minecraft.getInstance().getTextureManager().release(sprite.id);
		}
		sprites.clear();
		drawnSprites.clear();
		shown.clear();
	}
}
