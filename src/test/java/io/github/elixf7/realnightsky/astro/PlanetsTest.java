package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.cosinekitty.astronomy.Aberration;
import io.github.cosinekitty.astronomy.Astronomy;
import io.github.cosinekitty.astronomy.Body;
import io.github.cosinekitty.astronomy.IlluminationInfo;
import io.github.cosinekitty.astronomy.JupiterMoonsInfo;
import io.github.cosinekitty.astronomy.StateVector;
import io.github.cosinekitty.astronomy.Time;
import io.github.cosinekitty.astronomy.Vector;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Our Java port against Astronomy Engine itself (and Titan against JPL Horizons). */
class PlanetsTest {
	private static Planets planets;
	private static final Planets.Body[] OURS = {Planets.Body.MERCURY, Planets.Body.VENUS, Planets.Body.MARS, Planets.Body.JUPITER,
		Planets.Body.SATURN, Planets.Body.URANUS, Planets.Body.NEPTUNE};
	private static final Body[] THEIRS = {Body.Mercury, Body.Venus, Body.Mars, Body.Jupiter, Body.Saturn, Body.Uranus, Body.Neptune};

	@BeforeAll
	static void load() throws IOException {
		planets = Planets.loadBundled();
	}

	/** 50 UT dates spread over 1960-2100 (days since J2000). */
	private static double[] dates() {
		double[] out = new double[50];
		for (int k = 0; k < out.length; k++) {
			out[k] = -14600.0 + k * 1063.7 + 0.37 * k;
		}
		return out;
	}

	private static double arcminutesBetween(double[] a, double ax, double ay, double az) {
		double dot = (a[0] * ax + a[1] * ay + a[2] * az) / (Planets.length(a) * Math.sqrt(ax * ax + ay * ay + az * az));
		return Math.toDegrees(Math.acos(Math.min(1.0, dot))) * 60.0;
	}

	@Test
	void timeScaleMatches() {
		for (double ut : dates()) {
			assertEquals(new Time(ut).getTt(), Planets.ttDays(ut + 2451545.0), 2e-7, "TT at " + ut);
		}
	}

	@Test
	void positionsMatchWithinAnArcsecond() {
		double worst = 0.0;
		for (double ut : dates()) {
			Time time = new Time(ut);
			double tt = Planets.ttDays(ut + 2451545.0);
			for (int b = 0; b < OURS.length; b++) {
				Vector theirs = Astronomy.geoVector(THEIRS[b], time, Aberration.Corrected);
				double[] ours = planets.geo(OURS[b], tt);
				double off = arcminutesBetween(ours, theirs.getX(), theirs.getY(), theirs.getZ());
				worst = Math.max(worst, off);
				assertTrue(off < 1.0 / 60.0, OURS[b] + " at " + ut + " is " + off + "' off");
				assertEquals(theirs.length(), Planets.length(ours), 1e-6, OURS[b] + " distance at " + ut);
			}
		}
		System.out.println("worst planet difference: " + worst * 60.0 + " arcsec");
	}

	@Test
	void brightnessPhaseAndRingsMatch() {
		for (double ut : dates()) {
			Time time = new Time(ut);
			double tt = Planets.ttDays(ut + 2451545.0);
			for (int b = 0; b < OURS.length; b++) {
				IlluminationInfo theirs = Astronomy.illumination(THEIRS[b], time);
				Planets.Illumination ours = planets.illumination(OURS[b], tt);
				assertEquals(theirs.getMag(), ours.magnitude(), 0.02, OURS[b] + " magnitude at " + ut);
				assertEquals(theirs.getPhaseAngle(), ours.phaseAngle(), 0.01, OURS[b] + " phase at " + ut);
				assertEquals(theirs.getPhaseFraction(), ours.phaseFraction(), 0.001);
				assertEquals(theirs.getRingTilt(), ours.ringTilt(), 0.1, OURS[b] + " ring tilt at " + ut);
			}
		}
	}

	@Test
	void jupiterMoonsMatch() {
		for (double ut : dates()) {
			Time time = new Time(ut);
			double tt = Planets.ttDays(ut + 2451545.0);
			JupiterMoonsInfo theirs = Astronomy.jupiterMoons(time);
			StateVector[] expected = {theirs.getIo(), theirs.getEuropa(), theirs.getGanymede(), theirs.getCallisto()};
			double[][] ours = planets.jupiterMoons(tt);
			for (int m = 0; m < 4; m++) {
				assertEquals(expected[m].getX(), ours[m][0], 1e-10, "moon " + m + " at " + ut);
				assertEquals(expected[m].getY(), ours[m][1], 1e-10);
				assertEquals(expected[m].getZ(), ours[m][2], 1e-10);
			}
		}
	}

	@Test
	void plutoIsWithinAFewArcminutes() {
		double worst = 0.0;
		for (double ut : dates()) {
			if (ut < 0 || ut > 18262) {
				continue; // JPL's table is for 1800-2050; check 2000-2050
			}
			Vector theirs = Astronomy.geoVector(Body.Pluto, new Time(ut), Aberration.Corrected);
			double off = arcminutesBetween(planets.geoPluto(Planets.ttDays(ut + 2451545.0)), theirs.getX(), theirs.getY(), theirs.getZ());
			worst = Math.max(worst, off);
			assertEquals(Astronomy.illumination(Body.Pluto, new Time(ut)).getMag(), planets.plutoIllumination(Planets.ttDays(ut + 2451545.0)).magnitude(), 0.1);
		}
		System.out.println("worst Pluto difference: " + worst + " arcmin");
		assertTrue(worst < 5.0, "Pluto " + worst + "' off");
	}

	@Test
	void titanIsCloseToJplHorizons() {
		// JPL Horizons, Titan (606) relative to Saturn (699), ICRF, km, TDB (fetched 2026-11-24).
		double[][] horizons = {
			{2455197.5, -1.181497429927167E+06, 4.223918003362687E+05, 7.561793754017683E+04},
			{2461395.5, 6.758114482554476E+05, 9.924012312766355E+05, -1.264312847252314E+05},
			{2463018.5, 1.066632000187930E+06, -5.203448012823057E+05, -6.016651667003370E+04}};
		for (double[] row : horizons) {
			double[] ours = Planets.titan(row[0] - 2451545.0);
			double dx = ours[0] * Planets.KM_PER_AU - row[1];
			double dy = ours[1] * Planets.KM_PER_AU - row[2];
			double dz = ours[2] * Planets.KM_PER_AU - row[3];
			double off = Math.sqrt(dx * dx + dy * dy + dz * dz);
			System.out.printf("Titan at JD %.1f: %.0f km off (%.1f%% of its orbit)%n", row[0], off, 100 * off / 1221900.0);
			assertTrue(off < 0.05 * 1221900.0, "Titan " + off + " km off at JD " + row[0]);
		}
	}
}
