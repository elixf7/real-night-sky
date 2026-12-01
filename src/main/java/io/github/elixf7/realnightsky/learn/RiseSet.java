package io.github.elixf7.realnightsky.learn;

/**
 * "Where is it, and when is it worth looking?" for the journal and Find in sky (Phase 10). No Minecraft imports.
 *
 * Plain idea: the sky turns once per Minecraft day, so an object's hour angle grows by 15° per in-game hour. We step
 * through the next 24 in-game hours and look for the first moment it's at least {@link #GOOD_ALTITUDE_DEGREES} up
 * while Minecraft's sun is well below the horizon. Minecraft's sun sits on the celestial equator at the real Sun's
 * right ascension (SkyOrientation), so its hour angle is the sky's hour angle minus the Sun's right ascension.
 * Times are "about": vanilla's sun moves with a slight ease, which this ignores.
 */
public final class RiseSet {
	/** High enough to see well (clear of hills and haze). */
	public static final double GOOD_ALTITUDE_DEGREES = 10.0;
	/** Minecraft's sun at least this far down counts as dark (the bright stars are all out; StarVisibility). */
	public static final double DARK_SUN_DEGREES = -6.0;
	private static final double STEP_HOURS = 0.1;

	/**
	 * @param altitudeDegrees  now
	 * @param azimuthDegrees   now, from north through east
	 * @param hoursUntilGood   in-game hours until it's up and the sky is dark (0 if that's now), or -1 if not within a day
	 * @param azimuthWhenGood  where to look then
	 * @param neverRises       always below the horizon from this latitude
	 */
	public record View(double altitudeDegrees, double azimuthDegrees, double hoursUntilGood, double azimuthWhenGood, boolean neverRises) {}

	private RiseSet() {}

	/**
	 * @param ra       right ascension (radians)
	 * @param dec      declination (radians)
	 * @param latitude observer latitude (radians)
	 * @param lst      local sidereal time now (radians)
	 * @param sunRa    the real Sun's right ascension (radians)
	 */
	public static View view(double ra, double dec, double latitude, double lst, double sunRa) {
		double altNow = altitude(dec, latitude, lst - ra);
		double azNow = azimuth(dec, latitude, lst - ra);
		boolean never = dec < -(Math.PI / 2 - latitude) - 1e-9 || dec > Math.PI / 2 + latitude + 1e-9;
		if (never) {
			return new View(Math.toDegrees(altNow), Math.toDegrees(azNow), -1, 0, true);
		}
		double good = Math.toRadians(GOOD_ALTITUDE_DEGREES);
		double dark = Math.sin(Math.toRadians(DARK_SUN_DEGREES));
		for (double t = 0; t <= 24.0; t += STEP_HOURS) {
			double h = lst + Math.toRadians(15.0 * t);
			double sunHourAngle = h - sunRa;
			if (Math.cos(sunHourAngle) > dark) {
				continue; // Minecraft's sun is up or just set
			}
			if (altitude(dec, latitude, h - ra) >= good) {
				return new View(Math.toDegrees(altNow), Math.toDegrees(azNow), t, Math.toDegrees(azimuth(dec, latitude, h - ra)), false);
			}
		}
		return new View(Math.toDegrees(altNow), Math.toDegrees(azNow), -1, 0, false);
	}

	/** The highest it gets while it's dark during the next 24 in-game hours (degrees). */
	public static double bestDarkAltitude(double ra, double dec, double latitude, double lst, double sunRa) {
		double dark = Math.sin(Math.toRadians(DARK_SUN_DEGREES));
		double best = -90.0;
		for (double t = 0; t <= 24.0; t += STEP_HOURS) {
			double h = lst + Math.toRadians(15.0 * t);
			if (Math.cos(h - sunRa) > dark) {
				continue;
			}
			best = Math.max(best, Math.toDegrees(altitude(dec, latitude, h - ra)));
		}
		return best;
	}

	// ---------------------------------------------------------------- the night bar (Phase 10 device)

	private static boolean dark(double lst, double sunRa, double hoursFromNow) {
		return Math.cos(lst + Math.toRadians(15.0 * hoursFromNow) - sunRa) <= Math.sin(Math.toRadians(DARK_SUN_DEGREES));
	}

	/**
	 * Tonight's dark window, in in-game hours from now: {start, end}. If it's dark now, start ≤ 0 (dusk was that long
	 * ago); otherwise it's the next night. Minecraft's sun is on the equator, so every night is equally long.
	 */
	public static double[] darkWindow(double lst, double sunRa) {
		double t = 0.0;
		if (dark(lst, sunRa, 0.0)) {
			while (t > -24.0 && dark(lst, sunRa, t - STEP_HOURS)) {
				t -= STEP_HOURS;
			}
		} else {
			while (t < 24.0 && !dark(lst, sunRa, t)) {
				t += STEP_HOURS;
			}
		}
		double end = Math.max(t, 0.0);
		while (end < t + 24.0 && dark(lst, sunRa, end + STEP_HOURS)) {
			end += STEP_HOURS;
		}
		return new double[] {t, end + STEP_HOURS};
	}

	/**
	 * The parts of a dark window when the object is well up ({@link #GOOD_ALTITUDE_DEGREES}+), as fractions of the
	 * window: a list of {from, to} in 0..1, for the dusk-to-dawn bar.
	 */
	public static java.util.List<double[]> upSegments(double ra, double dec, double latitude, double lst, double[] window) {
		java.util.List<double[]> out = new java.util.ArrayList<>();
		double good = Math.toRadians(GOOD_ALTITUDE_DEGREES);
		int steps = 96;
		double length = window[1] - window[0];
		double from = -1;
		for (int i = 0; i <= steps; i++) {
			double t = window[0] + length * i / steps;
			boolean up = altitude(dec, latitude, lst + Math.toRadians(15.0 * t) - ra) >= good;
			if (up && from < 0) {
				from = (double) i / steps;
			} else if (!up && from >= 0) {
				out.add(new double[] {from, (double) i / steps});
				from = -1;
			}
		}
		if (from >= 0) {
			out.add(new double[] {from, 1.0});
		}
		return out;
	}

	/**
	 * Minecraft days until the object is well placed after dark again (out of season now), or -1 if not within
	 * {@code maxDays}. {@code sunRaAfterDays} gives the real Sun's right ascension that many Minecraft days from now
	 * (the virtual calendar's speed); at the same clock time the sidereal time moves with it.
	 */
	public static int daysUntilVisible(double ra, double dec, double latitude, double lst, double sunRa,
			java.util.function.IntToDoubleFunction sunRaAfterDays, int maxDays) {
		for (int d = 1; d <= maxDays; d++) {
			double sr = sunRaAfterDays.applyAsDouble(d);
			if (bestDarkAltitude(ra, dec, latitude, lst + (sr - sunRa), sr) >= GOOD_ALTITUDE_DEGREES + 10.0) {
				return d;
			}
		}
		return -1;
	}

	static double altitude(double dec, double latitude, double hourAngle) {
		double s = Math.sin(latitude) * Math.sin(dec) + Math.cos(latitude) * Math.cos(dec) * Math.cos(hourAngle);
		return Math.asin(Math.max(-1.0, Math.min(1.0, s)));
	}

	static double azimuth(double dec, double latitude, double hourAngle) {
		double y = -Math.cos(dec) * Math.sin(hourAngle);
		double x = Math.sin(dec) * Math.cos(latitude) - Math.cos(dec) * Math.cos(hourAngle) * Math.sin(latitude);
		double az = Math.atan2(y, x);
		return az < 0 ? az + 2 * Math.PI : az;
	}

	/** Right ascension of a unit vector (equatorial axes). */
	public static double ra(double x, double y) {
		double ra = Math.atan2(y, x);
		return ra < 0 ? ra + 2 * Math.PI : ra;
	}

	/** Declination of a unit vector (equatorial axes). */
	public static double dec(double z) {
		return Math.asin(Math.max(-1.0, Math.min(1.0, z)));
	}

	/** The 16-point compass name key suffix for an azimuth ("north", "east-northeast", …). */
	public static String compass(double azimuthDegrees) {
		String[] points = {"north", "north-northeast", "northeast", "east-northeast", "east", "east-southeast", "southeast",
			"south-southeast", "south", "south-southwest", "southwest", "west-southwest", "west", "west-northwest", "northwest",
			"north-northwest"};
		return points[(int) Math.round(((azimuthDegrees % 360) + 360) % 360 / 22.5) % 16];
	}
}
