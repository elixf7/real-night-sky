package io.github.elixf7.realnightsky.config;

import java.util.Locale;

/**
 * Which environment the sky is tuned for (Phase 11).
 *
 * Plain idea: a shader pack changes how our colors reach the screen, so the same numbers look different with and
 * without one. Each look is a tuned set of numbers for one environment; {@link #AUTO} picks the right one by itself.
 */
public enum SkyLook {
	/** Follow what's running: no pack → {@link #VANILLA}, Complementary → {@link #COMPLEMENTARY}, else {@link #OTHER_SHADERS}. */
	AUTO,
	/** Minecraft without a shader pack. */
	VANILLA,
	/** Complementary Reimagined and Unbound (the look the mod was designed under). */
	COMPLEMENTARY,
	/** Any other shader pack. */
	OTHER_SHADERS;

	/**
	 * The look actually used this frame; never {@link #AUTO}.
	 *
	 * @param packInUse whether a shader pack is active
	 * @param packName  the active pack's name ("" when unknown)
	 */
	public SkyLook resolve(boolean packInUse, String packName) {
		if (this != AUTO) {
			return this;
		}
		if (!packInUse) {
			return VANILLA;
		}
		// An unknown name still means a pack is on; Complementary is what the mod is built and tested against.
		return packName.isEmpty() || isComplementary(packName) ? COMPLEMENTARY : OTHER_SHADERS;
	}

	/** Reimagined, Unbound and Euphoria Patches builds all carry "Complementary" in the pack name. */
	public static boolean isComplementary(String packName) {
		return packName.toLowerCase(Locale.ROOT).contains("complementary");
	}
}
