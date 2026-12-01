package io.github.elixf7.realnightsky.astro;

/**
 * Places a flat picture on the sky from three anchor points (Phase 6 constellation art). No Minecraft imports.
 *
 * Plain idea: lay a flat sheet against the sky sphere, touching it at the middle of the three anchor stars (a
 * "tangent plane"). Each anchor says "this point of the picture sits on that star". Three point pairs fix exactly
 * one stretch-rotate-shift (affine) map from the picture onto the sheet; from the sheet, a point goes back onto
 * the sphere by pointing at it from the center. Stellarium places its constellation art the same way.
 */
public final class ImageProjection {
	private final double[] center;
	private final double[] east;
	private final double[] north;
	/** Sheet coordinates: x = mx[0]·u + mx[1]·v + mx[2], y likewise. */
	private final double[] mx = new double[3];
	private final double[] my = new double[3];

	/**
	 * @param u, v  anchor points in the picture (0..1, v down), three each
	 * @param stars anchor stars, three unit vectors {x, y, z}
	 */
	public ImageProjection(double[] u, double[] v, double[][] stars) {
		double[] c = new double[3];
		for (double[] star : stars) {
			for (int i = 0; i < 3; i++) {
				c[i] += star[i];
			}
		}
		center = normalize(c);
		double[] helper = Math.abs(center[2]) > 0.9 ? new double[] {1, 0, 0} : new double[] {0, 0, 1};
		east = normalize(cross(helper, center));
		north = cross(center, east);

		double[][] rows = new double[3][];
		double[] px = new double[3];
		double[] py = new double[3];
		for (int i = 0; i < 3; i++) {
			rows[i] = new double[] {u[i], v[i], 1.0};
			double k = dot(stars[i], center);
			px[i] = dot(stars[i], east) / k;
			py[i] = dot(stars[i], north) / k;
		}
		double d = det(rows);
		if (Math.abs(d) < 1e-12) {
			throw new IllegalArgumentException("anchor points are in a line");
		}
		for (int col = 0; col < 3; col++) {
			mx[col] = det(replaceColumn(rows, col, px)) / d;
			my[col] = det(replaceColumn(rows, col, py)) / d;
		}
	}

	/** The sky direction (unit vector, written to {@code out}) of picture point (u, v). */
	public void toSky(double u, double v, double[] out) {
		double x = mx[0] * u + mx[1] * v + mx[2];
		double y = my[0] * u + my[1] * v + my[2];
		double[] p = {center[0] + x * east[0] + y * north[0], center[1] + x * east[1] + y * north[1], center[2] + x * east[2] + y * north[2]};
		double[] n = normalize(p);
		out[0] = n[0];
		out[1] = n[1];
		out[2] = n[2];
	}

	private static double[][] replaceColumn(double[][] rows, int col, double[] values) {
		double[][] m = new double[3][];
		for (int i = 0; i < 3; i++) {
			m[i] = rows[i].clone();
			m[i][col] = values[i];
		}
		return m;
	}

	private static double det(double[][] m) {
		return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
			- m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
			+ m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
	}

	private static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	private static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	private static double[] normalize(double[] a) {
		double length = Math.sqrt(dot(a, a));
		return new double[] {a[0] / length, a[1] / length, a[2] / length};
	}
}
