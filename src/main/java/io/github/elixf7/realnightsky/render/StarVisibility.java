package io.github.elixf7.realnightsky.render;

/**
 * Which stars you can see right now, and how bright, from twilight and from your height (Phase 5, D-017).
 * No Minecraft imports on purpose. This never changes how a star looks, only whether and how strongly it shows.
 *
 * Plain idea:
 * <ul>
 *   <li><b>Dusk order:</b> as the sun sinks, a "dusk limit" magnitude rises; a star fades in once the limit passes
 *       it, so the brightest stars appear first and the faint ones last (reversed at dawn).</li>
 *   <li><b>Mountaintop bonus:</b> above {@link #MOUNTAIN_START_Y}, a height factor grows to 1 at the configured
 *       full-bonus height; it reveals stars down to mag 6.5 and makes stars (mostly faint ones) brighter.</li>
 * </ul>
 */
public final class StarVisibility {
	/** Sun altitude (degrees) at which the first, brightest stars start to show. */
	public static final float FIRST_STARS_SUN_ALTITUDE = 1.0F;
	/** Sun altitude (degrees) at which every star is fully in. Real full darkness is −18°; shortened for Minecraft. */
	public static final float ALL_STARS_SUN_ALTITUDE = -10.0F;
	/** Dusk limit at {@link #FIRST_STARS_SUN_ALTITUDE}: only Sirius (−1.44) is partly in. */
	public static final float DUSK_LIMIT_START = -1.0F;
	/** Magnitudes over which a star fades in once the dusk limit passes it. */
	public static final float DUSK_FADE_MAGNITUDES = 1.0F;
	/** Dusk limit at {@link #ALL_STARS_SUN_ALTITUDE}: past the faintest star plus its fade, so all are fully in. */
	public static final float DUSK_LIMIT_END = 6.5F + DUSK_FADE_MAGNITUDES;

	/** Faintest star shown on the ground: today's look (StarStyle.DEFAULT_MAX_MAGNITUDE). */
	public static final float GROUND_LIMIT = StarStyle.DEFAULT_MAX_MAGNITUDE;
	/** Extra magnitudes revealed at the full mountaintop bonus (5.5 → 6.5: about 3× as many stars). */
	public static final float MOUNTAIN_EXTRA_MAGNITUDES = 1.0F;
	/** Magnitudes over which a mountain-revealed star fades in. */
	public static final float MOUNTAIN_FADE_MAGNITUDES = 0.5F;
	/** Eye height where the bonus starts: above plains (~Y 64–75) and most hills. */
	public static final float MOUNTAIN_START_Y = 80.0F;
	/** Brightness gain at the full bonus: brightest stars (mag ≤ 2) and faintest (mag 6.5). */
	public static final float BOOST_BRIGHT = 0.15F;
	public static final float BOOST_FAINT = 0.40F;

	private StarVisibility() {}

	/** The dusk limit magnitude for a sun altitude in degrees (rises as the sun sinks). */
	public static float duskLimit(float sunAltitudeDegrees) {
		float t = (FIRST_STARS_SUN_ALTITUDE - sunAltitudeDegrees) / (FIRST_STARS_SUN_ALTITUDE - ALL_STARS_SUN_ALTITUDE);
		return DUSK_LIMIT_START + (DUSK_LIMIT_END - DUSK_LIMIT_START) * clamp01(t);
	}

	/** Dimming per airmass for {@link #extinction} (also the Milky Way glow's own fade since Phase 9). */
	static final double EXTINCTION = 0.22;

	/**
	 * How much light gets through the air at this height above the horizon (Phase 11): 1 straight up, about 0.8 at
	 * 30°, 0.35 at 10°, 0.1 at 5°, 0 at and below the horizon. Real starlight fades like this (more air to look
	 * through low down). Shader packs fade the sky toward the horizon themselves; vanilla doesn't, so the Vanilla look
	 * applies this.
	 *
	 * @param sinAltitude sine of the altitude (the direction's dot product with "up")
	 */
	public static float extinction(double sinAltitude) {
		if (sinAltitude <= 0.0) {
			return 0.0F;
		}
		double airmass = 1.0 / Math.max(sinAltitude, Math.sin(Math.toRadians(1.0)));
		return (float) Math.exp(-EXTINCTION * (airmass - 1.0));
	}

	/** 0..1: how far a star of this magnitude has faded in at this dusk limit. */
	public static float duskVisibility(float magnitude, float duskLimit) {
		return smoothstep((duskLimit - magnitude) / DUSK_FADE_MAGNITUDES);
	}

	/**
	 * 0..1: the mountaintop factor for an eye height. 0 at or below {@link #MOUNTAIN_START_Y}, 1 at
	 * {@code fullBonusY}, smooth in between; the ramp stretches to fit whatever full-bonus height is set.
	 */
	public static float heightFactor(double eyeY, double fullBonusY) {
		double top = Math.max(MOUNTAIN_START_Y + 10.0, fullBonusY);
		return smoothstep((float) ((eyeY - MOUNTAIN_START_Y) / (top - MOUNTAIN_START_Y)));
	}

	/**
	 * 0..1: whether a star is in the set you can see from this height. Stars to {@link #GROUND_LIMIT} always are;
	 * fainter ones fade in as the factor grows (none at factor 0, all to 6.5 at factor 1).
	 */
	public static float mountainVisibility(float magnitude, float heightFactor) {
		if (magnitude <= GROUND_LIMIT) {
			return 1.0F;
		}
		// Faintest fully visible star: GROUND_LIMIT − fade at factor 0 (so nothing past 5.5 shows), 6.5 at factor 1.
		float limit = GROUND_LIMIT - MOUNTAIN_FADE_MAGNITUDES + heightFactor * (MOUNTAIN_EXTRA_MAGNITUDES + MOUNTAIN_FADE_MAGNITUDES);
		return clamp01((limit - magnitude) / MOUNTAIN_FADE_MAGNITUDES + 1.0F);
	}

	/** Brightness multiplier from height: 1 at factor 0, up to 1 + {@link #BOOST_FAINT} for the faintest stars. */
	public static float brightnessBoost(float magnitude, float heightFactor) {
		float faintness = clamp01((magnitude - 2.0F) / (6.5F - 2.0F));
		return 1.0F + heightFactor * (BOOST_BRIGHT + (BOOST_FAINT - BOOST_BRIGHT) * faintness);
	}

	/** The faintest magnitude currently showing (for the /nightsky readout). */
	public static float nakedEyeLimit(float duskLimit, float heightFactor) {
		float mountain = GROUND_LIMIT + heightFactor * MOUNTAIN_EXTRA_MAGNITUDES;
		return Math.min(mountain, duskLimit - DUSK_FADE_MAGNITUDES / 2);
	}

	/** Sun altitude in degrees from Minecraft's sun angle (radians, 0 = noon) and the shader pack's tilt (degrees). */
	public static float sunAltitude(float sunAngle, float packTiltDegrees) {
		double sin = Math.cos(sunAngle) * Math.cos(Math.toRadians(packTiltDegrees));
		return (float) Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, sin))));
	}

	private static float clamp01(float x) {
		return Math.max(0.0F, Math.min(1.0F, x));
	}

	private static float smoothstep(float x) {
		float t = clamp01(x);
		return t * t * (3.0F - 2.0F * t);
	}
}
