package io.github.elixf7.realnightsky.astro;

/**
 * Which star the player means when they click through the spyglass (Phase 7).
 *
 * Plain idea: look at the stars within a small circle around the crosshair and give each a score: how far it is
 * from the center (as a fraction of the circle) plus a small penalty for being faint. Lowest score wins. So a bright
 * star a little off-center beats a faint one right under the crosshair, which is what people usually mean, but a
 * faint star still wins when you aim right at it and nothing bright is close. Only stars that are actually visible
 * right now (bright enough for the current dusk and zoom) and above the horizon count. No Minecraft imports.
 */
public final class StarPicker {
	/** Pick circle as a fraction of the view's height: about the middle 1/14 of the view. */
	public static final double RADIUS_OF_VIEW = 1.0 / 14.0;
	/** Score penalty per magnitude (tuned in-game: Orion's belt, the Pleiades). */
	public static final double FAINTNESS_WEIGHT = 0.05;

	private StarPicker() {}

	/**
	 * @param d          crosshair direction (equatorial unit vector)
	 * @param up         local zenith in the same frame
	 * @param radius     pick radius (radians)
	 * @param faintest   faintest magnitude visible right now
	 * @return the picked star's catalog index, or -1
	 */
	public static int pick(StarIndex index, double[] d, double[] up, double radius, float faintest) {
		double[] score = pickScored(index, d, up, radius, faintest);
		return (int) score[1];
	}

	/**
	 * Like {@link #pick}, but returns {score, index} (index -1 and score +∞ when nothing is in range), so picks from
	 * two star lists (the HYG catalog and the deeper stars, Phase 13) can be compared.
	 */
	public static double[] pickScored(StarIndex index, double[] d, double[] up, double radius, float faintest) {
		float[] mags = index.mag;
		double cosRadius = Math.cos(radius);
		double[] best = {Double.POSITIVE_INFINITY};
		int[] bestStar = {-1};
		index.near(d, radius, i -> {
			if (mags[i] > faintest) {
				return;
			}
			double x = index.x[i], y = index.y[i], z = index.z[i];
			double cos = d[0] * x + d[1] * y + d[2] * z;
			if (cos < cosRadius || up[0] * x + up[1] * y + up[2] * z < 0.0) {
				return;
			}
			double angle = Math.acos(Math.min(1.0, cos));
			double score = angle / radius + FAINTNESS_WEIGHT * mags[i];
			if (score < best[0]) {
				best[0] = score;
				bestStar[0] = i;
			}
		});
		return new double[] {best[0], bestStar[0]};
	}
}
