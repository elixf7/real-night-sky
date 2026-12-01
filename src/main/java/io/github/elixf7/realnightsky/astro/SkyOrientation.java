package io.github.elixf7.realnightsky.astro;

/**
 * Where every star is in your sky: one rotation from catalog coordinates to Minecraft's world axes.
 *
 * Plain idea: the stars are fixed on a giant sphere. Three things decide how that sphere sits over you:
 * the date (precession, and where the sun is among the stars), the time of night (how far the sphere has turned),
 * and your latitude (how far the sphere's axis, near Polaris, is tilted up from the north horizon).
 *
 * Frames:
 * <ul>
 *   <li>Equatorial J2000 (the catalog): +X toward RA 0h, +Y toward RA 6h, +Z toward the north celestial pole.</li>
 *   <li>Minecraft world: +X east, +Y up, +Z south (north is −Z).</li>
 * </ul>
 * Game-time mode locks the sky to Minecraft's sun (Phase 4 research §1, §6): Minecraft's sun angle is the sun's
 * hour angle, so local sidereal time = the sun's right ascension for the date + the sun angle.
 */
public final class SkyOrientation {
	private SkyOrientation() {}

	/** Local sidereal time (radians, 0..2π) when the sun, at the date's position, has hour angle {@code sunHourAngle}. */
	public static double localSiderealTime(double jd, double sunHourAngle) {
		return AstroTime.wrap(Sun.rightAscension(jd) + sunHourAngle);
	}

	/**
	 * Game-time mode: the sky for a virtual date, locked to Minecraft's sun.
	 *
	 * @param sunAngle Minecraft's sun angle (radians; 0 = noon overhead, increasing westward)
	 * @param latitude observer latitude (radians, north positive)
	 */
	public static Mat3 forMinecraftSun(double jd, double sunAngle, double latitude) {
		return equatorialToWorld(jd, localSiderealTime(jd, sunAngle), latitude);
	}

	/** Equatorial J2000 → Minecraft world, for a date (precession), local sidereal time and latitude (radians). */
	public static Mat3 equatorialToWorld(double jd, double localSiderealTime, double latitude) {
		return horizonToWorld(latitude).times(Mat3.rotZ(-localSiderealTime)).times(Precession.fromJ2000(jd));
	}

	/**
	 * From the hour-angle frame (+X toward the meridian on the celestial equator, +Y toward hour angle −6h = east,
	 * +Z toward the north celestial pole) to Minecraft world axes, for latitude φ:
	 * east = y, up = cosφ·x + sinφ·z, north = −sinφ·x + cosφ·z (so the pole sits φ above the north horizon).
	 */
	static Mat3 horizonToWorld(double latitude) {
		double s = Math.sin(latitude), c = Math.cos(latitude);
		return Mat3.of(
			0, 1, 0,     // +X world = east
			c, 0, s,     // +Y world = up
			s, 0, -c);   // +Z world = south = −north
	}

	/** Altitude (radians) of the world-space direction ({@code m} applied to an equatorial unit vector). */
	public static double altitude(Mat3 m, double x, double y, double z) {
		return Math.asin(Math.max(-1, Math.min(1, m.apply(1, x, y, z))));
	}

	/** Azimuth (radians, 0..2π, from north through east) of the world-space direction. */
	public static double azimuth(Mat3 m, double x, double y, double z) {
		double east = m.apply(0, x, y, z);
		double north = -m.apply(2, x, y, z);
		return AstroTime.wrap(Math.atan2(east, north));
	}

	/**
	 * A real UTC moment matching the game sky, for checking against Stellarium (latitude as configured, longitude 0°):
	 * the moment nearest {@code jd} at which the real sun's hour angle equals {@code sunAngle}.
	 */
	public static double matchingUtcJulianDay(double jd, double sunAngle) {
		double t = jd;
		for (int i = 0; i < 4; i++) {
			double realHourAngle = AstroTime.greenwichMeanSiderealTime(t) - Sun.rightAscension(t);
			t += AstroTime.wrapSigned(sunAngle - realHourAngle) / (2 * Math.PI);
		}
		return t;
	}
}
