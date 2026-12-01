package io.github.elixf7.realnightsky.astro;

import java.util.Locale;

/** Formats sky quantities the way star charts and Stellarium write them. No Minecraft imports. */
public final class SkyText {
	private SkyText() {}

	/** Latitude as "40.0° N" / "33.9° S". */
	public static String latitude(double degrees) {
		return String.format(Locale.ROOT, "%.1f° %s", Math.abs(degrees), degrees >= 0 ? "N" : "S");
	}

	/** An angle measured in time (right ascension, sidereal time) as "04h 12m". */
	public static String hoursMinutes(double radians) {
		long minutes = Math.round(AstroTime.wrap(radians) / (2 * Math.PI) * 24 * 60) % (24 * 60);
		return String.format(Locale.ROOT, "%02dh %02dm", minutes / 60, minutes % 60);
	}

	/** Declination as "+89° 15′". */
	public static String declination(double radians) {
		long arcminutes = Math.round(Math.abs(Math.toDegrees(radians)) * 60);
		return String.format(Locale.ROOT, "%s%02d° %02d′", radians < 0 ? "−" : "+", arcminutes / 60, arcminutes % 60);
	}

	/** Altitude as "+41.2°". */
	public static String altitude(double radians) {
		return String.format(Locale.ROOT, "%+.1f°", Math.toDegrees(radians));
	}

	/** Azimuth (0 = north, 90 = east) as "182.4°". */
	public static String azimuth(double radians) {
		return String.format(Locale.ROOT, "%.1f°", Math.toDegrees(AstroTime.wrap(radians)));
	}

	/** Right ascension (radians, 0..2π) and declination of a world direction, in the catalog's J2000 frame. */
	public static double[] raDecOf(Mat3 equatorialToWorld, double east, double up, double south) {
		double[] eq = equatorialToWorld.transpose().apply(east, up, south);
		double ra = AstroTime.wrap(Math.atan2(eq[1], eq[0]));
		double dec = Math.asin(Math.max(-1, Math.min(1, eq[2])));
		return new double[] {ra, dec};
	}
}
