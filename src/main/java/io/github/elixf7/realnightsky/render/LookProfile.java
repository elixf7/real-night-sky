package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.config.SkyLook;

/**
 * The tuned numbers for one {@link SkyLook} (Phase 11). No Minecraft imports on purpose.
 *
 * Plain idea: the renderer asks this record "how bright?" instead of using fixed constants, so each environment can
 * have its own answer. The Complementary profile holds the numbers the mod was designed with and must not change
 * (playtest, 2026-11-28: "love the current Complementary Reimagined look"); {@code LookProfileTest} guards it.
 *
 * @param sqrtColors  write colors as their square root, for packs that square them (Complementary's custom-sky path)
 * @param starLevel   overall star brightness at full night
 * @param planetBoost extra brightness for naked-eye planet discs, on top of {@code starLevel}
 * @param faintLift   exponent applied to levels below 1 (1 = none; below 1 lifts faint light, as a pack's output curve does)
 * @param glowGain    Milky Way glow multiplier
 * @param dustGain    Milky Way star-dust multiplier
 * @param deepSkyGain nebula, cluster and galaxy picture multiplier
 * @param artGain     constellation art multiplier
 * @param lineGain    constellation line multiplier
 * @param horizonFade dim stars and the Milky Way toward the horizon ourselves, because nothing else does
 */
public record LookProfile(boolean sqrtColors, float starLevel, float planetBoost, float faintLift,
		float glowGain, float dustGain, float deepSkyGain, float artGain, float lineGain, boolean horizonFade) {
	/** Today's look under Complementary: the old BRIGHTNESS_BOOST (1.25) and PLANET_BRIGHTNESS (1.4), nothing else. */
	public static final LookProfile COMPLEMENTARY = new LookProfile(true, 1.25F, 1.4F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, false);
	/**
	 * Vanilla (candidate C, picked from screenshots, 2026-11-29). Vanilla's sky is pure black, nothing softens
	 * the stars and nothing fades the sky toward the horizon, so: stars a little lower (they no longer clip to pure
	 * white), the Milky Way and deep-sky pictures brighter (so they clear the darkest shades a monitor can show), and our
	 * own horizon fade. Measurements: Phase 11 research, section 7.
	 */
	public static final LookProfile VANILLA = new LookProfile(false, 0.9F, 1.4F, 1.0F, 1.5F, 1.2F, 1.3F, 1.0F, 1.0F, true);
	/** Other packs start from the Complementary numbers. */
	public static final LookProfile OTHER_SHADERS = COMPLEMENTARY;

	/** The profile for a resolved look ({@link SkyLook#AUTO} is treated as Complementary; resolve it first). */
	public static LookProfile of(SkyLook look) {
		return switch (look) {
			case VANILLA -> VANILLA;
			case OTHER_SHADERS -> OTHER_SHADERS;
			case AUTO, COMPLEMENTARY -> COMPLEMENTARY;
		};
	}

	/** The same profile with or without the square root (the F9 debug key turns it off). */
	public LookProfile withSqrtColors(boolean sqrt) {
		return sqrt == sqrtColors ? this : new LookProfile(sqrt, starLevel, planetBoost, faintLift, glowGain, dustGain, deepSkyGain, artGain, lineGain, horizonFade);
	}

	/**
	 * The RGB multiplier for a per-draw level: lifted if this look lifts faint light, then square-rooted if the pack
	 * will square it. Levels of 1 and above are never lifted (they're already at or past full brightness).
	 */
	public float encode(float level) {
		float lifted = faintLift == 1.0F || level <= 0.0F || level >= 1.0F ? level : (float) Math.pow(level, faintLift);
		return sqrtColors ? (float) Math.sqrt(lifted) : lifted;
	}
}
