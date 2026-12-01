package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.StarIndex;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.ConstellationStyle;
import io.github.elixf7.realnightsky.config.SkyLook;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.ConstellationArt;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * Draws Real Night Sky's sky inside vanilla's sky render pass.
 *
 * Plain idea: faint stars are built once and kept on the GPU; bright stars (~130) are rewritten every frame so
 * each can twinkle and glint on its own. Every GPU upload happens in {@link #prepare}, before vanilla opens its
 * render pass (uploads aren't allowed while a pass is open); {@link #draw} only issues draw calls.
 * Sprites are sized in screen pixels, so the static geometry is rebuilt when the field of view or window size changes.
 */
public final class SkySpriteRenderer {
	private static final Identifier STAR_TEXTURE = RealNightSkyClient.id("textures/sky/star_sprites.png");
	/** Rebuild the static geometry when the on-screen pixel size changes by more than this fraction. */
	private static final float REBUILD_THRESHOLD = 0.01F;
	/** Vanilla's STAR_BRIGHTNESS peaks at 0.5 at night (Timelines keyframes 13228-22772). */
	private static final float VANILLA_NIGHT_STAR_BRIGHTNESS = 0.5F;
	private static final RenderSystem.AutoStorageIndexBuffer QUAD_INDICES = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
	private static final int VERTEX_SIZE = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();

	/** Debug (F9): use sqrt-compensated colors when a shader pack is active. */
	public static boolean compensateForShaderPack = true;

	private static @Nullable SkyMesh mesh;
	private static boolean catalogFailed;
	/**
	 * The faint stars on the GPU, for one color handling. Only the one in use is kept up to date; the other is rebuilt
	 * if the color handling ever switches (a shader pack turned on or off).
	 */
	private static final class StaticStars {
		@Nullable GpuBuffer buffer;
		/** World units per screen pixel, and star size scale, it was built for; 0 = not built. */
		float unitsPerPixel;
		float sizeScale;
		/** Each band's brightness factor written into it ({@link SkyMesh#bakedFactor}), and the scale to multiply back. */
		final float[] bake = new float[SkyMesh.BANDS];
		float scale = 1.0F;
		/** Whether it was built with a horizon fade, and when (the fade follows the turning sky). */
		boolean fade;
		long builtNanos;

		void close() {
			if (buffer != null) {
				buffer.close();
				buffer = null;
			}
			unitsPerPixel = 0;
			sizeScale = 0;
		}
	}

	private static final StaticStars PLAIN_STARS = new StaticStars();
	/** Same geometry with sqrt-compensated colors, for packs that square the color (Complementary). */
	private static final StaticStars COMPENSATED_STARS = new StaticStars();
	private static StaticStars starsThisFrame = PLAIN_STARS;
	/** What each band's baked factor should be this frame, the last value it moved to, and when it last moved. */
	private static final float[] wantBake = new float[SkyMesh.BANDS];
	private static final float[] settledBake = new float[SkyMesh.BANDS];
	private static long bakeMovedNanos;
	/** The baked factors are rewritten once they've held still this long (climbing or zooming keeps them moving). */
	private static final long BAKE_SETTLE_NANOS = 300_000_000L;
	/** Factors closer than this (relative) count as equal: far below one step of an 8-bit color. */
	private static final float SAME_FACTOR = 1.0e-4F;
	/** This frame's per-band draw factor (what isn't baked in); 0 = band hidden. */
	private static final float[] bandDraw = new float[SkyMesh.BANDS];
	private static @Nullable GpuBuffer brightBuffer;
	/** Constellation lines (Phase 6): rewritten each frame for the figures that are showing. */
	private static @Nullable GpuBuffer lineBuffer;
	private static int lineQuadsThisFrame;
	/** Constellation art grids (Phase 6), plain and sqrt-compensated; built once. */
	private static @Nullable GpuBuffer artBuffer;
	private static @Nullable GpuBuffer compensatedArtBuffer;
	/** Each figure's art texture, looked up in prepare for the figures whose art is showing. */
	private static @Nullable AbstractTexture[] artTextures = new AbstractTexture[0];
	private static @Nullable AbstractTexture starTexture;
	private static @Nullable GpuBuffer quadIndices;
	/** The spyglass-only stars (Phase 7), created with the mesh. */
	private static @Nullable DeepStarField deep;
	/** The Milky Way (Phase 9), created with the mesh. */
	private static @Nullable MilkyWay milkyWay;
	/** This frame's Milky Way glow and dust levels (0 = hidden), and whether deep-sky pictures were prepared. */
	private static float milkyWayGlow;
	private static float milkyWayDust;
	/** How many dust specks show this frame (fewer from the ground). */
	private static int milkyWayDustQuads;
	private static boolean deepSkyThisFrame;
	/** This frame's zoom state (Phase 7, {@link ScopeMagnification}). Set in prepare. */
	private static float zoom = 1.0F;
	private static float scopeLevel;
	private static float gain;
	/** Spyglass-tier fade, 0..1, and the clock it moves on. */
	private static float deepFade;
	/** The deeper stars (Phase 13), their fade, and this frame's magnitude limit for them. */
	private static final DeepStarLayer DEEPER = new DeepStarLayer();
	private static float deeperFade;
	private static float deeperLimit = 9.0F;
	private static long lastPrepareNanos;
	/** Whether planets were prepared this frame (night, loaded, enabled). */
	private static boolean planetsThisFrame;
	/** How dark the sky was when stars last drew (0 day .. 1 night), and when; for click-to-identify. */
	private static float lastNight;
	private static long lastNightNanos;
	/** Whether this frame uses compensated colors (decided in prepare, used in draw). */
	private static boolean compensatedThisFrame;
	/** A star buffer with a horizon fade is rebuilt this often (it follows the turning sky). */
	private static final long STATIC_FADE_NANOS = 500_000_000L;
	private static float scopeHorizonFactor = 1.0F;
	/** This frame's tuned numbers for the environment (Phase 11, {@link LookProfile}). Decided in prepare. */
	private static LookProfile profile = LookProfile.COMPLEMENTARY;
	private static SkyLook lookThisFrame = SkyLook.COMPLEMENTARY;
	/** Development only (DevLookShots): a candidate profile to draw with instead of the look's own. */
	public static @Nullable LookProfile devProfile;
	private static float seconds;
	/** This frame's sky rotation: catalog (equatorial J2000) → world axes. Set in prepare. */
	private static final Matrix4f skyMatrix = new Matrix4f();
	/** This frame's dusk limit and mountaintop factor (Phase 5, {@link StarVisibility}). Set in prepare. */
	private static float duskLimit = Float.POSITIVE_INFINITY;
	private static float heightFactor;
	/** The mountaintop factor from eye height alone (not raised by the spyglass), for deep sky and the Milky Way. */
	private static float eyeHeightFactor;

	private SkySpriteRenderer() {}

	/**
	 * Called just before vanilla opens its sky render pass. All uploads (textures, buffers) happen here.
	 *
	 * @param sunAngle       vanilla's sun angle this frame (radians; 0 = noon): the sky is locked to it
	 * @param starBrightness vanilla's star brightness this frame (0 by day)
	 * @param moonPhase      vanilla's moon phase index (0 = full … 4 = new)
	 */
	public static void prepare(float sunAngle, float starBrightness, int moonPhase) {
		SkyMesh sky = mesh();
		if (sky == null) {
			return;
		}
		SkyModel.Sky skyNow = SkyModel.update(sunAngle);
		Mat3 orientation = skyNow.equatorialToWorld();
		Planetarium.update(skyNow.julianDay());
		if (SkyPerf.ENABLED) {
			SkyPerf.section(0);
		}
		// Phase 7: zooming in (spyglass, scroll zoom) makes stars bigger and brighter, and reveals the spyglass tier.
		Minecraft client = Minecraft.getInstance();
		zoom = ScopeMagnification.zoom(client.options.fov().get(), client.gameRenderer.mainCamera().getFov());
		scopeLevel = ScopeMagnification.scopeLevel(zoom);
		gain = ScopeMagnification.gain(zoom);
		updateVisibility(client, sunAngle);
		Constellations.update(Minecraft.getInstance(), orientation);
		if (SkyPerf.ENABLED) {
			SkyPerf.section(1);
		}
		ConstellationCatalog figures = Constellations.catalog();
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				skyMatrix.setRowColumn(row, column, (float) orientation.get(row, column));
			}
		}
		Minecraft minecraft = Minecraft.getInstance();
		RealNightSkyConfig config = RealNightSkyConfig.get();
		long now = System.nanoTime();
		float dt = lastPrepareNanos == 0 ? 0.0F : Math.min(0.25F, (now - lastPrepareNanos) / 1.0e9F);
		lastPrepareNanos = now;
		float unitsPerPixel = unitsPerPixel(minecraft);
		float baseSizeScale = sizeScale(minecraft);
		float sizeScale = baseSizeScale * ScopeMagnification.sizeFactor(zoom, config.spyglassStarSize / 100.0F);
		boolean packInUse = IrisCompat.isShaderPackInUse();
		lookThisFrame = config.skyLook.resolve(packInUse, packInUse ? IrisCompat.packName() : "");
		// F9 (debug) turns the square root off. Without a pack nothing squares our colors, whatever look is chosen.
		profile = devProfile != null ? devProfile : LookProfile.of(lookThisFrame);
		profile = profile.withSqrtColors(profile.sqrtColors() && compensateForShaderPack && packInUse);
		compensatedThisFrame = profile.sqrtColors();
		// Where nothing else fades the sky toward the horizon (the Vanilla look), the star buffer carries the fade itself,
		// and is rebuilt a couple of times a second so the fade follows the turning sky.
		boolean fade = profile.horizonFade();
		float[] up = fade ? new float[] {(float) orientation.get(1, 0), (float) orientation.get(1, 1), (float) orientation.get(1, 2)} : null;
		HorizonFade.set(up);
		// The spyglass-only stars cover a small patch of sky, so one factor for the middle of the view does for all of them.
		scopeHorizonFactor = fade ? StarVisibility.extinction(minecraft.gameRenderer.mainCamera().forwardVector().y()) : 1.0F;
		// The mountain boost and the spyglass gain differ from band to band, but only change when you climb or zoom. Once
		// they've held still for a moment they're written into the star buffer, so bands no longer need a draw each.
		// (With a faint-light lift the per-draw level isn't a plain multiplier, so nothing is baked then.)
		boolean bakeable = profile.faintLift() == 1.0F;
		for (int b = 0; b < SkyMesh.BANDS; b++) {
			wantBake[b] = bakeable ? SkyMesh.bakedFactor(b, heightFactor, gain) : 1.0F;
		}
		if (!sameFactors(wantBake, settledBake)) {
			System.arraycopy(wantBake, 0, settledBake, 0, SkyMesh.BANDS);
			bakeMovedNanos = now;
		}
		StaticStars stars = compensatedThisFrame ? COMPENSATED_STARS : PLAIN_STARS;
		// Only the plain buffer ever carries the horizon fade (the looks that fade don't square-root their colors).
		float[] starsUp = stars == PLAIN_STARS ? up : null;
		boolean starsFade = starsUp != null;
		boolean rebuild = stars.buffer == null || changed(unitsPerPixel, stars.unitsPerPixel) || changed(sizeScale, stars.sizeScale)
			|| stars.fade != starsFade || (starsFade && now - stars.builtNanos > STATIC_FADE_NANOS)
			|| (now - bakeMovedNanos > BAKE_SETTLE_NANOS && !sameFactors(wantBake, stars.bake));
		if (rebuild) {
			stars.close();
			System.arraycopy(wantBake, 0, stars.bake, 0, SkyMesh.BANDS);
			stars.scale = sky.bakeScale(stars.bake);
			stars.buffer = buildStatic(sky, stars == COMPENSATED_STARS, unitsPerPixel, sizeScale, starsUp, stars.bake);
			stars.unitsPerPixel = unitsPerPixel;
			stars.sizeScale = sizeScale;
			stars.fade = starsFade;
			stars.builtNanos = now;
		}
		starsThisFrame = stars;
		if (brightBuffer == null) {
			brightBuffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky bright stars",
				GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) sky.brightQuads * 4 * VERTEX_SIZE);
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.section(2);
		}
		seconds = SkyPerf.ENABLED && SkyPerf.still ? 0.0F : (System.nanoTime() % 3_600_000_000_000L) / 1.0e9F;

		DeepStarField field = deep;
		if (field != null) {
			boolean wanted = config.spyglassFaintStars && scopeLevel > 0.5F && starBrightness > 0.0F;
			field.prepare(wanted, unitsPerPixel, sizeScale, compensatedThisFrame);
			boolean show = wanted && field.usable(compensatedThisFrame);
			deepFade = show ? Math.min(1.0F, deepFade + dt / 0.4F) : Math.max(0.0F, deepFade - dt / 0.15F);
		}
		// Phase 13: the deeper stars (AT-HYG), built only around the view; fainter ones appear as the zoom grows.
		DeepStarCatalog deepStars = SkyData.deepStars();
		StarIndex deepIndex = SkyData.deepIndex();
		if (deepStars != null && deepIndex != null) {
			boolean wanted = config.spyglassFaintStars && scopeLevel > 0.5F && starBrightness > 0.0F;
			Vector3fc forward = client.gameRenderer.mainCamera().forwardVector();
			double[] center = orientation.transpose().apply(forward.x(), forward.y(), forward.z());
			double length = Math.sqrt(center[0] * center[0] + center[1] * center[1] + center[2] * center[2]);
			center = new double[] {center[0] / length, center[1] / length, center[2] / length};
			double halfHeight = Math.toRadians(client.gameRenderer.mainCamera().getFov()) / 2.0;
			double aspect = Math.max(1, client.getWindow().getWidth()) / (double) Math.max(1, client.getWindow().getHeight());
			double viewRadius = Math.atan(Math.tan(halfHeight) * Math.sqrt(1.0 + aspect * aspect));
			deeperLimit = ScopeMagnification.deepLimit(zoom);
			DEEPER.prepare(wanted, deepStars, deepIndex, center, viewRadius, deeperLimit, unitsPerPixel, sizeScale, compensatedThisFrame);
			boolean show = wanted && DEEPER.usable(compensatedThisFrame);
			deeperFade = show ? Math.min(1.0F, deeperFade + dt / 0.4F) : Math.max(0.0F, deeperFade - dt / 0.15F);
		}

		if (SkyPerf.ENABLED) {
			SkyPerf.section(3);
		}
		if (starBrightness > 0.0F && brightBuffer != null && sky.brightQuads > 0) {
			try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(sky.brightQuads * 4 * VERTEX_SIZE)) {
				BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
				sky.buildBright(builder, compensatedThisFrame, unitsPerPixel, sizeScale, seconds,
					(float) orientation.get(1, 0), (float) orientation.get(1, 1), (float) orientation.get(1, 2), duskLimit, heightFactor, gain, fade);
				try (MeshData mesh = builder.buildOrThrow()) {
					RenderSystem.getDevice().createCommandEncoder().writeToBuffer(brightBuffer.slice(), mesh.vertexBuffer());
				}
			}
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.section(4);
		}
		int lineQuads = 0;
		if (figures != null) {
			prepareConstellations(minecraft, figures, starBrightness > 0.0F, unitsPerPixel, baseSizeScale);
			lineQuads = ConstellationMesh.maxLineQuads(figures) + DarkNebulaOutlines.MAX_QUADS;
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.section(5);
		}
		// Shared quad index buffer: grows (uploads) the first time we need more quads than anyone before us.
		// Planets and moons (Phase 8): rebuilt each frame in world coordinates, pictures repainted when they change.
		SolarSystem.Snapshot planets = Planetarium.snapshot();
		if (planets != null && starBrightness > 0.0F) {
			PlanetRenderer.prepare(planets, orientation, unitsPerPixel, sizeScale, baseSizeScale, zoom, scopeLevel, gain, duskLimit,
				heightFactor, compensatedThisFrame, planets.ttDays());
			planetsThisFrame = true;
		} else {
			planetsThisFrame = false;
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.section(6);
		}
		prepareMilkyWay(orientation, starBrightness, moonPhase, unitsPerPixel, sizeScale);
		if (SkyPerf.ENABLED) {
			SkyPerf.section(7);
		}
		DeepSkyCatalog deepSky = SkyData.deepSky();
		deepSkyThisFrame = deepSky != null && starBrightness > 0.0F;
		if (deepSkyThisFrame) {
			Minecraft mc = Minecraft.getInstance();
			DeepSkyRenderer.prepare(deepSky, orientation, mc.gameRenderer.mainCamera().forwardVector(),
				(float) Math.toRadians(mc.gameRenderer.mainCamera().getFov()), unitsPerPixel, baseSizeScale, sizeScale, scopeLevel, gain, duskLimit,
				eyeHeightFactor, compensatedThisFrame);
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.section(8);
		}
		int mostQuads = Math.max(Math.max(sky.staticQuads(), sky.brightQuads), Math.max(lineQuads, ConstellationMesh.ART_QUADS_PER_FIGURE));
		mostQuads = Math.max(mostQuads, Math.max(MilkyWay.GLOW_QUADS, Math.max(DeepSkyRenderer.MAX_QUADS, DeepSkyRenderer.sparkleQuads())));
		if (milkyWay != null && milkyWayDust > 0.0F) {
			mostQuads = Math.max(mostQuads, milkyWay.dustQuads());
		}
		mostQuads = Math.max(mostQuads, PlanetRenderer.MAX_QUADS);
		if (field != null && deepFade > 0.0F) {
			mostQuads = Math.max(mostQuads, field.quads());
		}
		if (deeperFade > 0.0F) {
			mostQuads = Math.max(mostQuads, DEEPER.quads());
		}
		quadIndices = QUAD_INDICES.getBuffer(mostQuads * 6);
		// Cheap map lookup after the first call; the first call loads and uploads the PNG.
		starTexture = minecraft.getTextureManager().getTexture(STAR_TEXTURE);
		if (SkyPerf.ENABLED) {
			SkyPerf.section(9);
		}
	}

	/**
	 * The Milky Way's level this frame (Phase 9): faint by design, out only once the sky is properly dark (after the
	 * mag-5.5 stars at dusk), dimmed by moonlight, hidden by rain (vanilla's star brightness already includes it).
	 * Through the spyglass the glow fades back and the star dust takes over.
	 */
	private static void prepareMilkyWay(Mat3 orientation, float starBrightness, int moonPhase, float unitsPerPixel, float sizeScale) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		MilkyWay way = milkyWay;
		milkyWayGlow = 0.0F;
		milkyWayDust = 0.0F;
		if (way == null || !config.showMilkyWay || starBrightness <= 0.0F) {
			return;
		}
		float dark = StarVisibility.duskVisibility(5.5F, duskLimit);
		// A little dimmer on the ground, more noticeable from mountaintops (playtest, 2026-11-25), like the faint stars.
		float level = dark * MilkyWay.moonFactor(moonPhase) * DeepSkyVisibility.milkyWay(eyeHeightFactor) * config.milkyWayBrightness / 100.0F;
		if (level <= 0.001F) {
			return;
		}
		milkyWayGlow = level * profile.glowGain() * MilkyWay.GLOW_LEVEL * DeepSkyVisibility.glowBoost(eyeHeightFactor)
			* (1.0F - (1.0F - MilkyWay.SCOPED_GLOW) * scopeLevel);
		milkyWayDust = config.milkyWayDust
			? level * profile.dustGain() * DeepSkyVisibility.dustLevel(eyeHeightFactor) * (1.0F + 0.6F * scopeLevel) : 0.0F;
		// The specks are stored in random order, so the first share of them is an even thinning of the whole band.
		milkyWayDustQuads = Math.round(way.dustQuads() * DeepSkyVisibility.dustShare(eyeHeightFactor));
		way.prepare(orientation, compensatedThisFrame, milkyWayDust > 0.0F, unitsPerPixel, sizeScale, profile.horizonFade());
	}

	/**
	 * Constellation uploads for this frame (Phase 6): this frame's lines, the art grids (once), and the textures of
	 * the pictures that are showing.
	 */
	private static void prepareConstellations(Minecraft minecraft, ConstellationCatalog figures, boolean night,
			float unitsPerPixel, float sizeScale) {
		ConstellationStyle style = RealNightSkyConfig.get().constellationStyle;
		lineQuadsThisFrame = 0;
		// Phase 16: a dark nebula's dotted edge, when the crosshair is in it (or it's selected), rides with the lines.
		SkyModel.Sky skyNow = SkyModel.last();
		double[] forward = skyNow == null ? new double[] {0, 0, 1}
			: DarkNebulaOutlines.toCatalog(skyNow.equatorialToWorld(), minecraft.gameRenderer.mainCamera().forwardVector());
		DarkNebulaOutlines.update(night ? Spyglass.darkNebulaToOutline(minecraft, forward, scopeLevel >= 0.5F) : null);
		boolean outline = DarkNebulaOutlines.active() != null;
		if (night && (style.lines() || outline)) {
			int maxQuads = ConstellationMesh.maxLineQuads(figures) + DarkNebulaOutlines.MAX_QUADS;
			if (lineBuffer == null) {
				lineBuffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky constellation lines",
					GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) maxQuads * 4 * VERTEX_SIZE);
			}
			try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(maxQuads * 4 * VERTEX_SIZE)) {
				BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
				int quads = style.lines() ? ConstellationMesh.writeLines(figures, builder, compensatedThisFrame, unitsPerPixel, sizeScale) : 0;
				quads += DarkNebulaOutlines.write(builder, compensatedThisFrame, unitsPerPixel, sizeScale, forward,
					Math.toRadians(minecraft.gameRenderer.mainCamera().getFov()));
				try (MeshData meshData = builder.build()) {
					if (meshData != null && quads > 0) {
						RenderSystem.getDevice().createCommandEncoder().writeToBuffer(
							lineBuffer.slice(0, (long) quads * 4 * VERTEX_SIZE), meshData.vertexBuffer());
						lineQuadsThisFrame = quads;
					}
				}
			}
		}
		if (night && style.art()) {
			if (artBuffer == null) {
				artBuffer = buildArt(figures, false);
				compensatedArtBuffer = buildArt(figures, true);
			}
			if (artTextures.length != figures.count()) {
				artTextures = new AbstractTexture[figures.count()];
			}
			for (int c = 0; c < figures.count(); c++) {
				ConstellationArt.Entry art = Constellations.art(c);
				if (art != null && Constellations.artFactor(c) > 0.0F && artTextures[c] == null) {
					// Loads and uploads the PNG the first time this figure's art shows.
					artTextures[c] = minecraft.getTextureManager().getTexture(RealNightSkyClient.id("textures/constellation/" + art.texture() + ".png"));
				}
			}
		}
	}

	/**
	 * Called from the sky renderer at the point vanilla draws its stars.
	 *
	 * @param skyPose    vanilla's pose stack there (vanilla's turning star frame); used only by the debug markers
	 * @param brightness vanilla's star brightness (0 by day, 0.5 at night)
	 * @param debug      also draw the orientation markers and calibration block
	 */
	public static void draw(RenderPass renderPass, PoseStack skyPose, float brightness, boolean debug) {
		SkyMesh sky = mesh;
		StaticStars stars = starsThisFrame;
		GpuBuffer statics = stars.buffer;
		GpuBuffer brights = brightBuffer;
		AbstractTexture texture = starTexture;
		GpuBuffer indices = quadIndices;
		if (sky == null || statics == null || brights == null || texture == null || indices == null) {
			return; // prepare() hasn't run this frame
		}
		float night = Math.min(1.0F, brightness / VANILLA_NIGHT_STAR_BRIGHTNESS);
		lastNight = night;
		lastNightNanos = System.nanoTime();
		float level = night * profile.starLevel() * RealNightSkyConfig.get().starBrightness / 100.0F;

		// The model-view stack holds the camera rotation. Stars use our own sky matrix (Phase 4), not vanilla's pose,
		// so a shader pack's sun-path tilt (already in the pose) is never applied on top of our latitude.
		Matrix4f worldView = new Matrix4f(RenderSystem.getModelViewStack());
		Matrix4f skyView = new Matrix4f(worldView).mul(skyMatrix);
		Matrix4f vanillaSkyView = new Matrix4f(worldView).mul(skyPose.last().pose());

		renderPass.pushDebugGroup(() -> "Real Night Sky sky");
		renderPass.setPipeline(RenderSystem.getCompiledPipeline(SkyPipelines.SKY_SPRITES));
		RenderSystem.bindDefaultUniforms(renderPass);
		renderPass.setIndexBuffer(indices, QUAD_INDICES.type());

		// The Milky Way first: the faintest, farthest light. Then deep-sky pictures, constellations and stars on top.
		drawMilkyWay(renderPass, skyView, night);
		if (!SkyPerf.skips(SkyPerf.DEEP_SKY)) {
			drawDeepSky(renderPass, worldView, night);
		}

		// Constellations first (art, then lines), so stars draw on top. Both come out at dusk after the bright stars.
		float constellationLevel = night * ConstellationVisibility.duskFactor(duskLimit);
		Constellations.drewSky(constellationLevel);
		if (!SkyPerf.skips(SkyPerf.CONSTELLATIONS)) {
			drawArt(renderPass, skyView, constellationLevel, night);
		}

		// LINEAR, not NEAREST: shader-pack TAA jitters the image by sub-pixel amounts every frame, and with NEAREST
		// the 1-texel arms of the sparkle sprites flip on and off each frame (seen as strobing, Phase 2 G5).
		renderPass.setUniform("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		if (!SkyPerf.skips(SkyPerf.CONSTELLATIONS)) {
			drawLines(renderPass, skyView, constellationLevel, night);
		}

		renderPass.setVertexBuffer(0, statics.slice());
		if (debug) {
			drawRange(renderPass, worldView, modulator(1.0F, night), SkyMesh.WORLD_DEBUG_FIRST_QUAD, TestPattern.WORLD_QUADS);
			drawRange(renderPass, vanillaSkyView, modulator(1.0F, night), SkyMesh.SKY_DEBUG_FIRST_QUAD, TestPattern.SKY_QUADS);
		}
		// Each band's factor this frame, less what the buffer already has baked in. Neighbouring bands that end up with
		// the same factor (on a settled night: all of them) go out in one draw per twinkle group.
		for (int band = 0; band < SkyMesh.BANDS; band++) {
			float shown = SkyMesh.bandFactor(band, duskLimit, heightFactor, gain);
			// 0: not out yet at dusk, or only visible from higher up
			bandDraw[band] = shown <= 0.001F || SkyPerf.skips(SkyPerf.FAINT_STARS) ? 0.0F : shown / stars.bake[band];
		}
		for (int g = 0; g < SkyMesh.TWINKLE_GROUPS; g++) {
			float groupLevel = level * sky.groupFactor(g, seconds);
			int band = 0;
			while (band < SkyMesh.BANDS) {
				float factor = bandDraw[band];
				if (factor <= 0.0F) {
					band++;
					continue;
				}
				int end = band + 1;
				while (end < SkyMesh.BANDS && Math.abs(bandDraw[end] - factor) <= SAME_FACTOR * factor) {
					end++;
				}
				int first = sky.rangeFirst(g, band);
				drawRange(renderPass, skyView, modulator(groupLevel * (factor * stars.scale), night), SkyMesh.FAINT_FIRST_QUAD + first,
					sky.rangeFirst(g, end) - first);
				band = end;
			}
		}
		if (!SkyPerf.skips(SkyPerf.SCOPE_STARS)) {
			drawDeep(renderPass, skyView, level * scopeHorizonFactor, night);
			drawDeeper(renderPass, skyView, level * scopeHorizonFactor, night);
		}
		if (!SkyPerf.skips(SkyPerf.BRIGHT_STARS)) {
			renderPass.setVertexBuffer(0, brights.slice());
			drawRange(renderPass, skyView, modulator(level, night), 0, sky.brightQuads);
		}
		if (!SkyPerf.skips(SkyPerf.PLANETS)) {
			drawPlanets(renderPass, worldView, level, night);
		}
		renderPass.popDebugGroup();
	}

	/**
	 * Planets and moons (Phase 8), after the stars so they cover what's behind them. Their vertices are already in
	 * world coordinates (the sky matrix is applied when they're built), so they use the camera's view alone. Discs use
	 * the star sheet's solid texel; each planet picture binds its own painted texture, sampled NEAREST (pixel art).
	 */
	private static void drawPlanets(RenderPass renderPass, Matrix4f worldView, float level, float night) {
		GpuBuffer buffer = PlanetRenderer.buffer();
		if (!planetsThisFrame || buffer == null) {
			return;
		}
		renderPass.setVertexBuffer(0, buffer.slice());
		// Planets shine brighter than the star scale gives them (they really outshine almost every star).
		drawRange(renderPass, worldView, modulator(level * profile.planetBoost(), night), 0, PlanetRenderer.discQuads());
		List<SolarSystem.Planet> pictures = PlanetRenderer.pictures();
		for (int i = 0; i < pictures.size(); i++) {
			AbstractTexture texture = PlanetRenderer.texture(pictures.get(i));
			if (texture == null) {
				continue;
			}
			renderPass.setUniform("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			drawRange(renderPass, worldView, modulator(level, night), PlanetRenderer.discQuads() + i, 1);
		}
	}

	/** The Milky Way glow (LINEAR: a soft picture) and its star dust (Phase 9). */
	private static void drawMilkyWay(RenderPass renderPass, Matrix4f skyView, float night) {
		MilkyWay way = milkyWay;
		if (way == null || milkyWayGlow <= 0.0F) {
			return;
		}
		AbstractTexture picture = way.texture(compensatedThisFrame);
		GpuBuffer glow = way.glow();
		if (picture != null && glow != null && !SkyPerf.skips(SkyPerf.GLOW)) {
			renderPass.setUniform("Sampler0", picture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			renderPass.setVertexBuffer(0, glow.slice());
			drawRange(renderPass, skyView, modulator(milkyWayGlow * night, night), 0, MilkyWay.GLOW_QUADS);
		}
		GpuBuffer dust = way.dust();
		AbstractTexture stars = starTexture;
		if (milkyWayDust > 0.0F && dust != null && stars != null && way.dustUsable(compensatedThisFrame) && !SkyPerf.skips(SkyPerf.DUST)) {
			renderPass.setUniform("Sampler0", stars.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			renderPass.setVertexBuffer(0, dust.slice());
			drawRange(renderPass, skyView, modulator(milkyWayDust * night, night), 0, Math.min(milkyWayDustQuads, way.dustQuads()));
		}
	}

	/** Nebulae, clusters and galaxies (Phase 9): one draw per picture, each with its own painted texture (NEAREST). */
	private static void drawDeepSky(RenderPass renderPass, Matrix4f worldView, float night) {
		GpuBuffer buffer = DeepSkyRenderer.buffer();
		if (!deepSkyThisFrame || buffer == null || DeepSkyRenderer.quads() == 0) {
			return;
		}
		renderPass.setVertexBuffer(0, buffer.slice());
		for (int i = 0; i < DeepSkyRenderer.quads(); i++) {
			AbstractTexture texture = DeepSkyRenderer.texture(i);
			if (texture == null) {
				continue;
			}
			renderPass.setUniform("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			drawRange(renderPass, worldView, modulator(night * profile.deepSkyGain(), night), i, 1);
		}
		// The stars inside the pictures: star squares on the star sheet's solid texel, like the catalog stars.
		GpuBuffer sparkles = DeepSkyRenderer.sparkleBuffer();
		AbstractTexture stars = starTexture;
		if (sparkles != null && stars != null && DeepSkyRenderer.sparkleQuads() > 0) {
			renderPass.setUniform("Sampler0", stars.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			renderPass.setVertexBuffer(0, sparkles.slice());
			drawRange(renderPass, worldView, modulator(night * profile.deepSkyGain(), night), 0, DeepSkyRenderer.sparkleQuads());
		}
	}

	/** The spyglass-only stars (Phase 7), band by band, once they've faded in. */
	private static void drawDeep(RenderPass renderPass, Matrix4f skyView, float level, float night) {
		DeepStarField field = deep;
		GpuBuffer buffer = field == null ? null : field.buffer();
		if (field == null || buffer == null || deepFade <= 0.001F) {
			return;
		}
		renderPass.setVertexBuffer(0, buffer.slice());
		for (int b = 0; b < DeepStarField.BANDS; b++) {
			float middle = DeepStarField.bandMiddle(b);
			float shown = deepFade * StarVisibility.duskVisibility(middle - gain, duskLimit) * SkyMesh.gainFactor(middle, gain);
			if (shown > 0.001F) {
				drawRange(renderPass, skyView, modulator(level * shown, night), field.firstQuad(b), field.bandFirst[b + 1] - field.bandFirst[b]);
			}
		}
	}

	/** The deeper stars (Phase 13), band by band: each band fades in as the zoom's magnitude limit reaches it. */
	private static void drawDeeper(RenderPass renderPass, Matrix4f skyView, float level, float night) {
		GpuBuffer buffer = DEEPER.buffer();
		if (buffer == null || deeperFade <= 0.001F) {
			return;
		}
		renderPass.setVertexBuffer(0, buffer.slice());
		for (int b = 0; b < DeepStarLayer.BANDS; b++) {
			float middle = DeepStarLayer.bandMiddle(b);
			// Dusk: the deeper layer comes out like magnitude-9 stars do. Taken literally, the dusk limit (7.5 at full dark)
			// plus the spyglass gain (2.5) would keep everything past 10.0 hidden even at midnight (Phase 15 fix).
			float shown = deeperFade * DeepStarLayer.limitFade(b, deeperLimit)
				* StarVisibility.duskVisibility(Math.min(middle, DEEP_DUSK_MAGNITUDE) - gain, duskLimit) * SkyMesh.gainFactor(middle, gain);
			if (shown > 0.001F) {
				drawRange(renderPass, skyView, modulator(level * shown, night), DEEPER.firstQuad(b), DEEPER.bandQuads(b));
			}
		}
	}

	/**
	 * Constellation lines: this frame's quads (each figure's fade, draw-in and highlight are already in them), times
	 * the night/dusk level and the brightness setting.
	 */
	private static void drawLines(RenderPass renderPass, Matrix4f skyView, float level, float night) {
		GpuBuffer lines = lineBuffer;
		float shown = level * profile.lineGain() * RealNightSkyConfig.get().constellationLineBrightness / 100.0F;
		if (lines == null || lineQuadsThisFrame == 0 || shown <= 0.001F) {
			return;
		}
		renderPass.setVertexBuffer(0, lines.slice());
		drawRange(renderPass, skyView, modulator(shown, night), 0, lineQuadsThisFrame);
	}

	/**
	 * Constellation pictures: one draw per figure whose art is showing, with its own texture (pixel art, so NEAREST;
	 * its texels are several screen pixels wide, unlike the 1-texel sprite arms that strobed under TAA).
	 */
	private static void drawArt(RenderPass renderPass, Matrix4f skyView, float level, float night) {
		GpuBuffer art = compensatedThisFrame ? compensatedArtBuffer : artBuffer;
		ConstellationCatalog figures = Constellations.catalog();
		float shown = level * profile.artGain() * RealNightSkyConfig.get().constellationArtBrightness / 100.0F;
		if (art == null || figures == null || shown <= 0.001F || !RealNightSkyConfig.get().constellationStyle.art()) {
			return;
		}
		renderPass.setVertexBuffer(0, art.slice());
		int perFigure = ConstellationMesh.ART_QUADS_PER_FIGURE;
		for (int c = 0; c < figures.count() && c < artTextures.length; c++) {
			float factor = Constellations.artFactor(c);
			AbstractTexture texture = artTextures[c];
			if (factor <= 0.001F || texture == null) {
				continue;
			}
			renderPass.setUniform("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			drawRange(renderPass, skyView, modulator(shown * factor, night), c * perFigure, perFigure);
		}
	}

	/** Works out this frame's dusk limit (from the sun's altitude) and mountaintop factor (from eye height). */
	private static void updateVisibility(Minecraft minecraft, float sunAngle) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		float sunAltitude = StarVisibility.sunAltitude(sunAngle, IrisCompat.getSunPathRotation());
		duskLimit = config.duskOrder ? StarVisibility.duskLimit(sunAltitude) : Float.POSITIVE_INFINITY;
		heightFactor = config.mountainBonus
			? StarVisibility.heightFactor(minecraft.gameRenderer.mainCamera().position().y, config.mountainFullBonusY)
			: 0.0F;
		// Deep sky and the Milky Way follow your real height, scoped or not (playtest, 2026-11-25); with the bonus off, halfway.
		eyeHeightFactor = config.mountainBonus ? heightFactor : 0.5F;
		// Through the spyglass the whole naked-eye catalog (to 6.5) shows, as from a mountaintop.
		heightFactor = Math.max(heightFactor, scopeLevel);
	}

	/** Dusk limit this frame (+∞ when dusk order is off), for the /nightsky readout. */
	public static float duskLimit() {
		return duskLimit;
	}

	/**
	 * Faintest star visible right now (Phase 7 picking): the dusk limit and mountaintop/scope set, extended by the
	 * spyglass's light gain, and to the spyglass tier once it shows.
	 */
	public static float faintestVisible() {
		float limit = StarVisibility.nakedEyeLimit(duskLimit + gain, heightFactor);
		if (deepFade > 0.5F) {
			limit = Math.max(limit, Math.min(duskLimit + gain, StarCatalog.NAKED_EYE_LIMIT + DeepStarField.BANDS * DeepStarField.BAND_WIDTH));
		}
		return limit;
	}

	/** Faint layers (deeper stars, faint moons) fade in at dusk like stars of this magnitude, whatever their own. */
	public static final float DEEP_DUSK_MAGNITUDE = 9.0F;

	/** Faintest deeper star (Phase 13) visible right now, for picking; below 0 when the layer isn't showing. */
	public static float faintestDeeperVisible() {
		if (deeperFade <= 0.5F) {
			return -100.0F;
		}
		// Fully dark once the dusk limit has passed the layer's stand-in magnitude (see drawDeeper).
		return duskLimit + gain >= DEEP_DUSK_MAGNITUDE ? deeperLimit : Math.min(duskLimit + gain, deeperLimit);
	}

	/** How dark the sky is (0 day .. 1 night), or 0 if stars haven't drawn lately (another dimension, a menu). */
	public static float nightLevel() {
		return System.nanoTime() - lastNightNanos > 250_000_000L ? 0.0F : lastNight;
	}

	/** This frame's zoom (1 = naked eye, 10 = spyglass). */
	public static float zoom() {
		return zoom;
	}

	/** The sky look in use this frame (never AUTO), for the /nightsky readout and the settings screen. */
	public static SkyLook look() {
		return lookThisFrame;
	}

	/** How scoped the view is this frame (0 naked eye .. 1 spyglass). */
	public static float scopeLevel() {
		return scopeLevel;
	}

	/** Mountaintop factor this frame (0..1), for the /nightsky readout. */
	public static float heightFactor() {
		return heightFactor;
	}

	/**
	 * Per-draw brightness. Applied to RGB as well as alpha, since some packs ignore vertex alpha; packs that square
	 * the color get sqrt(value) so the result keeps its intended level.
	 */
	private static Vector4f modulator(float value, float alpha) {
		float rgb = profile.encode(value);
		return new Vector4f(rgb, rgb, rgb, alpha);
	}

	private static void drawRange(RenderPass renderPass, Matrix4f modelView, Vector4f modulator, int firstQuad, int quads) {
		if (quads <= 0) {
			return;
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.drawCall();
		}
		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, modulator);
		renderPass.setUniform("DynamicTransforms", transforms);
		renderPass.drawIndexed(quads * 6, 1, 0, firstQuad * 4, 0);
	}

	private static boolean changed(float now, float built) {
		return built <= 0.0F || Math.abs(now - built) > REBUILD_THRESHOLD * built;
	}

	/** Screen pixels per design pixel: star sizes are designed for 1440p and scale smoothly with resolution. */
	private static float sizeScale(Minecraft minecraft) {
		return Math.max(1, minecraft.getWindow().getHeight()) / 1440.0F;
	}

	/**
	 * How many world units one screen pixel spans at the sky radius, from the camera's current (dynamic) vertical
	 * FOV and the framebuffer height.
	 */
	private static float unitsPerPixel(Minecraft minecraft) {
		float fovRadians = (float) Math.toRadians(minecraft.gameRenderer.mainCamera().getFov());
		int height = Math.max(1, minecraft.getWindow().getHeight());
		return 2.0F * SpriteWriter.RADIUS * (float) Math.tan(fovRadians / 2.0F) / height;
	}

	private static boolean sameFactors(float[] a, float[] b) {
		for (int i = 0; i < a.length; i++) {
			if (Math.abs(a[i] - b[i]) > SAME_FACTOR * a[i]) {
				return false;
			}
		}
		return true;
	}

	private static GpuBuffer buildStatic(SkyMesh sky, boolean sqrtColors, float unitsPerPixel, float sizeScale, float @Nullable [] up,
			float[] bake) {
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(sky.staticQuads() * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			sky.buildStatic(builder, sqrtColors, unitsPerPixel, sizeScale, up, bake);
			try (MeshData meshData = builder.buildOrThrow()) {
				return RenderSystem.getDevice().createBuffer(() -> "Real Night Sky sky", GpuBuffer.USAGE_VERTEX, meshData.vertexBuffer());
			}
		}
	}

	private static GpuBuffer buildArt(ConstellationCatalog figures, boolean sqrtColors) {
		int quads = ConstellationMesh.artQuads(figures);
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(quads * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			ConstellationMesh.buildArt(figures, builder, sqrtColors);
			try (MeshData meshData = builder.buildOrThrow()) {
				return RenderSystem.getDevice().createBuffer(() -> "Real Night Sky constellation art", GpuBuffer.USAGE_VERTEX, meshData.vertexBuffer());
			}
		}
	}

	/**
	 * The sky content, built once the catalog has loaded in the background ({@link SkyData}); null until then, or
	 * (logged once) if it can't be built.
	 */
	private static @Nullable SkyMesh mesh() {
		StarCatalog catalog = SkyData.catalog();
		if (mesh == null && !catalogFailed && catalog != null) {
			try {
				mesh = new SkyMesh(catalog);
				deep = new DeepStarField(catalog);
				milkyWay = new MilkyWay();
				RealNightSkyClient.LOGGER.info("Sky built: {} stars on the ground ({} animated, {} static), {} more from mountaintops, {} through the spyglass",
					mesh.bright.length + mesh.groundFaintCount, mesh.bright.length, mesh.groundFaintCount,
					mesh.faint.length - mesh.groundFaintCount, deep.quads());
			} catch (RuntimeException e) {
				catalogFailed = true;
				RealNightSkyClient.LOGGER.error("Couldn't build the sky; Real Night Sky will draw no stars", e);
			}
		}
		return mesh;
	}

	private static void closeBuffers() {
		PLAIN_STARS.close();
		COMPENSATED_STARS.close();
		if (brightBuffer != null) {
			brightBuffer.close();
			brightBuffer = null;
		}
	}

	/** Frees GPU memory. Called when vanilla's SkyRenderer closes (e.g. on resource reload); rebuilt by the next prepare(). */
	public static void close() {
		closeBuffers();
		for (GpuBuffer buffer : new GpuBuffer[] {lineBuffer, artBuffer, compensatedArtBuffer}) {
			if (buffer != null) {
				buffer.close();
			}
		}
		if (deep != null) {
			deep.close();
		}
		DEEPER.close();
		deeperFade = 0.0F;
		PlanetRenderer.close();
		DeepSkyRenderer.close();
		if (milkyWay != null) {
			milkyWay.close();
		}
		deepFade = 0.0F;
		lineBuffer = null;
		artBuffer = null;
		compensatedArtBuffer = null;
		artTextures = new AbstractTexture[0];
		starTexture = null;
		quadIndices = null;
	}
}
