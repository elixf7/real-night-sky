package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ConstellationFactsTest {
	private static StarCatalog catalog;
	private static ConstellationFacts table;

	@BeforeAll
	static void load() throws IOException {
		catalog = StarCatalog.loadBundled();
		table = ConstellationFacts.loadBundled();
	}

	@Test
	void tableHasAll88() {
		assertEquals(88, table.size());
		for (String code : catalog.constellations) {
			assertNotNull(table.row(code), code);
		}
		assertEquals(1, table.row("Hya").rank());
		assertEquals(26, table.row("Ori").rank());
		assertEquals(88, table.row("Cru").rank());
		assertEquals("ptolemy", table.row("Ori").origin());
		assertEquals("lacaille", table.row("Ant").origin());
		assertEquals("argo", table.row("Car").origin());
	}

	@Test
	void orion() {
		ConstellationFacts.Facts orion = table.facts("Ori", catalog, 40.0);
		assertEquals(24436, catalog.hip[orion.brightestStar()], "Rigel");
		assertTrue(orion.bestMonth() == 1 || orion.bestMonth() == 2, "January or February, got " + orion.bestMonth());
		assertEquals(ConstellationFacts.Visibility.SEASONAL, orion.visibility());
	}

	@Test
	void latitudeDecidesWhatNeverSetsOrNeverRises() {
		assertEquals(ConstellationFacts.Visibility.ALWAYS_UP, table.facts("UMi", catalog, 40.0).visibility());
		assertEquals(ConstellationFacts.Visibility.NEVER_RISES, table.facts("Oct", catalog, 40.0).visibility());
		assertEquals(ConstellationFacts.Visibility.SEASONAL, table.facts("Cru", catalog, -20.0).visibility());
		assertEquals(ConstellationFacts.Visibility.NEVER_RISES, table.facts("UMi", catalog, -40.0).visibility());
	}

	@Test
	void seasonsFollowRightAscension() {
		assertEquals(1, ConstellationFacts.bestMonth(3.7));
		assertEquals(7, ConstellationFacts.bestMonth(15.7));
		assertEquals(12, ConstellationFacts.bestMonth(1.7));
	}

	@Test
	void ordinals() {
		assertEquals("1st", ConstellationFacts.ordinal(1));
		assertEquals("2nd", ConstellationFacts.ordinal(2));
		assertEquals("3rd", ConstellationFacts.ordinal(3));
		assertEquals("11th", ConstellationFacts.ordinal(11));
		assertEquals("22nd", ConstellationFacts.ordinal(22));
		assertEquals("26th", ConstellationFacts.ordinal(26));
	}
}
