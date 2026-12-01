package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.data.StarCatalog;
import org.jspecify.annotations.Nullable;

/**
 * Which constellation a point on the sky is in (Phase 8: "Jupiter is in Taurus tonight"). No Minecraft imports.
 *
 * Plain idea: every catalog star knows its constellation, so take the constellation of the nearest naked-eye star.
 * That's right except within a degree or so of a border (the official borders would need a separate table; see
 * research §5).
 */
public final class ConstellationLookup {
	private static final double SEARCH_RADIUS = Math.toRadians(8.0);

	private ConstellationLookup() {}

	/** The constellation abbreviation ("Tau") for a direction (unit, J2000), or null if no star is near. */
	public static @Nullable String near(StarIndex index, double[] direction) {
		StarCatalog catalog = index.catalog();
		double[] best = {-2.0};
		int[] bestStar = {-1};
		index.near(direction, SEARCH_RADIUS, i -> {
			if (catalog.mag[i] > StarCatalog.NAKED_EYE_LIMIT || catalog.constellation[i] < 0) {
				return;
			}
			double cos = direction[0] * catalog.x[i] + direction[1] * catalog.y[i] + direction[2] * catalog.z[i];
			if (cos > best[0]) {
				best[0] = cos;
				bestStar[0] = i;
			}
		});
		return bestStar[0] < 0 ? null : catalog.constellationCode(bestStar[0]);
	}
}
