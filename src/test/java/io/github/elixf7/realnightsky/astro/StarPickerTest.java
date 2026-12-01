package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StarPickerTest {
	/** The spyglass view is ~7° tall; the pick circle is 1/14 of it, 0.5°. */
	private static final double RADIUS = Math.toRadians(7.0) * StarPicker.RADIUS_OF_VIEW;
	private static StarCatalog catalog;
	private static StarIndex index;

	@BeforeAll
	static void load() throws IOException {
		catalog = StarCatalog.loadBundled();
		index = new StarIndex(catalog);
	}

	private static int byHip(int hip) {
		for (int i = 0; i < catalog.count; i++) {
			if (catalog.hip[i] == hip) {
				return i;
			}
		}
		throw new AssertionError("no HIP " + hip);
	}

	private static double[] at(int i) {
		return new double[] {catalog.x[i], catalog.y[i], catalog.z[i]};
	}

	/** Zenith straight at the direction, so nothing near it is below the horizon. */
	private static int pick(double[] d, float faintest) {
		return StarPicker.pick(index, d, d, RADIUS, faintest);
	}

	@Test
	void indexFindsEveryStarNearADirection() {
		int alnilam = byHip(26311);
		double[] d = at(alnilam);
		Set<Integer> found = new HashSet<>();
		index.near(d, Math.toRadians(2.0), found::add);
		for (int i = 0; i < catalog.count; i++) {
			double cos = d[0] * catalog.x[i] + d[1] * catalog.y[i] + d[2] * catalog.z[i];
			if (cos > Math.cos(Math.toRadians(2.0))) {
				assertTrue(found.contains(i), "missed star " + i);
			}
		}
	}

	@Test
	void eachBeltStarIsPickedWhenAimedAt() {
		for (int hip : new int[] {26727, 26311, 25930}) { // Alnitak, Alnilam, Mintaka
			int star = byHip(hip);
			assertEquals(star, pick(at(star), 9.0F), "HIP " + hip);
		}
	}

	@Test
	void slightlyOffABrightStarStillPicksIt() {
		int alnilam = byHip(26311);
		double[] d = at(alnilam);
		// 0.25° away (half the pick radius), where fainter spyglass stars are closer to the crosshair
		double[] off = {d[0], d[1] + Math.toRadians(0.25), d[2]};
		double length = Math.sqrt(off[0] * off[0] + off[1] * off[1] + off[2] * off[2]);
		off[0] /= length;
		off[1] /= length;
		off[2] /= length;
		assertEquals(alnilam, pick(off, 9.0F));
	}

	@Test
	void invisibleStarsAreNeverPicked() {
		int faint = catalog.nakedEyeCount + 100; // a spyglass-tier star
		int picked = pick(at(faint), 6.5F);
		assertTrue(picked < 0 || catalog.mag[picked] <= 6.5F);
		double[] d = at(byHip(26311));
		double[] downUnder = {-d[0], -d[1], -d[2]}; // zenith opposite: the belt is below the horizon
		assertEquals(-1, StarPicker.pick(index, d, downUnder, RADIUS, 9.0F));
	}

	@Test
	void emptySkyPicksNothing() {
		// The south celestial pole region has stars, but a 0.5° circle with a mag-2 limit is empty almost anywhere.
		assertEquals(-1, pick(new double[] {0, 0, -1}, 2.0F));
	}
}
