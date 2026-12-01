package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.SolarSystem.MoonView;
import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import io.github.elixf7.realnightsky.astro.SolarSystem.PlanetView;
import io.github.elixf7.realnightsky.config.PlanetSize;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws the planets and moons (Phase 8), from the same spot in vanilla's sky pass as the stars.
 *
 * Plain idea: to the naked eye each planet is a round, steady, colored disc (stars are rotated squares and they
 * twinkle; planets don't). Through the spyglass each planet becomes a little picture painted for tonight
 * ({@link PlanetPainter}), as big as the setting says, and the moons appear beside Jupiter and Saturn. Everything
 * is rebuilt each frame in world coordinates (it's only a few dozen quads), so the pictures stay upright on screen.
 */
public final class PlanetRenderer {
	private static final int VERTEX_SIZE = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
	/** A path is 181 daily dots of up to 3 rows. */
	private static final int PATH_QUADS = 181 * 3;
	/** Discs (up to 32 rows each) for 7 planets and 5 moons, one picture quad per planet, and a planet path. */
	static final int MAX_QUADS = 12 * 32 + 7 + PATH_QUADS + SmallBodyRenderer.MAX_QUADS;
	/** Path dots: small and dim, a little bigger every 10 days. */
	private static final float PATH_DOT_PX = 2.0F;
	private static final float PATH_TICK_PX = 3.0F;
	private static final float PATH_INTENSITY = 0.25F;
	/** Screen gap between path dots, and the clear space kept around the planet (design pixels). */
	private static final float PATH_SPACING_PX = 8.0F;
	private static final float PATH_GAP_PX = 6.0F;
	/** The focused planet (the one whose path shows) is drawn this much brighter. */
	private static final float FOCUS_BOOST = 1.35F;

	private static double sq(double x) {
		return x * x;
	}
	/** A planet becomes a picture once the view is this "scoped" (0 naked eye .. 1 spyglass). */
	private static final float PICTURE_SCOPE_LEVEL = 0.5F;
	/** The biggest picture we paint, in pixels. */
	private static final int MAX_PICTURE = 160;
	private static final double ARCSEC_PER_RADIAN = 206264.806;

	private static @Nullable GpuBuffer buffer;
	private static int discQuads;
	/** Planets drawn as pictures this frame, and the quad index of each picture. */
	private static final List<Planet> pictures = new ArrayList<>();
	private static final Map<Planet, Sprite> sprites = new EnumMap<>(Planet.class);
	/** What was drawn this frame (planets and moons), for clicking on exactly what's on screen. */
	private static final List<Shown> drawn = new ArrayList<>();

	/**
	 * Something drawn this frame.
	 *
	 * @param target        a {@link Planet}, {@link SolarSystem.Moon} or {@link io.github.elixf7.realnightsky.astro.SmallBody}
	 * @param worldDir      where it was drawn (unit, world axes)
	 * @param radiusRadians how big it was drawn (radius)
	 */
	public record Shown(Object target, double[] worldDir, double radiusRadians, double @Nullable [] tailWorldDir) {
		public Shown(Object target, double[] worldDir, double radiusRadians) {
			this(target, worldDir, radiusRadians, null);
		}
	}

	/** A planet's painted picture and what it was painted for. */
	private static final class Sprite {
		final Identifier id;
		@Nullable DynamicTexture texture;
		int size;
		PlanetPainter.@Nullable Params painted;

		Sprite(Planet planet) {
			this.id = RealNightSkyClient.id("dynamic/planet_" + planet.id);
		}
	}

	private PlanetRenderer() {}

	/**
	 * Base disc diameter in design pixels (1440p) by magnitude: about two steps bigger than a star that bright, so
	 * planets are easier to spot (playtest, 2026-11-24: "so hard to find").
	 */
	static float discPixels(double magnitude) {
		return magnitude < -3.5 ? 10.0F : magnitude < -1.5 ? 8.5F : magnitude < 1.0 ? 7.0F : magnitude < 3.5 ? 5.0F : 4.0F;
	}

	/** A faint glow around each naked-eye planet: this many design pixels wider than the disc, this bright. */
	private static final float GLOW_EXTRA_PX = 5.0F;
	private static final float GLOW_INTENSITY = 0.16F;

	/** Spyglass size factor for the setting. */
	static float pictureBoost(PlanetSize setting, float zoom, float starSizeAtSpyglass) {
		return switch (setting) {
			case REAL -> 1.0F;
			case MATCHED -> ScopeMagnification.sizeFactor(zoom, starSizeAtSpyglass);
			case BIG -> 6.0F;
		};
	}

	/**
	 * Builds this frame's quads and repaints pictures that changed. Before the sky pass (uploads allowed).
	 *
	 * @param toWorld       this frame's sky matrix (catalog → world)
	 * @param unitsPerPixel world units per screen pixel at the sky radius
	 * @param sizeScale     star size scale this frame (resolution × zoom growth)
	 * @param baseSizeScale resolution scale only
	 */
	static void prepare(SolarSystem.Snapshot snapshot, Mat3 toWorld, float unitsPerPixel, float sizeScale, float baseSizeScale,
			float zoom, float scopeLevel, float gain, float duskLimit, float heightFactor, boolean sqrtColors, double ttDays) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		discQuads = 0;
		pictures.clear();
		drawn.clear();
		if (buffer == null) {
			buffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky planets",
				GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) MAX_QUADS * 4 * VERTEX_SIZE);
		}
		boolean scoped = scopeLevel >= PICTURE_SCOPE_LEVEL;
		float boost = pictureBoost(config.planetSize, zoom, config.spyglassStarSize / 100.0F);
		double pxPerRadian = SpriteWriter.RADIUS / unitsPerPixel;

		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(MAX_QUADS * 4 * VERTEX_SIZE)) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			SpriteWriter w = HorizonFade.world(new SpriteWriter(builder, sqrtColors, unitsPerPixel, sizeScale));
			List<float[]> pictureQuads = new ArrayList<>();
			// Phase 17: the asteroids and comets still draw when the planets are switched off.
			for (PlanetView view : config.showPlanets ? snapshot.planets() : List.<PlanetView>of()) {
				Planet planet = view.planet();
				if (planet == Planet.PLUTO) {
					// Far too faint to see (mag 14), so it's only a label in planet mode, plus a ghostly dot in the scope.
					double[] at = toWorld.apply(view.direction()[0], view.direction()[1], view.direction()[2]);
					if (scoped && Planetarium.snapshot() != null) {
						discQuads += w.disc((float) at[0], (float) at[1], (float) at[2], 2.0F * sizeScale, 0.35F, planet.rgb);
					}
					drawn.add(new Shown(planet, at, 4.0F * sizeScale / pxPerRadian));
					continue;
				}
				float shown = visibility(view.magnitude(), gain, duskLimit, heightFactor);
				if (shown <= 0.01F) {
					// Too faint to see right now (Neptune without the spyglass): still labeled in planet mode.
					double[] at = toWorld.apply(view.direction()[0], view.direction()[1], view.direction()[2]);
					drawn.add(new Shown(planet, at, 4.0F * sizeScale / pxPerRadian));
					continue;
				}
				float intensity = StarStyle.intensityFor((float) view.magnitude() - gain) * shown;
				if (planet == Planetarium.pathPlanet()) {
					intensity = Math.min(1.0F, intensity * FOCUS_BOOST);
				}
				double[] dir = toWorld.apply(view.direction()[0], view.direction()[1], view.direction()[2]);
				float discPx = discPixels(view.magnitude()) * sizeScale;
				double truePx = view.diameterArcsec() / ARCSEC_PER_RADIAN * pxPerRadian;
				if (!scoped) {
					discQuads += w.disc((float) dir[0], (float) dir[1], (float) dir[2], discPx + GLOW_EXTRA_PX * sizeScale,
						intensity * GLOW_INTENSITY, planet.rgb);
					discQuads += w.disc((float) dir[0], (float) dir[1], (float) dir[2], discPx, intensity, planet.rgb);
					drawn.add(new Shown(planet, dir, discPx / 2.0 / pxPerRadian));
					continue;
				}
				float globePx = config.planetSize == PlanetSize.REAL
					? (float) Math.max(truePx, 3.0 * baseSizeScale)
					: (float) Math.max(truePx * boost, discPx);
				int globe = Math.max(4, Math.min(MAX_PICTURE, Math.round(globePx)));
				paint(planet, view, snapshot, toWorld, dir, globe, truePx, ttDays);
				float sidePx = PlanetPainter.size(planet, globe) * (globePx / globe);
				pictureQuads.add(new float[] {(float) dir[0], (float) dir[1], (float) dir[2], sidePx, intensity});
				pictures.add(planet);
				drawn.add(new Shown(planet, dir, globePx / 2.0 / pxPerRadian));
			}
			// Moons: steady discs, only through the spyglass, pushed out by as much as their planet's picture grew.
			if (scoped && config.showPlanets && config.showMoons) {
				for (MoonView moon : snapshot.moons()) {
					if (moon.hidden()) {
						continue;
					}
					PlanetView host = snapshot.planet(moon.moon().planet);
					float shown = moonVisibility(moon, zoom, gain, duskLimit, heightFactor) * Math.min(1.0F, (scopeLevel - 0.5F) * 4.0F);
					if (shown <= 0.01F || !pictures.contains(host.planet())) {
						continue;
					}
					double[] at = moonOnScreen(moon, host, toWorld, pxPerRadian, globeShown(host, pxPerRadian, boost, sizeScale, baseSizeScale, config.planetSize));
					float intensity = StarStyle.deepIntensityFor((float) Math.max(moon.magnitude() - gain, 0.0)) * shown;
					discQuads += w.disc((float) at[0], (float) at[1], (float) at[2], 2.0F * sizeScale, intensity, moonColor(moon.moon()));
					drawn.add(new Shown(moon.moon(), unit(at), sizeScale / pxPerRadian));
				}
			}
			// Asteroids and comets bright enough to see (Phase 17).
			io.github.elixf7.realnightsky.astro.SmallBodies.Snapshot visitors = Planetarium.visitors();
			if (visitors != null) {
				discQuads += SmallBodyRenderer.write(w, visitors, toWorld, pxPerRadian, sizeScale, baseSizeScale, zoom, scopeLevel, gain, duskLimit,
					heightFactor, drawn);
			}
			// The selected planet's (or asteroid's or comet's) path: a dotted trail against the stars, ±90 days.
			double[][] path = Planetarium.path();
			Object pathTarget = Planetarium.pathPlanet();
			int pathRgb = Planetarium.pathPlanet() == null ? 0 : Planetarium.pathPlanet().rgb;
			if (path == null || pathTarget == null) {
				path = Planetarium.visitorPath();
				pathTarget = Planetarium.visitorPathBody();
				pathRgb = pathTarget == null ? 0 : SmallBodyRenderer.color(Planetarium.visitorPathBody());
			}
			if (path != null && pathTarget != null && config.showPlanetPath) {
				// Dotted (playtest, 2026-11-25: the solid streak was distracting): a dot every PATH_SPACING_PX on screen,
				// whatever the zoom, and a clear gap around the planet so the trail never covers it.
				int middle = path.length / 2;
				double[] center = toWorld.apply(path[middle][0], path[middle][1], path[middle][2]);
				double gapPx = PATH_GAP_PX * baseSizeScale;
				for (Shown s : drawn) {
					if (s.target() == pathTarget) {
						gapPx += s.radiusRadians() * pxPerRadian;
					}
				}
				double spacingPx = PATH_SPACING_PX * baseSizeScale;
				double travelled = spacingPx;
				double[] previous = null;
				for (int d = 0; d < path.length; d++) {
					double[] at = toWorld.apply(path[d][0], path[d][1], path[d][2]);
					if (previous != null) {
						travelled += Math.sqrt(sq(at[0] - previous[0]) + sq(at[1] - previous[1]) + sq(at[2] - previous[2])) * pxPerRadian;
					}
					previous = at;
					double fromPlanetPx = Math.sqrt(sq(at[0] - center[0]) + sq(at[1] - center[1]) + sq(at[2] - center[2])) * pxPerRadian;
					// Every 10th day is a slightly bigger dot; it may come a little early so the time marks stay regular.
					boolean tick = (d - middle) % 10 == 0;
					if (travelled < (tick ? spacingPx * 0.5 : spacingPx) || fromPlanetPx < gapPx) {
						continue;
					}
					travelled = 0.0;
					discQuads += w.disc((float) at[0], (float) at[1], (float) at[2], (tick ? PATH_TICK_PX : PATH_DOT_PX) * baseSizeScale,
						PATH_INTENSITY * (tick ? 1.4F : 1.0F), pathRgb);
				}
			}
			for (float[] q : pictureQuads) {
				w.image(q[0], q[1], q[2], q[3], q[3], q[4], 0xFFFFFF);
			}
			try (MeshData mesh = builder.build()) {
				if (mesh != null) {
					RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(0, mesh.vertexBuffer().remaining()), mesh.vertexBuffer());
				}
			}
		}
	}

	/** Zoom from which the famous faint moons (Enceladus, Titania, Oberon, Triton) start to show, and full at 80×. */
	static final float EXCEPTION_ZOOM_FROM = 70.0F;
	/** The faint exceptions are drawn this dim (they're past the deepest zoom's limit: a hint, not a bright dot). */
	static final float EXCEPTION_LEVEL = 0.55F;

	/**
	 * How visible a moon is (Phase 15). Bright moons (to magnitude 9) like stars: dusk, mountaintop, spyglass gain.
	 * Fainter ones (Saturn's Rhea, Tethys, Dione, Iapetus) appear as the zoom's limit reaches them, like the deeper stars.
	 * The famous exceptions fainter than any limit show faintly from 70× (D-023).
	 */
	static float moonVisibility(MoonView moon, float zoom, float gain, float duskLimit, float heightFactor) {
		double mag = moon.magnitude();
		float dusk = StarVisibility.duskVisibility(Math.min((float) mag, SkySpriteRenderer.DEEP_DUSK_MAGNITUDE) - gain, duskLimit);
		if (moon.moon().exception) {
			float t = Math.max(0.0F, Math.min(1.0F, (zoom - EXCEPTION_ZOOM_FROM) / (ScopeMagnification.SPYGLASS_ZOOM * 8 - EXCEPTION_ZOOM_FROM)));
			return EXCEPTION_LEVEL * t * dusk;
		}
		if (mag <= SkySpriteRenderer.DEEP_DUSK_MAGNITUDE) {
			return visibility(mag, gain, duskLimit, heightFactor);
		}
		float limit = ScopeMagnification.deepLimit(zoom);
		return Math.max(0.0F, Math.min(1.0F, (limit - (float) mag) / 0.5F + 1.0F)) * dusk;
	}

	/** Each moon's color (its main surface color, a little brighter). */
	static int moonColor(SolarSystem.Moon m) {
		return switch (m) {
			case IO -> 0xF6E9A8;
			case TITAN -> 0xF0C27A;
			case TRITON -> 0xF2DCD6;
			case IAPETUS, TITANIA, OBERON -> 0xE2DCD4;
			default -> 0xEFE6D0;
		};
	}

	/** How visible something of this magnitude is right now (dusk order, mountaintop limit, spyglass gain). */
	static float visibility(double magnitude, float gain, float duskLimit, float heightFactor) {
		float m = (float) magnitude - gain;
		return StarVisibility.duskVisibility(m, duskLimit) * StarVisibility.mountainVisibility(m, heightFactor);
	}

	/** The diameter the host planet's globe is drawn at, in screen pixels. */
	private static double globeShown(PlanetView host, double pxPerRadian, float boost, float sizeScale, float baseSizeScale, PlanetSize setting) {
		double truePx = host.diameterArcsec() / ARCSEC_PER_RADIAN * pxPerRadian;
		double discPx = discPixels(host.magnitude()) * sizeScale;
		return setting == PlanetSize.REAL ? Math.max(truePx, 3.0 * baseSizeScale) : Math.max(truePx * boost, discPx);
	}

	/**
	 * Where to draw a moon (world direction): at its true offset, but pushed outward by however much the planet's
	 * picture is bigger than the real planet, so the enlarged picture never covers a moon that's really beside it.
	 * A moon crossing in front of the planet stays on its face, scaled with the picture.
	 */
	static double[] moonOnScreen(MoonView moon, PlanetView host, Mat3 toWorld, double pxPerRadian, double globePx) {
		double[] center = toWorld.apply(host.direction()[0], host.direction()[1], host.direction()[2]);
		double[] m = toWorld.apply(moon.direction()[0], moon.direction()[1], moon.direction()[2]);
		Vector3f[] axes = SpriteWriter.screenAxes((float) center[0], (float) center[1], (float) center[2]);
		double ox = (m[0] * axes[0].x + m[1] * axes[0].y + m[2] * axes[0].z) * pxPerRadian;
		double oy = (m[0] * axes[1].x + m[1] * axes[1].y + m[2] * axes[1].z) * pxPerRadian;
		double offset = Math.hypot(ox, oy);
		double trueRadius = host.diameterArcsec() / 2.0 / ARCSEC_PER_RADIAN * pxPerRadian;
		double shownRadius = globePx / 2.0;
		double shownOffset = offset < trueRadius ? offset * shownRadius / trueRadius : offset - trueRadius + shownRadius;
		double k = offset < 1e-9 ? 0.0 : shownOffset / offset / pxPerRadian;
		return new double[] {
			center[0] + (axes[0].x * ox + axes[1].x * oy) * k,
			center[1] + (axes[0].y * ox + axes[1].y * oy) * k,
			center[2] + (axes[0].z * ox + axes[1].z * oy) * k};
	}

	/** Repaints a planet's picture if anything visible about it changed. */
	private static void paint(Planet planet, PlanetView view, SolarSystem.Snapshot snapshot, Mat3 toWorld, double[] dirWorld,
			int globe, double truePx, double ttDays) {
		Vector3f[] axes = SpriteWriter.screenAxes((float) dirWorld[0], (float) dirWorld[1], (float) dirWorld[2]);
		double[] sun = toWorld.apply(view.sunward()[0], view.sunward()[1], view.sunward()[2]);
		float sunX = (float) (sun[0] * axes[0].x + sun[1] * axes[0].y + sun[2] * axes[0].z);
		float sunY = (float) (sun[0] * axes[1].x + sun[1] * axes[1].y + sun[2] * axes[1].z);
		float sunLength = (float) Math.hypot(sunX, sunY);
		if (sunLength > 1e-6F) {
			sunX /= sunLength;
			sunY /= sunLength;
		} else {
			sunX = 1.0F;
			sunY = 0.0F;
		}
		// The planet's real spin (Phase 15): its surface axes, from the IAU model, turned to the image frame (x right,
		// y up, z toward us). The time is rounded so the picture repaints when the turning has moved about a quarter
		// pixel at the disc's center, not every frame.
		double rate = Math.abs(io.github.elixf7.realnightsky.astro.PlanetRotation.elements(planet).wRate());
		double stepDays = rate > 0 ? 90.0 / Math.max(4, globe) / rate : 1.0;
		double turnedAt = Math.floor(ttDays / stepDays) * stepDays;
		io.github.elixf7.realnightsky.astro.PlanetRotation.Orientation o =
			io.github.elixf7.realnightsky.astro.PlanetRotation.orientation(planet, turnedAt, view.direction(), view.distanceAu());
		double[] toward = {-dirWorld[0], -dirWorld[1], -dirWorld[2]};
		double length = Math.sqrt(toward[0] * toward[0] + toward[1] * toward[1] + toward[2] * toward[2]);
		float[] bodyAxes = new float[9];
		double[][] vectors = {o.x(), o.y(), o.pole()};
		for (int k = 0; k < 3; k++) {
			double[] v = toWorld.apply(vectors[k][0], vectors[k][1], vectors[k][2]);
			bodyAxes[k * 3] = quantize((float) (v[0] * axes[0].x + v[1] * axes[0].y + v[2] * axes[0].z), 0.01F);
			bodyAxes[k * 3 + 1] = quantize((float) (v[0] * axes[1].x + v[1] * axes[1].y + v[2] * axes[1].z), 0.01F);
			bodyAxes[k * 3 + 2] = quantize((float) ((v[0] * toward[0] + v[1] * toward[1] + v[2] * toward[2]) / length), 0.01F);
		}
		// The painter dots each pixel's direction with these (surface x, y, pole: their image x, y, z components).
		float[] painterAxes = bodyAxes;
		float poleX = bodyAxes[6];
		float poleY = bodyAxes[7];
		io.github.elixf7.realnightsky.astro.Planets tables = io.github.elixf7.realnightsky.SkyData.planets();
		float marsLs = planet == Planet.MARS && tables != null
			? quantize((float) io.github.elixf7.realnightsky.astro.PlanetRotation.marsSolarLongitude(tables, ttDays), 1.0F) : 0.0F;
		// Moon shadows on the face, scaled with the picture.
		List<Float> shadows = new ArrayList<>();
		if (planet == Planet.JUPITER) {
			double pxPerRadian = truePx / (view.diameterArcsec() / ARCSEC_PER_RADIAN);
			double scale = globe / truePx;
			for (MoonView moon : snapshot.moons()) {
				double[] s = moon.shadowDirection();
				if (moon.moon().planet != planet || s == null) {
					continue;
				}
				double[] sw = toWorld.apply(s[0], s[1], s[2]);
				shadows.add((float) ((sw[0] * axes[0].x + sw[1] * axes[0].y + sw[2] * axes[0].z) * pxPerRadian * scale));
				shadows.add((float) ((sw[0] * axes[1].x + sw[1] * axes[1].y + sw[2] * axes[1].z) * pxPerRadian * scale));
			}
		}
		float[] shadowArray = new float[shadows.size()];
		for (int k = 0; k < shadowArray.length; k++) {
			shadowArray[k] = Math.round(shadows.get(k));
		}
		// Quantize what changes slowly, so the picture is only repainted when a pixel would change.
		PlanetPainter.Params params = new PlanetPainter.Params(planet, globe, quantize(sunX, 0.02F), quantize(sunY, 0.02F),
			quantize((float) view.phaseAngle(), 0.5F), quantize(poleX, 0.02F), quantize(poleY, 0.02F),
			// Ring tilt = the sub-Earth latitude (positive: we see the rings' north face). Astronomy Engine's ring tilt has
			// the opposite sign, which drew the rings' near and far halves swapped (playtest, 2026-11-26: "drawn completely in
			// front of the planet").
			quantize((float) o.subEarthLatitude(), 0.2F), painterAxes, quantize((float) ttDays, 1.0F), marsLs, shadowArray);
		Sprite sprite = sprites.computeIfAbsent(planet, Sprite::new);
		if (sprite.texture != null && same(params, sprite.painted)) {
			return;
		}
		int size = PlanetPainter.size(planet, globe);
		int[] pixels = PlanetPainter.paint(params);
		if (sprite.texture == null || sprite.size != size) {
			Minecraft.getInstance().getTextureManager().release(sprite.id);
			sprite.texture = new DynamicTexture(() -> "Real Night Sky " + planet.id, size, size, true);
			Minecraft.getInstance().getTextureManager().register(sprite.id, sprite.texture);
			sprite.size = size;
		}
		NativeImage image = sprite.texture.getPixels();
		if (image == null) {
			return;
		}
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, pixels[y * size + x]);
			}
		}
		sprite.texture.upload();
		sprite.painted = params;
	}

	private static boolean same(PlanetPainter.Params a, PlanetPainter.@Nullable Params b) {
		return b != null && a.planet() == b.planet() && a.globePx() == b.globePx() && a.sunX() == b.sunX() && a.sunY() == b.sunY()
			&& a.phaseAngle() == b.phaseAngle() && a.poleX() == b.poleX() && a.poleY() == b.poleY() && a.ringTilt() == b.ringTilt()
			&& java.util.Arrays.equals(a.axes(), b.axes()) && a.ttDays() == b.ttDays() && a.marsLs() == b.marsLs()
			&& java.util.Arrays.equals(a.shadows(), b.shadows());
	}

	private static double[] unit(double[] v) {
		double length = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new double[] {v[0] / length, v[1] / length, v[2] / length};
	}

	/** What was drawn this frame (for clicks and the selection marker). */
	public static List<Shown> shown() {
		return drawn;
	}

	/** Where a planet or moon was drawn this frame, or null if it wasn't. */
	public static @Nullable Shown shown(Object target) {
		for (Shown s : drawn) {
			if (s.target() == target) {
				return s;
			}
		}
		return null;
	}

	private static float quantize(float value, float step) {
		return Math.round(value / step) * step;
	}

	static @Nullable GpuBuffer buffer() {
		return buffer;
	}

	static int discQuads() {
		return discQuads;
	}

	/** Planets drawn as pictures this frame, in quad order after the discs. */
	/** Whether this frame shows a resolved planet picture. */
	public static boolean showsPicture(Planet planet) {
		return pictures.contains(planet) && texture(planet) != null;
	}

	static List<Planet> pictures() {
		return pictures;
	}

	static @Nullable DynamicTexture texture(Planet planet) {
		Sprite sprite = sprites.get(planet);
		return sprite == null ? null : sprite.texture;
	}

	static void close() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
		for (Sprite sprite : sprites.values()) {
			Minecraft.getInstance().getTextureManager().release(sprite.id);
		}
		sprites.clear();
	}
}
