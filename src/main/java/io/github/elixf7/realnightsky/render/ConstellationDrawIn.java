package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The "drawing itself" animation for a constellation's lines (Phase 6, playtest 2026-11-23). Pure, unit-tested.
 *
 * Plain idea: start at one star (the one nearest the crosshair) and spread outward through the stick figure, one
 * step of the figure at a time, each line growing from the star already reached toward the next. A whole figure
 * takes about {@link #TARGET_SECONDS}. Pieces not connected to the start (Serpens' two halves, loose lines) start
 * from their own star nearest the starting star, at the same time.
 */
public final class ConstellationDrawIn {
	/** Rough time for a whole figure to draw in, seconds. */
	public static final float TARGET_SECONDS = 0.6F;
	/** Time for one step (one line) is kept within this range, so small figures don't snap and big ones don't crawl. */
	private static final float MIN_STEP = 0.06F;
	private static final float MAX_STEP = 0.18F;

	/** Per-segment timing, indexed like the catalog's segments (only the figure's own range is filled). */
	public final float[] start;
	public final float[] length;
	/** The segment grows from its B end instead of A. */
	public final boolean[] fromB;

	public ConstellationDrawIn(int segments) {
		start = new float[segments];
		length = new float[segments];
		fromB = new boolean[segments];
	}

	/**
	 * Works out the timing for figure c, starting from the star with Hipparcos number {@code seedHip}.
	 *
	 * @return total seconds until the figure is fully drawn
	 */
	public float plan(ConstellationCatalog catalog, int c, int seedHip) {
		int first = catalog.first[c];
		int end = catalog.first[c + 1];
		Map<Integer, float[]> position = new HashMap<>();
		Map<Integer, List<Integer>> neighbours = new HashMap<>();
		for (int s = first; s < end; s++) {
			int a = catalog.ahip[s];
			int b = catalog.bhip[s];
			position.putIfAbsent(a, new float[] {catalog.ax[s], catalog.ay[s], catalog.az[s]});
			position.putIfAbsent(b, new float[] {catalog.bx[s], catalog.by[s], catalog.bz[s]});
			neighbours.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
			neighbours.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
		}
		if (!position.containsKey(seedHip)) {
			seedHip = catalog.ahip[first];
		}
		float[] seed = position.get(seedHip);

		// Breadth-first from the seed; then from each unreached piece's star nearest the seed.
		Map<Integer, Integer> depth = new HashMap<>();
		spread(seedHip, depth, neighbours);
		while (depth.size() < position.size()) {
			int nearest = -1;
			float bestDot = -2;
			for (Map.Entry<Integer, float[]> star : position.entrySet()) {
				if (!depth.containsKey(star.getKey())) {
					float[] p = star.getValue();
					float d = p[0] * seed[0] + p[1] * seed[1] + p[2] * seed[2];
					if (d > bestDot) {
						bestDot = d;
						nearest = star.getKey();
					}
				}
			}
			spread(nearest, depth, neighbours);
		}

		int maxDepth = 0;
		for (int d : depth.values()) {
			maxDepth = Math.max(maxDepth, d);
		}
		float step = Math.max(MIN_STEP, Math.min(MAX_STEP, TARGET_SECONDS / Math.max(1, maxDepth)));
		float total = 0;
		for (int s = first; s < end; s++) {
			int da = depth.get(catalog.ahip[s]);
			int db = depth.get(catalog.bhip[s]);
			fromB[s] = db < da;
			start[s] = Math.min(da, db) * step;
			length[s] = step;
			total = Math.max(total, start[s] + step);
		}
		return total;
	}

	private static void spread(int from, Map<Integer, Integer> depth, Map<Integer, List<Integer>> neighbours) {
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		depth.put(from, 0);
		queue.add(from);
		while (!queue.isEmpty()) {
			int star = queue.poll();
			for (int next : neighbours.get(star)) {
				if (!depth.containsKey(next)) {
					depth.put(next, depth.get(star) + 1);
					queue.add(next);
				}
			}
		}
	}

	/** How much of segment s is drawn (0..1) at {@code age} seconds into the draw-in. */
	public float progress(int s, float age) {
		return Math.max(0.0F, Math.min(1.0F, (age - start[s]) / length[s]));
	}
}
