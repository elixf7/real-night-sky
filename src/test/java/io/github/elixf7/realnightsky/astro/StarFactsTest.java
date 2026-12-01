package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StarFactsTest {
	private static StarCatalog catalog;
	private static StarNames names;

	@BeforeAll
	static void load() throws IOException {
		catalog = StarCatalog.loadBundled();
		names = StarNames.loadBundled();
	}

	private static int byHip(int hip) {
		for (int i = 0; i < catalog.count; i++) {
			if (catalog.hip[i] == hip) {
				return i;
			}
		}
		throw new AssertionError("no HIP " + hip);
	}

	private static double radius(int hip) {
		int i = byHip(hip);
		return StarFacts.radiusSuns(catalog.luminosity[i], StarFacts.kelvin(catalog, i));
	}

	@Test
	void sizesMatchKnownStars() {
		// Published radii: Sirius 1.7, Vega 2.7, Rigil Kentaurus 1.2, Arcturus 25, Rigel ~79, Betelgeuse ~640-760.
		assertInRange(radius(32349), 1.3, 2.3, "Sirius");
		assertInRange(radius(91262), 2.0, 3.5, "Vega");
		assertInRange(radius(71683), 0.9, 1.6, "Rigil Kentaurus");
		assertInRange(radius(69673), 15, 35, "Arcturus");
		assertInRange(radius(24436), 40, 130, "Rigel");
		assertInRange(radius(27989), 400, 1200, "Betelgeuse");
	}

	private static void assertInRange(double value, double lo, double hi, String what) {
		assertTrue(value >= lo && value <= hi, what + ": " + value);
	}

	@Test
	void everyStarGetsFactsAndNeighborsDiffer() {
		Set<String> firstFacts = new HashSet<>();
		for (int i = 0; i < catalog.count; i++) {
			List<Text> facts = StarFacts.facts(catalog, i, 2026, false);
			assertFalse(facts.isEmpty(), "no facts for star " + i);
			assertTrue(facts.size() <= 2);
			if (i >= 5000 && i < 5050) {
				firstFacts.add(facts.get(0).key());
			}
		}
		assertTrue(firstFacts.size() >= 5, "fifty neighbors should open with varied facts, got " + firstFacts);
	}

	@Test
	void numbersReadNaturally() {
		assertEquals("1st", StarFacts.ordinal(1));
		assertEquals("1,234th", StarFacts.ordinal(1234));
		assertEquals("760", StarFacts.times(763));
		assertEquals("34", StarFacts.times(34.4));
		assertEquals("1,200", StarFacts.times(1234));
		assertEquals("realnightsky.fact.million", StarFacts.years(77e6).key());
		assertEquals("340", StarFacts.years(341).literal());
		assertEquals("realnightsky.fact.minutes", StarFacts.duration(45 * 60).key());
	}

	/** Writes every named star's type and icon to build/star_review.md, for a human check. */
	@Test
	void writeReviewTable() throws IOException {
		List<String> lines = new ArrayList<>();
		lines.add("| Star | Mag | Type | Icon | Facts |");
		lines.add("|---|---|---|---|---|");
		for (int i = 0; i < catalog.count; i++) {
			StarNames.Entry entry = names.get(catalog.hip[i]);
			if (entry == null || entry.proper().isEmpty()) {
				continue;
			}
			StarDescriber.Card card = StarDescriber.describe(catalog, i, names, 2026);
			lines.add("| " + entry.proper() + " | " + catalog.mag[i] + " | " + words(card.type()) + " | " + card.icon() + " | "
				+ card.computedFact().stream().map(t -> t.key().replace("realnightsky.fact.", "")).toList() + " |");
		}
		Files.createDirectories(Path.of("build"));
		Files.write(Path.of("build/star_review.md"), lines);
	}

	private static String words(Text type) {
		if (type.args().length == 0) {
			return type.key().replace("realnightsky.star.kind.", "");
		}
		return ((Text) type.args()[0]).key().replace("realnightsky.star.color.", "") + " "
			+ ((Text) type.args()[1]).key().replace("realnightsky.star.size.", "");
	}

	@Test
	void factsRotateByNightWithAtMostOneMinecraftComparison() {
		java.util.Set<String> minecraftKeys = java.util.Set.of("realnightsky.fact.elytra", "realnightsky.fact.world_light", "realnightsky.fact.worlds_away",
			"realnightsky.fact.worlds_wide", "realnightsky.fact.coming_closer", "realnightsky.fact.moving_away");
		for (int star : new int[] {200, 1500, 4000, 8000}) {
			java.util.Set<String> seen = new java.util.HashSet<>();
			int withMinecraft = 0;
			for (long night = 0; night < 24; night++) {
				java.util.List<StarDescriber.Text> facts = StarFacts.facts(catalog, star, 2026, false, night);
				org.junit.jupiter.api.Assertions.assertTrue(facts.size() <= 2);
				long mc = facts.stream().filter(t -> minecraftKeys.contains(t.key())).count();
				org.junit.jupiter.api.Assertions.assertTrue(mc <= 1, "never two Minecraft comparisons at once");
				withMinecraft += mc > 0 ? 1 : 0;
				facts.forEach(t -> seen.add(t.key()));
			}
			org.junit.jupiter.api.Assertions.assertTrue(seen.size() >= 4, "star " + star + " shows a variety over the nights: " + seen);
			org.junit.jupiter.api.Assertions.assertTrue(withMinecraft < 16, "the science leads: " + withMinecraft + " of 24 nights");
		}
	}

	@Test
	void lightBeforeIsAlwaysTrue() {
		// Light that left in 1500 set out before Galileo's telescope (1609), not before the printing press (1440).
		StarDescriber.Text t = StarFacts.lightBefore(526.0F, 2026);
		org.junit.jupiter.api.Assertions.assertEquals("realnightsky.fact.event.telescope", ((StarDescriber.Text) t.args()[0]).key());
		org.junit.jupiter.api.Assertions.assertNull(StarFacts.lightBefore(20.0F, 2026), "light from 2006 set out after every event");
	}

	@Test
	void sunSeenFromOtherStars() {
		// Published values: from Alpha Centauri the Sun is about magnitude 0.5; from Sirius about 1.9.
		assertEquals(0.46, StarFacts.sunMagnitudeFrom(4.37), 0.05);
		assertEquals(1.94, StarFacts.sunMagnitudeFrom(8.6), 0.05);
		assertEquals("realnightsky.fact.sun_from_here.bright", StarFacts.sunFromHere(8.6).key());
		assertEquals("realnightsky.fact.sun_from_here.spyglass", StarFacts.sunFromHere(100).key()); // ~7.3
		assertEquals("realnightsky.fact.sun_from_here.lost", StarFacts.sunFromHere(2000).key()); // ~18.8
	}

	@Test
	void parallaxAsACoin() {
		// Sirius: parallax 379 mas. A 2.4 cm coin subtends that at 0.024 / (379e-3 / 206265) m ≈ 13 km.
		assertEquals(13.1, StarFacts.coinDistanceKm(8.6), 0.3);
		assertEquals(152.0, StarFacts.coinDistanceKm(100), 2.0);
	}

	@Test
	void allFactsIncludeTonightsAndMore() {
		int sirius = byHip(32349);
		List<Text> all = StarFacts.all(catalog, sirius, 2026, true);
		Set<String> keys = new HashSet<>();
		all.forEach(t -> keys.add(t.key()));
		for (Text t : StarFacts.facts(catalog, sirius, 2026, true, 5L)) {
			assertTrue(keys.contains(t.key()), "tonight's facts are among all of them: " + t.key());
		}
		assertTrue(all.size() >= 8, "a well-measured star has many computed facts");
	}
}
