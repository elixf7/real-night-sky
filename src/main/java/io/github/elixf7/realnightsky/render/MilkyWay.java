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
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.jspecify.annotations.Nullable;

/**
 * The Milky Way (Phase 9): NASA's all-sky map with the stars taken out, as a faint glow, plus "star dust".
 *
 * Plain idea: the glow is a picture wrapped around the inside of the sky sphere (built once, in the stars' own frame,
 * so it turns with them), drawn softly and faintly. To make it belong with the mod's pixel look (playtest, 2026-11-25:
 * worried a smooth glow would look out of place), 60,000 tiny squares in the stars' own style are sprinkled where the
 * band is brightest, so up close it's visibly made of the same little stars. Through the spyglass the glow dims and
 * the dust grows, like the real Milky Way breaking up into stars. Low in the sky it fades (more air to look through).
 */
final class MilkyWay {
	private static final String TEXTURE = "/assets/realnightsky/textures/sky/milky_way.png";
	private static final String DUST = "/assets/realnightsky/data/milky_way_dust.bin";
	/** Sphere grid: RA columns and Dec rows. */
	private static final int COLUMNS = 96;
	private static final int ROWS = 48;
	static final int GLOW_QUADS = COLUMNS * ROWS;
	private static final int VERTEX_SIZE = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
	/** Glow level at full strength: the brightest texel adds this much light (faint by design). */
	static final float GLOW_LEVEL = 0.26F;
	/** Through the spyglass the glow drops to this fraction; the dust takes over. */
	static final float SCOPED_GLOW = 0.35F;
	/** With a horizon fade on, rebuild the dust this often so the fade follows the turning sky. */
	private static final long DUST_FADE_NANOS = 1_000_000_000L;
	/** Rebuild the per-vertex horizon fade this often. */
	private static final long FADE_NANOS = 250_000_000L;
	private static final float DUST_PIXELS = 2.0F;
	private static final int DUST_COOL = 0xDDE4FF;
	private static final int DUST_WARM = 0xFFE6C4;

	private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Real Night Sky Milky Way dust");
		t.setDaemon(true);
		return t;
	});

	private @Nullable DynamicTexture texture;
	private @Nullable DynamicTexture compensatedTexture;
	private @Nullable GpuBuffer glow;
	/** The sphere grid's points (unit vectors, row by row), worked out once: only their fade changes as the sky turns. */
	private static final double[] GRID_X = new double[(COLUMNS + 1) * (ROWS + 1)];
	private static final double[] GRID_Y = new double[GRID_X.length];
	private static final double[] GRID_Z = new double[GRID_X.length];

	static {
		for (int row = 0; row <= ROWS; row++) {
			for (int col = 0; col <= COLUMNS; col++) {
				double ra = Math.toRadians(180.0 - 360.0 * ((float) col / COLUMNS));
				double dec = Math.toRadians(90.0 - 180.0 * ((float) row / ROWS));
				int i = row * (COLUMNS + 1) + col;
				GRID_X[i] = Math.cos(dec) * Math.cos(ra);
				GRID_Y[i] = Math.cos(dec) * Math.sin(ra);
				GRID_Z[i] = Math.sin(dec);
			}
		}
	}

	/** This write's fade color for each grid point. */
	private final int[] gridColor = new int[GRID_X.length];
	/** "Up" (in equatorial coordinates) the glow's fade was last written for. */
	private double builtUpX = Double.NaN, builtUpY, builtUpZ;
	private long lastFadeNanos;
	private boolean builtSqrt;
	private boolean builtFade;
	private boolean dustFade, pendingFade;
	private long dustBuiltNanos;
	private final float[] dustX, dustY, dustZ, dustLevel, dustAngle;
	private final int[] dustColor;
	private @Nullable GpuBuffer dust;
	private float dustUnitsPerPixel, dustSizeScale;
	private boolean dustSqrt;
	private @Nullable CompletableFuture<ByteBuffer> pending;
	private float pendingUnits, pendingSize;
	private boolean pendingSqrt;
	private boolean failed;

	MilkyWay() {
		float[][] d = readDust();
		dustX = d[0];
		dustY = d[1];
		dustZ = d[2];
		dustLevel = d[3];
		dustAngle = d[4];
		dustColor = new int[dustX.length];
		for (int i = 0; i < dustX.length; i++) {
			dustColor[i] = mix(DUST_COOL, DUST_WARM, d[5][i]);
		}
	}

	/** Reads the dust points (see tools/build_milky_way.py): RA, Dec, level and warmth, packed. */
	private static float[][] readDust() {
		try (InputStream raw = MilkyWay.class.getResourceAsStream(DUST)) {
			if (raw == null) {
				throw new IOException("Missing " + DUST);
			}
			DataInputStream in = new DataInputStream(raw);
			byte[] magic = new byte[4];
			in.readFully(magic);
			int count = Integer.reverseBytes(in.readInt());
			float[][] out = new float[6][count];
			for (int i = 0; i < count; i++) {
				int ra16 = Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
				int dec16 = Short.reverseBytes(in.readShort());
				int level = in.readUnsignedByte();
				int warmth = in.readUnsignedByte();
				double ra = ra16 / 65535.0 * 2 * Math.PI;
				double dec = dec16 / 32767.0 * Math.PI / 2;
				out[0][i] = (float) (Math.cos(dec) * Math.cos(ra));
				out[1][i] = (float) (Math.cos(dec) * Math.sin(ra));
				out[2][i] = (float) Math.sin(dec);
				out[3][i] = level / 255.0F;
				int h = (i + 7) * 0x9E3779B1;
				h ^= h >>> 15;
				out[4][i] = (h & 0xFFFF) / 65536.0F * (float) (Math.PI / 2);
				out[5][i] = warmth / 255.0F;
			}
			return out;
		} catch (IOException e) {
			RealNightSkyClient.LOGGER.error("Couldn't read the Milky Way dust", e);
			return new float[6][0];
		}
	}

	/**
	 * Before the sky pass: textures (first time), the horizon fade (a few times a second) and the dust build for this
	 * zoom. Render thread only.
	 *
	 * @param toWorld this frame's sky matrix (equatorial → world)
	 */
	void prepare(Mat3 toWorld, boolean sqrt, boolean wantDust, float unitsPerPixel, float sizeScale, boolean horizonFade) {
		if (failed) {
			return;
		}
		if (texture == null) {
			try {
				texture = load(false);
				compensatedTexture = load(true);
			} catch (IOException | RuntimeException e) {
				failed = true;
				RealNightSkyClient.LOGGER.error("Couldn't load the Milky Way picture", e);
				return;
			}
		}
		long now = System.nanoTime();
		// The fade only changes when the sky has turned (it stands still while the game is paused or the time is frozen).
		boolean turned = toWorld.get(1, 0) != builtUpX || toWorld.get(1, 1) != builtUpY || toWorld.get(1, 2) != builtUpZ;
		if (glow == null || builtSqrt != sqrt || builtFade != horizonFade || (turned && now - lastFadeNanos > FADE_NANOS)) {
			writeGlow(toWorld, sqrt, horizonFade);
			lastFadeNanos = now;
			builtSqrt = sqrt;
			builtFade = horizonFade;
		}
		CompletableFuture<ByteBuffer> job = pending;
		if (job != null && job.isDone()) {
			pending = null;
			ByteBuffer built = job.getNow(null);
			if (built != null) {
				if (dust != null) {
					dust.close();
				}
				dust = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky Milky Way dust", GpuBuffer.USAGE_VERTEX, built);
				dustUnitsPerPixel = pendingUnits;
				dustSizeScale = pendingSize;
				dustSqrt = pendingSqrt;
				dustFade = pendingFade;
				dustBuiltNanos = now;
			}
		}
		if (wantDust && pending == null && dustX.length > 0 && (dust == null || dustSqrt != sqrt || dustFade != horizonFade
			|| (horizonFade && now - dustBuiltNanos > DUST_FADE_NANOS)
			|| Math.abs(dustUnitsPerPixel * dustSizeScale / (unitsPerPixel * sizeScale) - 1.0F) > 0.03F)) {
			pendingUnits = unitsPerPixel;
			pendingSize = sizeScale;
			pendingSqrt = sqrt;
			pendingFade = horizonFade;
			float[] up = horizonFade ? new float[] {(float) toWorld.get(1, 0), (float) toWorld.get(1, 1), (float) toWorld.get(1, 2)} : null;
			pending = CompletableFuture.supplyAsync(() -> buildDust(unitsPerPixel, sizeScale, sqrt, up), BUILDER)
				.exceptionally(e -> {
					RealNightSkyClient.LOGGER.error("Couldn't build the Milky Way dust", e);
					return null;
				});
		}
	}

	private static DynamicTexture load(boolean sqrt) throws IOException {
		try (InputStream in = MilkyWay.class.getResourceAsStream(TEXTURE)) {
			if (in == null) {
				throw new IOException("Missing " + TEXTURE);
			}
			NativeImage image = NativeImage.read(in);
			if (sqrt) {
				for (int y = 0; y < image.getHeight(); y++) {
					for (int x = 0; x < image.getWidth(); x++) {
						int argb = image.getPixel(x, y);
						image.setPixel(x, y, 0xFF000000 | DeepSkyPainter.sqrtRgb(argb & 0xFFFFFF));
					}
				}
			}
			return new DynamicTexture(() -> sqrt ? "Real Night Sky Milky Way (shader pack)" : "Real Night Sky Milky Way", image);
		}
	}

	/**
	 * The sphere: equatorial grid, texture u running the way NASA's map does (RA 0h in the middle, increasing to the
	 * left), each vertex dimmed by its height above the horizon right now.
	 */
	private void writeGlow(Mat3 toWorld, boolean sqrt, boolean horizonFade) {
		if (glow == null) {
			glow = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky Milky Way", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
				(long) GLOW_QUADS * 4 * VERTEX_SIZE);
		}
		// World "up" in equatorial coordinates: the altitude of a point is its dot product with this.
		double ux = toWorld.get(1, 0), uy = toWorld.get(1, 1), uz = toWorld.get(1, 2);
		builtUpX = ux;
		builtUpY = uy;
		builtUpZ = uz;
		for (int i = 0; i < gridColor.length; i++) {
			// The glow's own fade, as always; where nothing else fades the sky (the Vanilla look), once more on top.
			float fade = StarVisibility.extinction(GRID_X[i] * ux + GRID_Y[i] * uy + GRID_Z[i] * uz);
			if (horizonFade) {
				fade *= fade;
			}
			if (sqrt) {
				fade = (float) Math.sqrt(fade);
			}
			int c = Math.round(fade * 255.0F);
			gridColor[i] = 0xFF000000 | c << 16 | c << 8 | c;
		}
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(GLOW_QUADS * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			for (int row = 0; row < ROWS; row++) {
				for (int col = 0; col < COLUMNS; col++) {
					vertex(builder, col, row);
					vertex(builder, col + 1, row);
					vertex(builder, col + 1, row + 1);
					vertex(builder, col, row + 1);
				}
			}
			try (MeshData mesh = builder.buildOrThrow()) {
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(glow.slice(), mesh.vertexBuffer());
			}
		}
	}

	private void vertex(BufferBuilder builder, int col, int row) {
		int i = row * (COLUMNS + 1) + col;
		builder.addVertex((float) GRID_X[i] * SpriteWriter.RADIUS, (float) GRID_Y[i] * SpriteWriter.RADIUS, (float) GRID_Z[i] * SpriteWriter.RADIUS)
			.setUv((float) col / COLUMNS, (float) row / ROWS).setColor(gridColor[i]);
	}

	/** Helper thread: one small rotated square per dust point. */
	private ByteBuffer buildDust(float unitsPerPixel, float sizeScale, boolean sqrt, float @Nullable [] up) {
		int quads = dustX.length;
		ByteBuffer bytes = ByteBuffer.allocateDirect(quads * 4 * VERTEX_SIZE).order(ByteOrder.LITTLE_ENDIAN);
		SpriteWriter writer = new SpriteWriter((x, y, z, u, v, argb) -> {
			bytes.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
			bytes.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
		}, sqrt, unitsPerPixel, sizeScale);
		if (up != null) {
			writer.fadeTowardHorizon(up[0], up[1], up[2]);
		}
		for (int i = 0; i < quads; i++) {
			float intensity = 0.2F + 0.45F * dustLevel[i];
			writer.rect(dustX[i], dustY[i], dustZ[i], DUST_PIXELS * sizeScale, DUST_PIXELS * sizeScale, dustAngle[i], intensity, dustColor[i]);
		}
		bytes.flip();
		return bytes;
	}

	private static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return (r << 16) | (g << 8) | bl;
	}

	@Nullable DynamicTexture texture(boolean sqrt) {
		return sqrt ? compensatedTexture : texture;
	}

	@Nullable GpuBuffer glow() {
		return glow;
	}

	@Nullable GpuBuffer dust() {
		return dust;
	}

	int dustQuads() {
		return dustX.length;
	}

	boolean dustUsable(boolean sqrt) {
		return dust != null && dustSqrt == sqrt;
	}

	/**
	 * How much moonlight hides the Milky Way, from vanilla's moon phase (0 = full … 4 = new). The moon is always up
	 * at night in Minecraft (it's opposite the sun).
	 */
	static float moonFactor(int phaseIndex) {
		int fromFull = Math.min(phaseIndex, 8 - phaseIndex); // 0 full, 4 new
		return switch (fromFull) {
			case 0 -> 0.25F;
			case 1 -> 0.45F;
			case 2 -> 0.68F;
			case 3 -> 0.86F;
			default -> 1.0F;
		};
	}

	void close() {
		for (GpuBuffer b : new GpuBuffer[] {glow, dust}) {
			if (b != null) {
				b.close();
			}
		}
		glow = null;
		dust = null;
		if (texture != null) {
			texture.close();
			texture = null;
		}
		if (compensatedTexture != null) {
			compensatedTexture.close();
			compensatedTexture = null;
		}
	}
}
