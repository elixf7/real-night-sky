package io.github.elixf7.realnightsky.render;

/**
 * How bright deep-sky pictures and the Milky Way are, from your height and the object's size (Phase 9). No Minecraft
 * imports, so it's unit-tested.
 *
 * Plain idea (playtest, 2026-11-25, after trying it in game): like the stars, these are faint from the ground and come
 * out from mountaintops. Big objects (the Magellanic Clouds, the Hyades) spread their light over a lot of sky, so
 * they stay dimmer than small ones; Andromeda and the other smaller naked-eye objects stay easy to make out once
 * you're up high. Through the spyglass pictures are brighter, but still dimmer from low ground, the biggest dimmest.
 */
public final class DeepSkyVisibility {
	/** Objects up to this size (arcminutes) count as small; from {@link #BIG_ARCMIN} as big. */
	static final float SMALL_ARCMIN = 200.0F;
	static final float BIG_ARCMIN = 500.0F;
	/** Naked-eye picture level on the ground and at the full mountaintop bonus, for small and for big objects. */
	static final float GROUND_SMALL = 0.38F;
	static final float GROUND_BIG = 0.08F;
	static final float PEAK_SMALL = 1.35F;
	static final float PEAK_BIG = 0.32F;
	/** Through the spyglass: full level from a mountaintop, this much on the ground; big objects dimmed to {@link #SCOPED_BIG}. */
	static final float SCOPED_GROUND = 0.45F;
	static final float SCOPED_BIG = 0.6F;
	/** Milky Way level on the ground and at the full mountaintop bonus (peak lowered from 1.0: "too bright" up high, playtest, 2026-11-29). */
	static final float MILKY_WAY_GROUND = 0.36F;
	static final float MILKY_WAY_PEAK = 0.75F;
	/**
	 * Star dust on the ground: only this share of the specks shows, at this extra dimming (playtest, 2026-11-25: from the
	 * ground the dense dust made the band "very dominant"). From a peak the dust is held back a little too, so the band
	 * reads as a glow with sparkle in it rather than a spray of specks (playtest screenshots, 2026-11-25).
	 */
	static final float DUST_SHARE_GROUND = 0.3F;
	static final float DUST_LEVEL_GROUND = 0.45F;
	static final float DUST_SHARE_PEAK = 0.8F;
	static final float DUST_LEVEL_PEAK = 0.75F;
	/** The glow itself gets this much extra from a peak, to carry the band's shape. */
	static final float GLOW_PEAK_BOOST = 1.3F;

	/**
	 * Twilight for spread-out glows (playtest, 2026-11-25: the Magellanic Clouds hung around far too long at dawn). A glow's
	 * visibility depends on its <i>surface brightness</i> (magnitude per square arcminute), not its total magnitude: the
	 * LMC totals mag 0.9 but spreads it over ~78 square degrees, so in real life it needs a properly dark sky. Surface
	 * brightness minus this offset gives the star magnitude whose dusk fade the glow follows (LMC and SMC → ~6.5, the
	 * last to come out; Andromeda 5.3; Orion Nebula 5.0; Pleiades 3.5).
	 */
	static final float DIFFUSE_OFFSET = 8.0F;
	/** Cap on that magnitude, so even the faintest glows are fully in once the sky is fully dark (dusk limit 7.5). */
	static final float DIFFUSE_MAX = 6.5F;

	private DeepSkyVisibility() {}

	/** Surface brightness in magnitudes per square arcminute, over the object's ellipse. */
	public static float surfaceBrightness(float magnitude, float majorArcmin, float minorArcmin) {
		float major = Math.max(1.0F, majorArcmin);
		float minor = minorArcmin > 0.0F ? minorArcmin : major;
		double area = Math.PI / 4.0 * major * minor;
		return (float) (magnitude + 2.5 * Math.log10(area));
	}

	/**
	 * The star magnitude whose dusk/dawn fade this object follows: the brighter-looking of its total light (which the
	 * spyglass's gain helps, as for stars) and its surface brightness (which no telescope can raise, so big glows still
	 * need a dark sky through the spyglass).
	 */
	public static float twilightMagnitude(float magnitude, float majorArcmin, float minorArcmin, float gain) {
		float point = Math.min(magnitude, 6.0F) - gain;
		float diffuse = Math.min(DIFFUSE_MAX, surfaceBrightness(magnitude, majorArcmin, minorArcmin) - DIFFUSE_OFFSET);
		return Math.max(point, diffuse);
	}

	/** 0 for small objects, 1 for big ones (by the long axis, in arcminutes), smooth in between on a log scale. */
	public static float bigness(float majorArcmin) {
		double t = Math.log(Math.max(1.0F, majorArcmin) / SMALL_ARCMIN) / Math.log(BIG_ARCMIN / SMALL_ARCMIN);
		return smoothstep((float) t);
	}

	/**
	 * Brightness multiplier for a deep-sky picture.
	 *
	 * @param majorArcmin  the object's size
	 * @param heightFactor 0 on the ground .. 1 at the full mountaintop bonus (StarVisibility.heightFactor)
	 * @param scoped       looking through the spyglass
	 */
	public static float level(float majorArcmin, float heightFactor, boolean scoped) {
		float big = bigness(majorArcmin);
		if (scoped) {
			// Height matters through the spyglass too, so raising it from the ground isn't a sudden jump in brightness.
			return lerp(1.0F, SCOPED_BIG, big) * lerp(SCOPED_GROUND, 1.0F, clamp01(heightFactor));
		}
		float ground = lerp(GROUND_SMALL, GROUND_BIG, big);
		float peak = lerp(PEAK_SMALL, PEAK_BIG, big);
		return lerp(ground, peak, clamp01(heightFactor));
	}

	/** Surface brightness (mag per square arcminute) from which pictures start dimming, and where they reach {@link #FAINT_FLOOR}. */
	static final float FAINT_FROM = 14.0F;
	static final float FAINT_TO = 15.5F;
	static final float FAINT_FLOOR = 0.5F;

	/**
	 * Extra dimming for glows that are faint per square arcminute (Phase 14, needed before Phase 16 adds NGC 7000, the
	 * Helix, IC 1613...): size alone ({@link #level}) let a big faint galaxy glow like Andromeda. 1 up to surface
	 * brightness {@link #FAINT_FROM} (Andromeda 13.3, M33 13.8, the Orion Nebula 13.0), down to {@link #FAINT_FLOOR}
	 * at {@link #FAINT_TO} and fainter (IC 1613 ≈ 14.9 → 0.7).
	 */
	public static float faintness(float magnitude, float majorArcmin, float minorArcmin) {
		float sb = surfaceBrightness(magnitude, majorArcmin, minorArcmin);
		return lerp(1.0F, FAINT_FLOOR, clamp01((sb - FAINT_FROM) / (FAINT_TO - FAINT_FROM)));
	}

	/**
	 * Picture level for glows that shine mostly in deep-red hydrogen light (Phase 16: the North America, California,
	 * Veil and Heart nebulae...). Their light per square arcminute matches Andromeda's on paper, but dark-adapted eyes
	 * barely see that red, which is why observers use filters for them; without this they glowed like Andromeda.
	 */
	public static final float RED_GLOW = 0.6F;

	/** Milky Way multiplier from height: a little dimmer on the ground, clearly brighter from mountaintops. */
	public static float milkyWay(float heightFactor) {
		return lerp(MILKY_WAY_GROUND, MILKY_WAY_PEAK, clamp01(heightFactor));
	}

	/** Extra dimming of the star dust from height (on top of {@link #milkyWay}). */
	public static float dustLevel(float heightFactor) {
		return lerp(DUST_LEVEL_GROUND, DUST_LEVEL_PEAK, clamp01(heightFactor));
	}

	/** Share of the star dust specks shown from this height (fewer from the ground, like the faint stars). */
	public static float dustShare(float heightFactor) {
		return lerp(DUST_SHARE_GROUND, DUST_SHARE_PEAK, clamp01(heightFactor));
	}

	/** Extra for the glow alone (not the dust) from height: 1 on the ground, {@link #GLOW_PEAK_BOOST} at the peak. */
	public static float glowBoost(float heightFactor) {
		return lerp(1.0F, GLOW_PEAK_BOOST, clamp01(heightFactor));
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float clamp01(float x) {
		return Math.max(0.0F, Math.min(1.0F, x));
	}

	private static float smoothstep(float x) {
		float t = clamp01(x);
		return t * t * (3.0F - 2.0F * t);
	}
}
