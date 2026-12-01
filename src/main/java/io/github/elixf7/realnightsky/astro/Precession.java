package io.github.elixf7.realnightsky.astro;

/**
 * Precession: Earth's axis slowly wobbles (one turn per ~26,000 years), so star coordinates drift
 * ~0.014° per year. The catalog is for the year 2000; this matrix moves the whole sky to the given date
 * (about 0.36° by 2026, several pixels). IAU 1976 angles (Lieske 1977).
 */
public final class Precession {
	private static final double ARCSEC = Math.PI / (180.0 * 3600.0);

	private Precession() {}

	/** Rotation from equatorial J2000 to mean equatorial of date {@code jd}. */
	public static Mat3 fromJ2000(double jd) {
		double t = AstroTime.centuries(jd);
		double zeta = (2306.2181 * t + 0.30188 * t * t + 0.017998 * t * t * t) * ARCSEC;
		double z = (2306.2181 * t + 1.09468 * t * t + 0.018203 * t * t * t) * ARCSEC;
		double theta = (2004.3109 * t - 0.42665 * t * t - 0.041833 * t * t * t) * ARCSEC;
		// P = R3(-z) R2(theta) R3(-zeta) in frame-rotation convention = rotZ(z) · rotY(-theta) · rotZ(zeta) as active rotations.
		return Mat3.rotZ(z).times(Mat3.rotY(-theta)).times(Mat3.rotZ(zeta));
	}
}
