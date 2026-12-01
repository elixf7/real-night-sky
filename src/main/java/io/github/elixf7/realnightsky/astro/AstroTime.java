package io.github.elixf7.realnightsky.astro;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Dates as Julian days (JD): a continuous day count astronomers use, so "3.5 days later" is just {@code jd + 3.5}.
 * JD 2451545.0 = 2000-01-01 12:00 UTC (the J2000 epoch). We treat UT and TT as the same (they differ by ~69 s,
 * far below what's visible).
 */
public final class AstroTime {
	public static final double J2000 = 2451545.0;
	/** JD of 1970-01-01 00:00 UTC (Java's epoch day 0). */
	private static final double UNIX_EPOCH_JD = 2440587.5;

	private AstroTime() {}

	/** JD of {@code date} at {@code hoursUtc} (0 = midnight, 12 = noon). */
	public static double julianDay(LocalDate date, double hoursUtc) {
		return date.toEpochDay() + UNIX_EPOCH_JD + hoursUtc / 24.0;
	}

	/** UTC date and time of a JD, rounded to the second. */
	public static LocalDateTime dateTime(double jd) {
		long seconds = Math.round((jd - UNIX_EPOCH_JD) * 86400.0);
		return LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC);
	}

	/** Julian centuries since J2000. */
	public static double centuries(double jd) {
		return (jd - J2000) / 36525.0;
	}

	/** Greenwich mean sidereal time (radians, 0..2π), IAU 1982 formula. Used only to translate to real clock times. */
	public static double greenwichMeanSiderealTime(double jd) {
		double t = centuries(jd);
		double degrees = 280.46061837 + 360.98564736629 * (jd - J2000) + 0.000387933 * t * t - t * t * t / 38710000.0;
		return wrap(Math.toRadians(degrees));
	}

	/** Wraps an angle to 0..2π. */
	public static double wrap(double radians) {
		double r = radians % (2 * Math.PI);
		return r < 0 ? r + 2 * Math.PI : r;
	}

	/** Wraps an angle to −π..π. */
	public static double wrapSigned(double radians) {
		double r = wrap(radians);
		return r > Math.PI ? r - 2 * Math.PI : r;
	}
}
