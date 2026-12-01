package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.data.ConstellationCatalog;

/**
 * Which constellation the player is pointing at (Phase 6, left-click with a spyglass).
 *
 * Plain idea: for every figure, find the point on its lines closest to the crosshair and measure the angle to it.
 * The figure with the smallest angle wins, if that angle is within the pick radius. Points below the horizon don't
 * count, so you can't name a constellation that has set. No Minecraft imports.
 *
 * All directions are unit vectors in the catalog's equatorial frame. A line between two stars on the sky is a
 * great-circle arc, so "closest point" is spherical geometry, not flat.
 */
public final class ConstellationPicker {
	/**
	 * How far from a figure's lines the crosshair may be, in degrees, both to show it ("near the crosshair") and to
	 * name it with a click (playtest: "within a certain angle"). Tuned in-game.
	 */
	public static final double DEFAULT_RADIUS_DEGREES = 12.0;

	private ConstellationPicker() {}

	/**
	 * @param d         crosshair direction (equatorial unit vector)
	 * @param up        the local "up" (zenith) direction in the same frame; points with {@code up · p < 0} are below
	 *                  the horizon
	 * @param maxRadians pick radius
	 * @return the picked constellation's index, or -1 if none is in range
	 */
	public static int pick(ConstellationCatalog catalog, double[] d, double[] up, double maxRadians) {
		double[] angles = new double[catalog.count()];
		angles(catalog, d, up, angles);
		int best = -1;
		double bestAngle = maxRadians;
		for (int c = 0; c < angles.length; c++) {
			if (angles[c] <= bestAngle) {
				bestAngle = angles[c];
				best = c;
			}
		}
		return best;
	}

	/**
	 * Angle (radians) from direction d to every figure's lines, counting only points above the horizon
	 * ({@code +∞} for a figure with none in view).
	 *
	 * @param out one entry per constellation
	 */
	public static void angles(ConstellationCatalog catalog, double[] d, double[] up, double[] out) {
		double[] closest = new double[3];
		for (int c = 0; c < catalog.count(); c++) {
			double best = Double.POSITIVE_INFINITY;
			for (int s = catalog.first[c]; s < catalog.first[c + 1]; s++) {
				double angle = angleToSegment(d,
					catalog.ax[s], catalog.ay[s], catalog.az[s], catalog.bx[s], catalog.by[s], catalog.bz[s], closest);
				if (angle < best && dot(up, closest) >= 0.0) {
					best = angle;
				}
			}
			out[c] = best;
		}
	}

	/**
	 * Angle (radians) from direction d to the great-circle arc A–B (the shorter arc), and the closest point on it.
	 *
	 * @param closestOut receives the closest point on the arc (unit vector)
	 */
	static double angleToSegment(double[] d, double ax, double ay, double az, double bx, double by, double bz, double[] closestOut) {
		// Normal of the great circle through A and B.
		double nx = ay * bz - az * by;
		double ny = az * bx - ax * bz;
		double nz = ax * by - ay * bx;
		double nLength = Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (nLength > 1e-9) {
			nx /= nLength;
			ny /= nLength;
			nz /= nLength;
			// Project d onto the circle's plane; that's the closest point on the full circle.
			double dn = d[0] * nx + d[1] * ny + d[2] * nz;
			double px = d[0] - dn * nx;
			double py = d[1] - dn * ny;
			double pz = d[2] - dn * nz;
			double pLength = Math.sqrt(px * px + py * py + pz * pz);
			if (pLength > 1e-9) {
				px /= pLength;
				py /= pLength;
				pz /= pLength;
				// It's on the arc if it lies between A and B, going around the circle in the direction of the normal.
				boolean afterA = tripleProduct(ax, ay, az, px, py, pz, nx, ny, nz) >= 0.0;
				boolean beforeB = tripleProduct(px, py, pz, bx, by, bz, nx, ny, nz) >= 0.0;
				if (afterA && beforeB) {
					closestOut[0] = px;
					closestOut[1] = py;
					closestOut[2] = pz;
					return Math.asin(Math.min(1.0, Math.abs(dn)));
				}
			}
		}
		// Otherwise the closest point is the nearer end.
		double toA = angleBetween(d, ax, ay, az);
		double toB = angleBetween(d, bx, by, bz);
		if (toA <= toB) {
			closestOut[0] = ax;
			closestOut[1] = ay;
			closestOut[2] = az;
			return toA;
		}
		closestOut[0] = bx;
		closestOut[1] = by;
		closestOut[2] = bz;
		return toB;
	}

	/** (u × v) · n */
	private static double tripleProduct(double ux, double uy, double uz, double vx, double vy, double vz, double nx, double ny, double nz) {
		return (uy * vz - uz * vy) * nx + (uz * vx - ux * vz) * ny + (ux * vy - uy * vx) * nz;
	}

	private static double angleBetween(double[] d, double x, double y, double z) {
		double cos = (d[0] * x + d[1] * y + d[2] * z) / Math.sqrt(x * x + y * y + z * z);
		return Math.acos(Math.max(-1.0, Math.min(1.0, cos)));
	}

	private static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}
}
