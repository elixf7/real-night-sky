package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.SolarSystem.Moon;
import io.github.elixf7.realnightsky.astro.SolarSystem.MoonView;
import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import io.github.elixf7.realnightsky.astro.SolarSystem.PlanetView;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SolarSystemTest {
	private static Planets planets;
	/** 2026-12-21 00:00 UT, the default start of the virtual calendar. */
	private static final double START = Planets.ttDays(2461395.5);

	@BeforeAll
	static void load() throws IOException {
		planets = Planets.loadBundled();
	}

	@Test
	void defaultDateMatchesTheResearchTable() {
		SolarSystem.Snapshot s = SolarSystem.compute(planets, START);
		PlanetView jupiter = s.planet(Planet.JUPITER);
		assertEquals(41.6, jupiter.diameterArcsec(), 0.5);
		assertEquals(-2.34, jupiter.magnitude(), 0.05);
		PlanetView venus = s.planet(Planet.VENUS);
		assertEquals(0.42, venus.phaseFraction(), 0.01);
		assertEquals(6.2, Math.abs(s.planet(Planet.SATURN).ringTilt()), 0.1);
	}

	@Test
	void marsLoopsBackwardAroundOpposition() {
		// Mars was at opposition on 2025-01-16 (JD 2460691.5) and retrograde from early December 2024 to late February 2025.
		double opposition = Planets.ttDays(2460691.5);
		assertTrue(SolarSystem.compute(planets, opposition).planet(Planet.MARS).retrograde(), "retrograde at opposition");
		assertFalse(SolarSystem.compute(planets, opposition + 120).planet(Planet.MARS).retrograde(), "direct again by mid-May");
		double[][] path = SolarSystem.path(planets, Planet.MARS, opposition, -90, 90);
		assertEquals(181, path.length);
	}

	@Test
	void moonsSometimesHideAndCastShadows() {
		int hidden = 0;
		int shadows = 0;
		int samples = 2000;
		for (int k = 0; k < samples; k++) {
			SolarSystem.Snapshot s = SolarSystem.compute(planets, START + k * 0.37);
			for (MoonView moon : s.moons()) {
				if (moon.moon() == Moon.IO) {
					hidden += moon.hidden() ? 1 : 0;
					shadows += moon.shadowDirection() != null ? 1 : 0;
				}
			}
		}
		// Io (5.9 Jupiter radii out) spends ~5% of each orbit behind Jupiter and ~5% in its shadow; near opposition the
		// two overlap, so 5-11% hidden in all. Its shadow crosses Jupiter's face ~5% of the time.
		double hiddenShare = hidden / (double) samples;
		double shadowShare = shadows / (double) samples;
		assertTrue(hiddenShare > 0.04 && hiddenShare < 0.13, "Io hidden " + hiddenShare);
		assertTrue(shadowShare > 0.02 && shadowShare < 0.09, "Io shadow on Jupiter " + shadowShare);
	}

	@Test
	void moonsStayCloseToTheirPlanets() {
		for (int k = 0; k < 40; k++) {
			SolarSystem.Snapshot s = SolarSystem.compute(planets, START + k * 1.3);
			for (MoonView moon : s.moons()) {
				double[] host = s.planet(moon.moon().planet).direction();
				double[] d = moon.direction();
				double arcmin = Math.toDegrees(Math.acos(Math.min(1.0, d[0] * host[0] + d[1] * host[1] + d[2] * host[2]))) * 60.0;
				// Callisto and Iapetus, the farthest out, reach about 10'; Uranus's and Neptune's moons stay under 1'.
				double limit = moon.moon().planet == Planet.URANUS || moon.moon().planet == Planet.NEPTUNE ? 1.0 : 11.0;
				assertTrue(arcmin < limit, moon.moon() + " " + arcmin + "' from " + moon.moon().planet);
			}
		}
	}
}
