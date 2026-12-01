package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.Planets.Body;
import io.github.elixf7.realnightsky.data.SmallBodyTable;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Phase 17: the small-body table and math against JPL Horizons (check rows in {@link SmallBodiesCheckRows}). */
class SmallBodiesTest {
	private static Planets planets;
	private static SmallBodyTable table;

	@BeforeAll
	static void load() throws IOException {
		planets = Planets.loadBundled();
		long start = System.nanoTime();
		table = SmallBodyTable.loadBundled();
		double ms = (System.nanoTime() - start) / 1e6;
		System.out.printf("small_bodies.bin: %.1f KB, %d bodies, loaded in %.1f ms%n", table.bytes / 1024.0, table.size(), ms);
		assertTrue(ms < 20 || reload() < 20, "loads in under 20 ms");
	}

	private static double reload() throws IOException {
		long start = System.nanoTime(); // the first load also warms up the JIT and class loading
		SmallBodyTable.loadBundled();
		return (System.nanoTime() - start) / 1e6;
	}

	private static final Map<SmallBody, double[][]> ROWS = Map.ofEntries(
		Map.entry(SmallBody.CERES, SmallBodiesCheckRows.CERES), Map.entry(SmallBody.PALLAS, SmallBodiesCheckRows.PALLAS),
		Map.entry(SmallBody.JUNO, SmallBodiesCheckRows.JUNO), Map.entry(SmallBody.VESTA, SmallBodiesCheckRows.VESTA),
		Map.entry(SmallBody.ENCKE, SmallBodiesCheckRows.ENCKE), Map.entry(SmallBody.TEMPEL_TUTTLE, SmallBodiesCheckRows.TEMPEL_TUTTLE),
		Map.entry(SmallBody.HALLEY, SmallBodiesCheckRows.HALLEY), Map.entry(SmallBody.VOYAGER1, SmallBodiesCheckRows.VOYAGER1),
		Map.entry(SmallBody.VOYAGER2, SmallBodiesCheckRows.VOYAGER2), Map.entry(SmallBody.PIONEER10, SmallBodiesCheckRows.PIONEER10),
		Map.entry(SmallBody.PIONEER11, SmallBodiesCheckRows.PIONEER11), Map.entry(SmallBody.NEW_HORIZONS, SmallBodiesCheckRows.NEW_HORIZONS),
		Map.entry(SmallBody.JWST, SmallBodiesCheckRows.JWST));

	private static double[] radec(double raDeg, double decDeg) {
		double ra = Math.toRadians(raDeg), dec = Math.toRadians(decDeg);
		return new double[] {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
	}

	@Test
	void everyTableBodyIsWithinATenthOfADegreeOfHorizons() {
		for (SmallBody body : SmallBody.values()) {
			if (body.estimated()) {
				continue;
			}
			double worst = 0;
			for (double[] row : ROWS.get(body)) {
				double tt = row[0] - AstroTime.J2000;
				double[] ours = SmallBodies.direction(planets, table, body, tt);
				assertNotNull(ours, body + " at JD " + row[0]);
				double off = Planets.angleDegrees(ours, radec(row[1], row[2]));
				worst = Math.max(worst, off);
				assertTrue(off < 0.1, body + " is " + off + "° off at JD " + row[0]);
			}
			System.out.printf("%s: worst %.4f° (%.1f\")%n", body, worst, worst * 3600);
		}
	}

	@Test
	void jwstEstimateIsWithinFiveDegrees() {
		double worst = 0;
		for (double[] row : SmallBodiesCheckRows.JWST) {
			double tt = row[0] - AstroTime.J2000;
			double off = Planets.angleDegrees(SmallBodies.direction(planets, table, SmallBody.JWST, tt), radec(row[1], row[2]));
			worst = Math.max(worst, off);
			assertTrue(off < 5.0, "JWST " + off + "° off at JD " + row[0]);
		}
		System.out.printf("JWST estimate: worst %.2f°%n", worst);
	}

	@Test
	void asteroidBrightnessMatchesHorizons() {
		for (SmallBody body : new SmallBody[] {SmallBody.CERES, SmallBody.PALLAS, SmallBody.JUNO, SmallBody.VESTA}) {
			for (double[] row : ROWS.get(body)) {
				double tt = row[0] - AstroTime.J2000;
				SmallBodies.View v = SmallBodies.view(table, body, planets.helio(Body.EARTH, tt), tt);
				assertEquals(row[3], v.magnitude(), 0.1, body + " at JD " + row[0]);
			}
		}
	}

	@Test
	void researchDatesComeOut() {
		// Ceres 6.8 on 2027-01-06, Vesta 5.5 on 2029-07-14 (Horizons observer tables).
		assertEquals(6.79, magnitude(SmallBody.CERES, 2461411.5), 0.1);
		assertEquals(5.48, magnitude(SmallBody.VESTA, 2462331.5), 0.1);
		// §10.2: Encke by Yoshida's law: 9.3 on 2027-01-09, 8.4 on 2027-01-19 (Horizons r, Δ; 0.15 mag allows our
		// slightly different r, Δ and the 0h vs perihelion-day rounding).
		assertEquals(9.3, magnitude(SmallBody.ENCKE, 2461414.5), 0.15);
		assertEquals(8.4, magnitude(SmallBody.ENCKE, 2461424.5), 0.15);
		// Halley near aphelion: 25+.
		assertTrue(magnitude(SmallBody.HALLEY, 2461395.5) > 24.0);
		// Tempel-Tuttle at its 2031 perihelion: ~9.7 (§10.4).
		assertEquals(9.7, magnitude(SmallBody.TEMPEL_TUTTLE, 2463007.5), 0.2);
	}

	private static double magnitude(SmallBody body, double jd) {
		double tt = jd - AstroTime.J2000;
		return SmallBodies.view(table, body, planets.helio(Body.EARTH, tt), tt).magnitude();
	}

	@Test
	void cometLawHasNoJumps() {
		// Along Encke's real 2027 return (the pieces only meet sensibly with real r and Δ), 6 hours at a time.
		double peri = table.track("encke").perihelia()[0];
		double last = magnitude(SmallBody.ENCKE, peri - 140 + AstroTime.J2000);
		for (double d = -140; d < 140; d += 0.25) {
			double m = magnitude(SmallBody.ENCKE, peri + d + 0.25 + AstroTime.J2000);
			assertTrue(Math.abs(m - last) < 0.2, "jump of " + (m - last) + " at day " + d);
			last = m;
		}
	}

	@Test
	void enckeIsDenseAroundPerihelion() {
		SmallBodyTable.Track track = table.track("encke");
		assertEquals(6, track.perihelia().length);
		// 2027-02-10.23 TT (Yoshida: Feb 10.229)
		assertEquals(2461446.73 - AstroTime.J2000, track.perihelia()[0], 0.02);
		assertEquals(1.0, track.segment(track.perihelia()[0]).step(), 1e-9);
		assertEquals(10.0, track.segment(track.perihelia()[0] + 200).step(), 1e-9);
		assertEquals(2463007.483 - AstroTime.J2000, table.track("tempel_tuttle").perihelia()[0], 0.02);
	}

	@Test
	void outsideTheTableNothingIsReturned() {
		double before = 2460600.5 - AstroTime.J2000; // 2024-10
		double after = 2468400.5 - AstroTime.J2000; // 2046-02
		for (SmallBody body : SmallBody.values()) {
			if (body.estimated()) {
				assertTrue(SmallBodies.covers(table, body, before) && SmallBodies.covers(table, body, after));
				assertNotNull(SmallBodies.direction(planets, table, body, 2480000.5 - AstroTime.J2000), "JWST works for any date");
				continue;
			}
			assertFalse(SmallBodies.covers(table, body, before), body.name());
			assertFalse(SmallBodies.covers(table, body, after), body.name());
			assertNull(SmallBodies.direction(planets, table, body, before));
			assertNull(SmallBodies.compute(planets, table, after).view(body));
			assertTrue(SmallBodies.covers(table, body, 2461395.5 - AstroTime.J2000));
		}
	}

	@Test
	void cometTailPointsAwayFromTheSun() {
		double[] earth;
		for (double jd = 2461380.5; jd < 2461500.5; jd += 7.3) {
			double tt = jd - AstroTime.J2000;
			earth = planets.helio(Body.EARTH, tt);
			SmallBodies.View v = SmallBodies.view(table, SmallBody.ENCKE, earth, tt);
			double[] sun = SmallBodies.unit(new double[] {-earth[0], -earth[1], -earth[2]});
			double sunward = SmallBodies.positionAngle(v.direction(), sun);
			double off = Math.abs(((v.tailPa() - sunward - 180.0) % 360.0 + 540.0) % 360.0 - 180.0);
			assertTrue(off < 1.0, "tail " + off + "° from anti-Sun at JD " + jd);
			assertTrue(v.tailLengthDeg() > 0, "Encke is active near perihelion");
		}
	}

	@Test
	void positionAngleConvention() {
		double[] from = radec(90, 0);
		assertEquals(0.0, SmallBodies.positionAngle(from, radec(90, 1)), 1e-6);
		assertEquals(90.0, SmallBodies.positionAngle(from, radec(91, 0)), 1e-6);
	}

	@Test
	void spacecraftRowsMakeSense() {
		double tt = 2461395.5 - AstroTime.J2000; // 2026-12-21
		SmallBodies.Snapshot s = SmallBodies.compute(planets, table, tt);
		SmallBodies.View v1 = s.view(SmallBody.VOYAGER1);
		assertFalse(v1.visible());
		assertEquals(1.0, v1.lightDays(), 0.01, "Voyager 1 is about one light-day away (research §3)");
		assertEquals(16.9, v1.radialKmS(), 0.2);
		assertEquals(13, s.views().size());
	}

	@Test
	void snapshotIsCheap() {
		double tt = 2461395.5 - AstroTime.J2000;
		for (int i = 0; i < 20000; i++) {
			SmallBodies.compute(planets, table, tt + i * 1e-3);
		}
		long start = System.nanoTime();
		int n = 20000;
		for (int i = 0; i < n; i++) {
			SmallBodies.compute(planets, table, tt + i * 1e-3);
		}
		double ms = (System.nanoTime() - start) / 1e6 / n;
		System.out.printf("snapshot: %.4f ms%n", ms);
		assertTrue(ms < 0.05, "snapshot " + ms + " ms");
	}
}
