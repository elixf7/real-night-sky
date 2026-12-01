package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.data.StarCatalog;
import java.util.Arrays;
import java.util.function.IntConsumer;
import org.jspecify.annotations.Nullable;

/**
 * A grid over the sky so we can find the stars near a direction without checking all 83,479 (Phase 7 picking).
 *
 * Plain idea: chop the space around the sky sphere into small cubes (about 2° across) and file every star under
 * the cube it falls in. To find stars near the crosshair, look only in the handful of cubes around it.
 * No Minecraft imports.
 */
public final class StarIndex {
	/** Cube size, in units of the unit sphere (≈ 2° of arc). */
	static final double CELL = 0.035;
	private static final int N = (int) Math.ceil(2.0 / CELL) + 1;

	/** Sorted distinct cell keys, and where each cell's stars start in {@link #members}. */
	private final int[] keys;
	private final int[] starts;
	private final int[] members;
	private final @Nullable StarCatalog catalog;
	/** Star positions (unit vectors) and magnitudes, from whichever catalog this grid covers. */
	public final float[] x, y, z, mag;

	public StarIndex(StarCatalog catalog) {
		this(catalog, catalog.x, catalog.y, catalog.z, catalog.mag, catalog.count);
	}

	/** A grid over any star list (Phase 13: the deeper stars too). */
	public StarIndex(float[] x, float[] y, float[] z, float[] mag, int count) {
		this(null, x, y, z, mag, count);
	}

	private StarIndex(@Nullable StarCatalog catalog, float[] x, float[] y, float[] z, float[] mag, int count) {
		this.catalog = catalog;
		this.x = x;
		this.y = y;
		this.z = z;
		this.mag = mag;
		long[] packed = new long[count];
		for (int i = 0; i < count; i++) {
			packed[i] = ((long) key(x[i], y[i], z[i]) << 32) | i;
		}
		Arrays.sort(packed);
		members = new int[count];
		int[] keyList = new int[count];
		int[] startList = new int[count + 1];
		int cells = 0;
		int previous = -1;
		for (int i = 0; i < count; i++) {
			int key = (int) (packed[i] >>> 32);
			members[i] = (int) packed[i];
			if (key != previous) {
				keyList[cells] = key;
				startList[cells] = i;
				cells++;
				previous = key;
			}
		}
		startList[cells] = count;
		keys = Arrays.copyOf(keyList, cells);
		starts = Arrays.copyOf(startList, cells + 1);
	}

	private static int cell(double v) {
		return Math.max(0, Math.min(N - 1, (int) Math.floor((v + 1.0) / CELL)));
	}

	private static int key(double x, double y, double z) {
		return (cell(x) * N + cell(y)) * N + cell(z);
	}

	/**
	 * Calls {@code out} with every star that might be within {@code radius} radians of direction d (a superset:
	 * callers check the real angle).
	 */
	public void near(double[] d, double radius, IntConsumer out) {
		double chord = 2.0 * Math.sin(Math.min(Math.PI, radius) / 2.0);
		int x0 = cell(d[0] - chord), x1 = cell(d[0] + chord);
		int y0 = cell(d[1] - chord), y1 = cell(d[1] + chord);
		int z0 = cell(d[2] - chord), z1 = cell(d[2] + chord);
		for (int ix = x0; ix <= x1; ix++) {
			for (int iy = y0; iy <= y1; iy++) {
				for (int iz = z0; iz <= z1; iz++) {
					int found = Arrays.binarySearch(keys, (ix * N + iy) * N + iz);
					if (found >= 0) {
						for (int k = starts[found]; k < starts[found + 1]; k++) {
							out.accept(members[k]);
						}
					}
				}
			}
		}
	}

	/**
	 * Like {@link #near}, but only stars with an index below {@code end}. Within a cell, stars are filed in index
	 * order, so for a catalog sorted brightest first this is "stars brighter than a limit", and each cell stops early.
	 */
	public void near(double[] d, double radius, int end, IntConsumer out) {
		double chord = 2.0 * Math.sin(Math.min(Math.PI, radius) / 2.0);
		int x0 = cell(d[0] - chord), x1 = cell(d[0] + chord);
		int y0 = cell(d[1] - chord), y1 = cell(d[1] + chord);
		int z0 = cell(d[2] - chord), z1 = cell(d[2] + chord);
		for (int ix = x0; ix <= x1; ix++) {
			for (int iy = y0; iy <= y1; iy++) {
				for (int iz = z0; iz <= z1; iz++) {
					int found = Arrays.binarySearch(keys, (ix * N + iy) * N + iz);
					if (found >= 0) {
						for (int k = starts[found]; k < starts[found + 1] && members[k] < end; k++) {
							out.accept(members[k]);
						}
					}
				}
			}
		}
	}

	/** The HYG catalog this grid was built from, or null for a grid over another star list. */
	public @Nullable StarCatalog catalog() {
		return catalog;
	}
}
