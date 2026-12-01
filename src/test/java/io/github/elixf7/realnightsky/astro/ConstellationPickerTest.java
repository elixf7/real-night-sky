package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import java.io.IOException;
import java.io.StringReader;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ConstellationPickerTest {
	private static final double RADIUS = Math.toRadians(ConstellationPicker.DEFAULT_RADIUS_DEGREES);

	/** Unit vector at right ascension and declination, in degrees. */
	private static double[] at(double raDeg, double decDeg) {
		double ra = Math.toRadians(raDeg);
		double dec = Math.toRadians(decDeg);
		return new double[] {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
	}

	private static String row(String abbr, double[] a, double[] b) {
		return String.format(Locale.ROOT, "%s\t1\t%f\t%f\t%f\t2\t2\t%f\t%f\t%f\t2%n", abbr, a[0], a[1], a[2], b[0], b[1], b[2]);
	}

	/** Two figures on the celestial equator: AAA from RA 0° to 10°, BBB from RA 30° to 40°. */
	private static ConstellationCatalog twoFigures() throws IOException {
		return ConstellationCatalog.read(new StringReader(
			row("AAA", at(0, 0), at(10, 0)) + row("BBB", at(30, 0), at(40, 0))));
	}

	@Test
	void picksTheNearestFigureWithinRange() throws IOException {
		ConstellationCatalog catalog = twoFigures();
		double[] up = at(20, 90); // north pole overhead: the whole equator is on the horizon, which counts as up
		assertEquals(0, ConstellationPicker.pick(catalog, at(5, 3), up, RADIUS), "just above AAA's line");
		assertEquals(0, ConstellationPicker.pick(catalog, at(-5, 0), up, RADIUS), "past AAA's end, 5° from it");
		assertEquals(0, ConstellationPicker.pick(catalog, at(19, 0), up, RADIUS), "9° from AAA, 11° from BBB");
		assertEquals(1, ConstellationPicker.pick(catalog, at(22, 0), up, RADIUS), "12° from AAA, 8° from BBB");
		assertEquals(-1, ConstellationPicker.pick(catalog, at(90, 0), up, RADIUS), "far from both");
		assertEquals(-1, ConstellationPicker.pick(catalog, at(5, 20), up, RADIUS), "20° above AAA");
		double[] angles = new double[2];
		ConstellationPicker.angles(catalog, at(22, 0), up, angles);
		assertEquals(12.0, Math.toDegrees(angles[0]), 1e-4);
		assertEquals(8.0, Math.toDegrees(angles[1]), 1e-4);
	}

	@Test
	void neverPicksAFigureBelowTheHorizon() throws IOException {
		ConstellationCatalog catalog = twoFigures();
		double[] up = at(120, 0); // zenith at RA 120°: AAA (RA 0–10°) is below the horizon, BBB is just above
		assertEquals(-1, ConstellationPicker.pick(catalog, at(5, 0), up, RADIUS));
		assertEquals(1, ConstellationPicker.pick(catalog, at(5, 0), up, Math.toRadians(30)));
	}

	@Test
	void angleToTheMiddleOfAnArc() {
		double[] closest = new double[3];
		double[] a = at(0, 0);
		double[] b = at(10, 0);
		double angle = ConstellationPicker.angleToSegment(at(5, 7), a[0], a[1], a[2], b[0], b[1], b[2], closest);
		assertEquals(7.0, Math.toDegrees(angle), 1e-9);
		double[] foot = at(5, 0);
		for (int i = 0; i < 3; i++) {
			assertEquals(foot[i], closest[i], 1e-9);
		}
	}

	@Test
	void pointingAtBetelgeusePicksOrion() throws IOException {
		ConstellationCatalog catalog = ConstellationCatalog.loadBundled();
		double[] betelgeuse = at(88.79, 7.41);
		int picked = ConstellationPicker.pick(catalog, betelgeuse, betelgeuse, RADIUS);
		assertEquals("Ori", catalog.abbreviation[picked]);
		double[] deneb = at(310.36, 45.28);
		assertEquals("Cyg", catalog.abbreviation[ConstellationPicker.pick(catalog, deneb, deneb, RADIUS)]);
	}
}
