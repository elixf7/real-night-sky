package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Phase 16: facts worked out from the deep-sky catalog. */
class DeepSkyFactsTest {
	private static DeepSkyCatalog catalog;

	@BeforeAll
	static void load() throws IOException {
		catalog = DeepSkyCatalog.loadBundled();
	}

	private static List<String> keys(String id) {
		return DeepSkyFacts.facts(catalog, catalog.byId(id)).stream().map(Text::key).toList();
	}

	@Test
	void everyObjectHasAtLeastTwo() {
		for (Entry e : catalog.entries) {
			assertTrue(DeepSkyFacts.facts(catalog, e).size() >= 2, e.id());
		}
	}

	@Test
	void caldwellAndRank() {
		assertTrue(keys("c63").contains("realnightsky.dsofact.caldwell"));
		// The LMC is the brightest galaxy (mag 0.9), then the SMC, then Andromeda.
		assertEquals(1, DeepSkyFacts.rank(catalog, catalog.byId("lmc")));
		assertEquals(3, DeepSkyFacts.rank(catalog, catalog.byId("m31")));
	}

	@Test
	void sizes() {
		assertEquals("realnightsky.dsofact.size_moons", DeepSkyFacts.size(catalog.byId("m31")).key()); // 190' ≈ 6 Moons
		assertEquals("6", DeepSkyFacts.size(catalog.byId("m31")).args()[0]);
		Text ring = DeepSkyFacts.size(catalog.byId("m57"));
		assertEquals("realnightsky.dsofact.size_fits", ring.key());
		assertEquals("22", ring.args()[0]); // 1.4' → 31/1.4
	}

	@Test
	void neighborsAndClouds() {
		// M84's nearest neighbor is M86, about 17' away.
		Entry m84 = catalog.byId("m84");
		assertEquals("m86", DeepSkyFacts.nearest(catalog, m84).id());
		assertEquals("17′", DeepSkyFacts.angle(DeepSkyFacts.separationDeg(m84, catalog.byId("m86"))));
		// A cluster drawn inside the LMC gets the "another galaxy" fact, not its own light-travel time.
		List<String> k = keys("ngc1850");
		assertTrue(k.contains("realnightsky.dsofact.in_cloud"));
		assertTrue(!k.contains("realnightsky.dsofact.light_left"));
	}

	@Test
	void years() {
		assertEquals("650", DeepSkyFacts.years(650).literal());
		assertEquals("54", DeepSkyFacts.years(54_000_000).args()[0]);
		assertEquals("2.5", DeepSkyFacts.years(2_500_000).args()[0]);
	}
}
