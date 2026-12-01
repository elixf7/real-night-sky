package io.github.elixf7.realnightsky.astro;

/**
 * Where the real sun is among the stars on a given date.
 * Plain idea: over a year the sun drifts once around the sky along the ecliptic; this tells us which
 * constellation it's "in" today, so the stars opposite it can be up at midnight.
 *
 * Low-precision formula from the Astronomical Almanac (good to ~0.01° for 1950–2050). Coordinates are of date
 * (precessed), matching {@link Precession}.
 */
public final class Sun {
	private Sun() {}

	/** Apparent right ascension (radians, 0..2π) and declination (radians) of the sun at {@code jd}. */
	public static double[] raDec(double jd) {
		double n = jd - AstroTime.J2000;
		double meanLongitude = Math.toRadians(280.460 + 0.9856474 * n);
		double meanAnomaly = Math.toRadians(357.528 + 0.9856003 * n);
		double eclipticLongitude = meanLongitude
			+ Math.toRadians(1.915) * Math.sin(meanAnomaly)
			+ Math.toRadians(0.020) * Math.sin(2 * meanAnomaly);
		double obliquity = Math.toRadians(23.439 - 0.0000004 * n);
		double ra = Math.atan2(Math.cos(obliquity) * Math.sin(eclipticLongitude), Math.cos(eclipticLongitude));
		double dec = Math.asin(Math.sin(obliquity) * Math.sin(eclipticLongitude));
		return new double[] {AstroTime.wrap(ra), dec};
	}

	/** Apparent right ascension only (radians, 0..2π). */
	public static double rightAscension(double jd) {
		return raDec(jd)[0];
	}
}
