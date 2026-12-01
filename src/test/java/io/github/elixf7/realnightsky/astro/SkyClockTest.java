package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SkyClockTest {
	private static final LocalDate START = LocalDate.of(2026, 12, 21);
	private static final double START_NOON = AstroTime.julianDay(START, 12);

	@Test
	void dayZeroNoonIsTheStartDate() {
		assertEquals(START_NOON, SkyClock.virtualJulianDay(6000, START, 0, 96), 1e-9);
		assertEquals("2026-12-21T12:00", AstroTime.dateTime(START_NOON).toString());
	}

	@Test
	void nightRunsAtNormalSpeed() {
		// Midnight of day 0 is half a day after its noon.
		assertEquals(START_NOON + 0.5, SkyClock.virtualJulianDay(18000, START, 0, 96), 1e-9);
	}

	@Test
	void eachDayAdvancesTheCalendarByAYearOverDaysPerYear() {
		double step = 365.2422 / 96;
		assertEquals(START_NOON + step, SkyClock.virtualJulianDay(30000, START, 0, 96), 1e-9);
		assertEquals(START_NOON + 10 * step + 0.5, SkyClock.virtualJulianDay(6000 + 10 * 24000 + 12000, START, 0, 96), 1e-9);
		// A full year of Minecraft days brings the same date back.
		assertEquals(START_NOON + 365.2422, SkyClock.virtualJulianDay(6000 + 96 * 24000L, START, 0, 96), 1e-6);
	}

	@Test
	void morningOfDayZeroBelongsToTheDayBefore() {
		// Tick 0 (6 a.m.) is before day 0's noon.
		assertEquals(-1, SkyClock.dayIndex(0));
		assertEquals(START_NOON - 0.25, SkyClock.virtualJulianDay(0, START, 0, 365.2422), 1e-9);
	}

	@Test
	void offsetShiftsTheDate() {
		assertEquals(START_NOON + 30, SkyClock.virtualJulianDay(6000, START, 30, 96), 1e-9);
	}
}
