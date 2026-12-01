package io.github.elixf7.realnightsky.astro;

/**
 * Latitude from where you stand in the world (Phase 11, playtest 2026-11-29). No Minecraft imports, so it's unit-tested.
 *
 * Plain idea: the world's north-south axis (Z) is treated as a line from pole to pole. The Latitude setting is the
 * latitude at Z = 0; walking north (toward negative Z, as on Minecraft's maps) raises it, walking south lowers it,
 * and it stops at the poles. With the default 10,000 blocks from pole to pole, 1 degree is about 56 blocks.
 */
public final class ObserverLatitude {
	/** Limits of the pole-to-pole distance setting (blocks). */
	public static final int MIN_SPAN = 1_000;
	public static final int MAX_SPAN = 200_000;

	private ObserverLatitude() {}

	/**
	 * @param baseDegrees      latitude at Z = 0 (north positive)
	 * @param z                the observer's Z coordinate (south positive, as in Minecraft)
	 * @param poleToPoleBlocks blocks from the north pole to the south pole
	 * @return latitude in degrees, held at ±90 beyond the poles
	 */
	public static double at(double baseDegrees, double z, int poleToPoleBlocks) {
		double degrees = baseDegrees - z / blocksPerDegree(poleToPoleBlocks);
		return Math.max(-90.0, Math.min(90.0, degrees));
	}

	/** Blocks you walk for the sky to shift by one degree. */
	public static double blocksPerDegree(int poleToPoleBlocks) {
		return Math.max(MIN_SPAN, Math.min(MAX_SPAN, poleToPoleBlocks)) / 180.0;
	}
}
