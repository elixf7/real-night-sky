package io.github.elixf7.realnightsky.astro;

/**
 * A 3×3 rotation matrix in double precision, row-major: {@code m[3 * row + column]}.
 * Plain idea: a recipe for turning a direction in one coordinate system into the same direction in another.
 * Kept tiny and free of Minecraft/JOML types so the astronomy code can be unit-tested on its own.
 */
public final class Mat3 {
	final double[] m;

	private Mat3(double[] m) {
		this.m = m;
	}

	public static Mat3 of(double m00, double m01, double m02, double m10, double m11, double m12, double m20, double m21, double m22) {
		return new Mat3(new double[] {m00, m01, m02, m10, m11, m12, m20, m21, m22});
	}

	public static Mat3 identity() {
		return of(1, 0, 0, 0, 1, 0, 0, 0, 1);
	}

	/** Active rotation by {@code a} radians about +X (right-hand rule). */
	public static Mat3 rotX(double a) {
		double c = Math.cos(a), s = Math.sin(a);
		return of(1, 0, 0, 0, c, -s, 0, s, c);
	}

	/** Active rotation by {@code a} radians about +Y (right-hand rule). */
	public static Mat3 rotY(double a) {
		double c = Math.cos(a), s = Math.sin(a);
		return of(c, 0, s, 0, 1, 0, -s, 0, c);
	}

	/** Active rotation by {@code a} radians about +Z (right-hand rule). */
	public static Mat3 rotZ(double a) {
		double c = Math.cos(a), s = Math.sin(a);
		return of(c, -s, 0, s, c, 0, 0, 0, 1);
	}

	public double get(int row, int column) {
		return m[3 * row + column];
	}

	/** {@code this · other}: apply {@code other} first, then this. */
	public Mat3 times(Mat3 other) {
		double[] r = new double[9];
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				r[3 * i + j] = m[3 * i] * other.m[j] + m[3 * i + 1] * other.m[3 + j] + m[3 * i + 2] * other.m[6 + j];
			}
		}
		return new Mat3(r);
	}

	/** The transpose, which for a rotation is its inverse (turns world directions back into catalog directions). */
	public Mat3 transpose() {
		return of(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]);
	}

	/** Row {@code row} of {@code this · (x, y, z)}. */
	public double apply(int row, double x, double y, double z) {
		return m[3 * row] * x + m[3 * row + 1] * y + m[3 * row + 2] * z;
	}

	public double[] apply(double x, double y, double z) {
		return new double[] {apply(0, x, y, z), apply(1, x, y, z), apply(2, x, y, z)};
	}

	public double determinant() {
		return m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6]);
	}
}
