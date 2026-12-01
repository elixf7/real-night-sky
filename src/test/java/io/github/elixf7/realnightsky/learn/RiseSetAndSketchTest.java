package io.github.elixf7.realnightsky.learn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class RiseSetAndSketchTest {
	private static final double LAT40 = Math.toRadians(40.0);

	@Test
	void altitudeAndAzimuth() {
		// On the meridian: altitude 90 − |lat − dec|, due south for dec < lat.
		assertEquals(50.0, Math.toDegrees(RiseSet.altitude(0.0, LAT40, 0.0)), 1e-9);
		assertEquals(180.0, Math.toDegrees(RiseSet.azimuth(0.0, LAT40, 0.0)), 1e-9);
		// The celestial equator rises due east (hour angle −90°).
		assertEquals(0.0, Math.toDegrees(RiseSet.altitude(0.0, LAT40, -Math.PI / 2)), 1e-9);
		assertEquals(90.0, Math.toDegrees(RiseSet.azimuth(0.0, LAT40, -Math.PI / 2)), 1e-9);
		// Polaris-ish: about the latitude up, due north.
		assertEquals(40.0, Math.toDegrees(RiseSet.altitude(Math.toRadians(89.99), LAT40, 1.0)), 0.05);
	}

	@Test
	void whenToLook() {
		double sunRa = 0.0;
		// Midnight: Minecraft's sun is at hour angle 180°, so lst = sunRa + π.
		double lst = Math.PI;
		RiseSet.View overhead = RiseSet.view(lst, Math.toRadians(40), LAT40, lst, sunRa);
		assertEquals(90.0, overhead.altitudeDegrees(), 1e-6);
		assertEquals(0.0, overhead.hoursUntilGood(), 1e-9, "up and dark now");
		// An object almost 6 h east of the meridian (just risen, 4° up) at midnight: good within a few hours.
		RiseSet.View rising = RiseSet.view(lst + Math.toRadians(85), 0.0, LAT40, lst, sunRa);
		assertTrue(rising.hoursUntilGood() > 0 && rising.hoursUntilGood() < 5, "hours " + rising.hoursUntilGood());
		assertTrue(rising.azimuthWhenGood() > 60 && rising.azimuthWhenGood() < 130, "in the east");
		// Something next to the Sun is never up in the dark.
		assertEquals(-1.0, RiseSet.view(sunRa, 0.0, LAT40, lst, sunRa).hoursUntilGood(), 1e-9);
		// The far south never rises from 40°N.
		assertTrue(RiseSet.view(0, Math.toRadians(-70), LAT40, lst, sunRa).neverRises());
		assertFalse(RiseSet.view(0, Math.toRadians(-40), LAT40, lst, sunRa).neverRises());
		assertTrue(RiseSet.view(0, Math.toRadians(70), Math.toRadians(-40), lst, sunRa).neverRises(), "and the far north from 40°S");
	}

	@Test
	void nightBar() {
		double sunRa = 0.0;
		// Midnight: dark now, dusk ~6 h ago, dawn ~6 h ahead (Minecraft's sun is on the equator).
		double[] w = RiseSet.darkWindow(Math.PI, sunRa);
		assertTrue(w[0] < -5 && w[0] > -7, "dusk " + w[0]);
		assertTrue(w[1] > 5 && w[1] < 7, "dawn " + w[1]);
		// Noon: the next night starts in ~6 h.
		double[] noon = RiseSet.darkWindow(0.0, sunRa);
		assertTrue(noon[0] > 5 && noon[0] < 7, "next dusk " + noon[0]);
		// Something on the meridian at midnight is up for the middle of the night.
		java.util.List<double[]> up = RiseSet.upSegments(Math.PI, Math.toRadians(20), LAT40, Math.PI, w);
		assertEquals(1, up.size());
		assertTrue(up.get(0)[0] < 0.2 && up.get(0)[1] > 0.8, "up most of the night");
		// Something next to the Sun: not up after dark at all.
		assertTrue(RiseSet.upSegments(0.0, 0.0, LAT40, Math.PI, w).isEmpty());
	}

	@Test
	void daysUntilBackInSeason() {
		// The Sun's RA advances 2π per 96-day year; an object at the Sun's RA comes back into the night sky later.
		double perDay = 2 * Math.PI / 96;
		int days = RiseSet.daysUntilVisible(0.0, 0.0, LAT40, Math.PI, 0.0, d -> d * perDay, 96);
		assertTrue(days > 4 && days < 48, "days " + days); // ~9: 34° from the Sun is already 21° up at dusk
		assertEquals(-1, RiseSet.daysUntilVisible(0.0, Math.toRadians(-80), LAT40, Math.PI, 0.0, d -> d * perDay, 96), "never from 40°N");
	}

	@Test
	void compass() {
		assertEquals("north", RiseSet.compass(359));
		assertEquals("east-northeast", RiseSet.compass(67.5));
		assertEquals("south", RiseSet.compass(-180));
	}

	private static Sketch.FigureStar star(int hip, double raDeg, double decDeg, double mag) {
		double ra = Math.toRadians(raDeg), dec = Math.toRadians(decDeg);
		return new Sketch.FigureStar(hip, Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec), mag);
	}

	@Test
	void constellationSketchFitsAndIsOrientedLikeTheSky() {
		// A made-up figure: a northern star, an eastern (higher RA) star, and one in the middle.
		List<Sketch.FigureStar> stars = List.of(star(1, 100, 30, 0.0), star(2, 104, 25, 3.0), star(3, 100, 20, 4.5));
		List<int[]> segments = List.of(new int[] {0, 2}, new int[] {1, 2});
		Sketch s = Sketch.constellation(114, 60, stars, segments, Set.of(1, 3), Map.of(1, "Northstar", 2, "Eastling"), 3);
		double[][] p = Sketch.project(stars, 114, 60, 5);
		for (double[] xy : p) {
			assertTrue(xy[0] >= 5 - 1e-6 && xy[0] <= 109 + 1e-6 && xy[1] >= 5 - 1e-6 && xy[1] <= 55 + 1e-6, "inside the margins");
		}
		assertTrue(p[0][1] < p[2][1], "north is up");
		assertTrue(p[1][0] < p[2][0], "east is left");
		assertFalse(s.empty());
		assertEquals(1, s.labels.size(), "only the found, named star gets a label");
		assertEquals("Northstar", s.labels.get(0).text());
		// Unfound star 2: a pencil ring, not ink.
		int x = (int) Math.round(p[1][0]), y = (int) Math.round(p[1][1]);
		assertEquals(0, s.get(x, y), "ring is hollow");
		assertEquals(Sketch.PENCIL, s.get(x + 2, y));
	}

	@Test
	void uniqueStarsShareEnds() {
		List<int[]> segments = new ArrayList<>();
		float[][] a = {{1, 0, 0}, {0, 1, 0}};
		float[][] b = {{0, 1, 0}, {0, 0, 1}};
		List<Sketch.FigureStar> stars = Sketch.uniqueStars(new int[] {10, 20}, new int[] {20, 30}, a, b, new float[] {1, 2}, new float[] {2, 3}, segments);
		assertEquals(3, stars.size());
		assertEquals(1, segments.get(0)[1]);
		assertEquals(1, segments.get(1)[0]);
	}

	@Test
	void planetSketchStaysInside() {
		Sketch s = Sketch.planet(114, 34, 14, true, 0.0, new double[][] {{-3.0, 0}, {-1.9, 0}, {2.8, 0}, {9.0, 0}},
			new String[] {"I", "E", "G", "C"}, new boolean[] {false, false, true, false}, 1.0);
		assertFalse(s.empty());
		assertEquals(4, s.labels.size());
		for (Sketch.Label label : s.labels) {
			assertTrue(label.x() >= 0 && label.x() < 114, "moon letters stay on the page");
		}
	}
}
