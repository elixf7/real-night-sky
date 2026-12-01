package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.cosinekitty.astronomy.Aberration;
import io.github.cosinekitty.astronomy.Astronomy;
import io.github.cosinekitty.astronomy.Body;
import io.github.cosinekitty.astronomy.EquatorEpoch;
import io.github.cosinekitty.astronomy.Equatorial;
import io.github.cosinekitty.astronomy.Observer;
import io.github.cosinekitty.astronomy.Refraction;
import io.github.cosinekitty.astronomy.Spherical;
import io.github.cosinekitty.astronomy.Time;
import io.github.cosinekitty.astronomy.Vector;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks Real Night Sky's sky math against Astronomy Engine (an independent, well-tested library) for real stars from the
 * bundled catalog. Exit criterion (Phase 4): alt/az errors under 0.1°.
 */
class SkyOrientationTest {
	private static final double MAX_ERROR_DEG = 0.1;

	/** Hipparcos numbers: Polaris, Sirius, Canopus, Arcturus, Vega, Capella, Rigel, Betelgeuse, Acrux, Antares, Altair, Deneb, Alnilam. */
	private static final int[] TEST_STARS = {11767, 32349, 30438, 69673, 91262, 24608, 24436, 27989, 60718, 80763, 97649, 102098, 26311};
	private static final int POLARIS = 11767, BETELGEUSE = 27989, ALNILAM = 26311;

	private static final Time[] TIMES = {
		new Time(2026, 12, 21, 23, 0, 0),
		new Time(2027, 6, 21, 3, 30, 0),
		new Time(2030, 3, 20, 20, 15, 0),
		new Time(2026, 9, 1, 12, 0, 0),
	};
	private static final double[] LATITUDES = {40, -34, 65, 0};

	private static StarCatalog catalog;

	@BeforeAll
	static void load() throws IOException {
		catalog = StarCatalog.loadBundled();
	}

	private static int index(int hip) {
		for (int i = 0; i < catalog.count; i++) {
			if (catalog.hip[i] == hip) {
				return i;
			}
		}
		throw new AssertionError("HIP " + hip + " not in catalog");
	}

	private static double jd(Time t) {
		return t.getUt() + AstroTime.J2000;
	}

	/** Reference altitude and azimuth (degrees) from Astronomy Engine, no refraction. */
	private static double[] referenceAltAz(int star, Time t, Observer observer) {
		Vector eqj = new Vector(catalog.x[star], catalog.y[star], catalog.z[star], t);
		Spherical hor = Astronomy.rotationEqjHor(t, observer).rotate(eqj).toHorizontal(Refraction.None);
		return new double[] {hor.getLat(), hor.getLon()};
	}

	/** Angle (degrees) between two (altitude, azimuth) directions. */
	private static double separation(double[] a, double[] b) {
		double alt1 = Math.toRadians(a[0]), alt2 = Math.toRadians(b[0]);
		double dAz = Math.toRadians(a[1] - b[1]);
		double cos = Math.sin(alt1) * Math.sin(alt2) + Math.cos(alt1) * Math.cos(alt2) * Math.cos(dAz);
		return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
	}

	private static double[] ourAltAz(Mat3 m, int star) {
		double x = catalog.x[star], y = catalog.y[star], z = catalog.z[star];
		return new double[] {Math.toDegrees(SkyOrientation.altitude(m, x, y, z)), Math.toDegrees(SkyOrientation.azimuth(m, x, y, z))};
	}

	@Test
	void starsMatchReferenceForGivenSiderealTime() {
		double worst = 0;
		for (Time t : TIMES) {
			for (double lat : LATITUDES) {
				Observer observer = new Observer(lat, 0, 0);
				double lst = Math.toRadians(Astronomy.siderealTime(t) * 15.0);
				Mat3 m = SkyOrientation.equatorialToWorld(jd(t), lst, Math.toRadians(lat));
				for (int hip : TEST_STARS) {
					int star = index(hip);
					worst = Math.max(worst, separation(ourAltAz(m, star), referenceAltAz(star, t, observer)));
				}
			}
		}
		System.out.printf("[realnightsky-test] worst star error %.4f deg%n", worst);
		assertTrue(worst < MAX_ERROR_DEG, "worst error " + worst + "°");
	}

	/** The game path end to end: a real moment's sun hour angle + date + latitude must give the real sky. */
	@Test
	void minecraftSunLockGivesRealSky() {
		double worst = 0;
		for (Time t : TIMES) {
			for (double lat : LATITUDES) {
				Observer observer = new Observer(lat, 0, 0);
				double sunHourAngle = Math.toRadians(Astronomy.hourAngle(Body.Sun, t, observer) * 15.0);
				Mat3 m = SkyOrientation.forMinecraftSun(jd(t), sunHourAngle, Math.toRadians(lat));
				for (int hip : TEST_STARS) {
					int star = index(hip);
					worst = Math.max(worst, separation(ourAltAz(m, star), referenceAltAz(star, t, observer)));
				}
			}
		}
		System.out.printf("[realnightsky-test] worst star error %.4f deg%n", worst);
		assertTrue(worst < MAX_ERROR_DEG, "worst error " + worst + "°");
	}

	@Test
	void sunPositionMatchesReference() {
		double worst = 0;
		Observer observer = new Observer(0, 0, 0);
		for (int day = 0; day < 365 * 30; day += 7) {
			Time t = new Time(2015, 1, 1, 0, 0, 0).addDays(day);
			Equatorial ref = Astronomy.equator(Body.Sun, t, observer, EquatorEpoch.OfDate, Aberration.Corrected);
			double[] ours = Sun.raDec(jd(t));
			double dRa = Math.toDegrees(AstroTime.wrapSigned(ours[0] - Math.toRadians(ref.getRa() * 15.0))) * Math.cos(ours[1]);
			double dDec = Math.toDegrees(ours[1]) - ref.getDec();
			worst = Math.max(worst, Math.hypot(dRa, dDec));
		}
		System.out.printf("[realnightsky-test] worst sun error %.4f deg%n", worst);
		assertTrue(worst < 0.02, "worst sun error " + worst + "°");
	}

	@Test
	void polarisAltitudeIsLatitude() {
		int polaris = index(POLARIS);
		for (double lat : new double[] {10, 40, 60}) {
			for (double sunAngle = 0; sunAngle < 2 * Math.PI; sunAngle += 0.5) {
				Mat3 m = SkyOrientation.forMinecraftSun(jd(TIMES[0]), sunAngle, Math.toRadians(lat));
				double alt = ourAltAz(m, polaris)[0];
				assertEquals(lat, alt, 0.75, "Polaris altitude at latitude " + lat);
			}
		}
	}

	/** Not mirrored: a proper rotation, and Betelgeuse is north (left, facing east) of Orion's belt as it rises. */
	@Test
	void skyIsNotMirrored() {
		Mat3 m = SkyOrientation.forMinecraftSun(jd(TIMES[0]), Math.toRadians(100), Math.toRadians(40));
		assertEquals(1.0, m.determinant(), 1e-9);
		int betelgeuse = index(BETELGEUSE), belt = index(ALNILAM);
		double betelgeuseZ = m.apply(2, catalog.x[betelgeuse], catalog.y[betelgeuse], catalog.z[betelgeuse]);
		double beltZ = m.apply(2, catalog.x[belt], catalog.y[belt], catalog.z[belt]);
		assertTrue(betelgeuseZ < beltZ, "Betelgeuse should be north (−Z) of the belt");
	}

	/**
	 * Phase 3's placeholder (vanilla pose Y(−90)·X(starAngle) applied to (−z, −x, y)) is this model at the equator
	 * with the sun at RA 12h, without precession.
	 */
	@Test
	void reproducesPhase3Placeholder() {
		Mat3 swizzle = Mat3.of(0, 0, -1, -1, 0, 0, 0, 1, 0);
		for (double starAngle = 0; starAngle < 2 * Math.PI; starAngle += 0.4) {
			Mat3 old = Mat3.rotY(Math.toRadians(-90)).times(Mat3.rotX(starAngle)).times(swizzle);
			Mat3 now = SkyOrientation.horizonToWorld(0).times(Mat3.rotZ(-(Math.PI + starAngle)));
			for (int r = 0; r < 3; r++) {
				for (int c = 0; c < 3; c++) {
					assertEquals(old.get(r, c), now.get(r, c), 1e-9, "element " + r + "," + c + " at starAngle " + starAngle);
				}
			}
		}
	}

	@Test
	void midnightShowsTheAntisolarPoint() {
		double jd = AstroTime.julianDay(LocalDate.of(2026, 12, 21), 12);
		Mat3 m = SkyOrientation.forMinecraftSun(jd, Math.PI, Math.toRadians(40));
		double[] sun = Sun.raDec(jd);
		// The point opposite the sun crosses the meridian (due south at 40°N, declination +23.4°).
		double ra = sun[0] + Math.PI, dec = -sun[1];
		Mat3 toJ2000 = transpose(Precession.fromJ2000(jd));
		double[] v = toJ2000.apply(Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec));
		assertEquals(0.0, m.apply(0, v[0], v[1], v[2]), 1e-3, "anti-solar point is on the meridian (no east component)");
		assertTrue(m.apply(2, v[0], v[1], v[2]) > 0, "and in the south");
	}

	@Test
	void matchingUtcRecoversRealMoment() {
		Observer greenwich = new Observer(40, 0, 0);
		for (Time t : TIMES) {
			double sunHourAngle = Math.toRadians(Astronomy.hourAngle(Body.Sun, t, greenwich) * 15.0);
			double found = SkyOrientation.matchingUtcJulianDay(jd(t) + 0.2, sunHourAngle);
			assertEquals(jd(t), found, 60.0 / 86400.0, "within a minute");
		}
	}

	private static Mat3 transpose(Mat3 m) {
		return Mat3.of(m.get(0, 0), m.get(1, 0), m.get(2, 0), m.get(0, 1), m.get(1, 1), m.get(2, 1), m.get(0, 2), m.get(1, 2), m.get(2, 2));
	}
}
