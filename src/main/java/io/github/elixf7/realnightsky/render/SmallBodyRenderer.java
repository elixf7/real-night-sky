package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import java.util.List;

/**
 * Draws the asteroids and comets that are bright enough to see (Phase 17), into the planet renderer's buffer.
 *
 * Plain idea: through a small telescope an asteroid looks exactly like a star, so it's drawn as a small steady dot,
 * slightly grey-gold, shown by the same rule as the stars and Saturn's faint moons: naked eye to about 6.5, then each
 * zoom step's limit, to 10.5 at 80× (D-025). Scoped comets get a coma and curved dust fan when active.
 * Spacecraft icons are placed on the HUD by VisitorMarkers.
 * Thin on purpose: all the astronomy is in {@link SmallBodies}.
 */
final class SmallBodyRenderer {
	/** Space for four asteroid dots and three scoped comet pictures. */
	static final int MAX_QUADS = 4 * 32 + 3 * CometPainter.MAX_QUADS;
	/** Asteroids: a little grey-gold, so they're stars at a glance but not quite (art gate may adjust). */
	static final int ASTEROID_RGB = 0xE8DCBC;
	/** Greenish white for comet dots and paths. */
	static final int COMET_RGB = 0xD4F0DA;

	private SmallBodyRenderer() {}

	/** The color a visitor's dot and path use. */
	static int color(SmallBody body) {
		return body.kind == SmallBody.Kind.COMET ? COMET_RGB : ASTEROID_RGB;
	}

	/**
	 * Writes the dots and records them as drawn (so they can be clicked and bracketed).
	 *
	 * @return quads written
	 */
	static int write(SpriteWriter w, SmallBodies.Snapshot visitors, Mat3 toWorld, double pxPerRadian, float sizeScale, float resolutionScale, float zoom,
			float scopeLevel, float gain, float duskLimit, float heightFactor, List<PlanetRenderer.Shown> drawn) {
		int quads = 0;
		for (SmallBodies.View view : visitors.views().values()) {
			SmallBody body = view.body();
			if (!view.visible() || !Planetarium.shows(body)) {
				continue;
			}
			float shown = visibility(view.magnitude(), zoom, scopeLevel, gain, duskLimit, heightFactor);
			if (shown <= 0.01F) {
				continue;
			}
			double[] at = toWorld.apply(view.direction()[0], view.direction()[1], view.direction()[2]);
			float m = (float) view.magnitude();
			float intensity = (m <= SkySpriteRenderer.DEEP_DUSK_MAGNITUDE ? StarStyle.intensityFor(m - gain) : StarStyle.deepIntensityFor(m))
				* shown / PLANET_BRIGHTNESS;
			float diameter = Math.max(2.0F, Math.min(5.0F, StarStyle.squarePixels(m - gain))) * sizeScale;
			double[] tailWitness = null;
			if (body.kind == SmallBody.Kind.COMET && scopeLevel >= 0.5F && view.tailLengthDeg() > 0) {
				var comet = CometPainter.write(w, view, toWorld, at, pxPerRadian, resolutionScale, intensity);
				quads += comet.quads();
				tailWitness = comet.tailWitness();
				diameter = CometPainter.comaPixels(Math.toRadians(view.tailLengthDeg()), pxPerRadian, resolutionScale);
			} else {
				quads += w.disc((float) at[0], (float) at[1], (float) at[2], diameter, intensity, color(body));
			}
			drawn.add(new PlanetRenderer.Shown(body, at, diameter / 2.0 / pxPerRadian, tailWitness));
		}
		return quads;
	}

	/** The planet buffer is drawn {@code PLANET_BRIGHTNESS} brighter; dots shouldn't be, they're star-like. */
	private static final float PLANET_BRIGHTNESS = 1.4F;

	/**
	 * How visible a dot of this magnitude is: like a star to magnitude 9 (dusk order, mountaintop, spyglass gain), and
	 * past that only through the spyglass, as the zoom's limit reaches it (like Saturn's faint moons, Phase 15).
	 */
	static float visibility(double magnitude, float zoom, float scopeLevel, float gain, float duskLimit, float heightFactor) {
		if (magnitude <= SkySpriteRenderer.DEEP_DUSK_MAGNITUDE) {
			return PlanetRenderer.visibility(magnitude, gain, duskLimit, heightFactor);
		}
		if (scopeLevel < 0.5F) {
			return 0.0F;
		}
		float dusk = StarVisibility.duskVisibility(SkySpriteRenderer.DEEP_DUSK_MAGNITUDE - gain, duskLimit);
		float limit = ScopeMagnification.deepLimit(zoom);
		return Math.max(0.0F, Math.min(1.0F, (limit - (float) magnitude) / 0.5F + 1.0F)) * dusk;
	}
}
