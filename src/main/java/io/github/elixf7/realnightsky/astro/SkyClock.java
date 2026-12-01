package io.github.elixf7.realnightsky.astro;

import java.time.LocalDate;

/**
 * The virtual calendar: which real-world date the sky shows on a given Minecraft day.
 *
 * Plain idea: each Minecraft day moves the calendar forward by (365.24 / daysPerYear) days, so a full year of
 * seasons takes {@code daysPerYear} Minecraft days. Within one Minecraft day the date runs at normal speed
 * (noon to noon = one day), and the extra days are added in one step at noon, when no stars are visible.
 * Day 0's noon is the configured start date at 12:00 UTC.
 */
public final class SkyClock {
	public static final double TROPICAL_YEAR_DAYS = 365.2422;
	public static final long TICKS_PER_DAY = 24000;
	/** Tick (within a day) at which Minecraft's sun is highest: sunAngle = 0. */
	public static final long NOON_TICK = 6000;

	private SkyClock() {}

	/** Calendar days the sky advances per Minecraft day. */
	public static double daysPerMinecraftDay(double daysPerYear) {
		return TROPICAL_YEAR_DAYS / daysPerYear;
	}

	/** Index of the noon-to-noon Minecraft day containing {@code clockTicks} (day 0 runs from tick 6000 to 30000). */
	public static long dayIndex(long clockTicks) {
		return Math.floorDiv(clockTicks - NOON_TICK, TICKS_PER_DAY);
	}

	/**
	 * Virtual Julian day for a world clock reading.
	 *
	 * @param clockTicks  total ticks of the world clock (cumulative, not wrapped to 24000)
	 * @param startDate   the date shown at noon of day 0
	 * @param offsetDays  extra calendar days (from {@code /nightsky date})
	 * @param daysPerYear Minecraft days per year of seasons
	 */
	public static double virtualJulianDay(long clockTicks, LocalDate startDate, double offsetDays, double daysPerYear) {
		long relative = clockTicks - NOON_TICK;
		long day = Math.floorDiv(relative, TICKS_PER_DAY);
		double fraction = Math.floorMod(relative, TICKS_PER_DAY) / (double) TICKS_PER_DAY;
		return AstroTime.julianDay(startDate, 12.0) + offsetDays + day * daysPerMinecraftDay(daysPerYear) + fraction;
	}
}
