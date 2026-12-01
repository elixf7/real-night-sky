package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DeepStarCardTest {
	private static DeepStarCatalog deep;

	@BeforeAll
	static void load() throws IOException {
		deep = DeepStarCatalog.loadBundled();
	}

	@Test
	void cardIsNamedByTychoAndHasNoRankFacts() {
		int i = deep.findTycho("TYC 4669-731-1");
		assertTrue(i >= 0);
		assertEquals(i, deep.findTycho("tyc 4669-731-1"));
		assertEquals(i, deep.findTycho("4669-731-1"));
		assertEquals(-1, deep.findTycho("TYC 1-2"));
		StarDescriber.Card card = StarDescriber.describeDeep(deep, i, 2026, 0L);
		assertEquals("TYC 4669-731-1", card.name().literal());
		assertEquals("Psc", card.constellation());
		assertNotNull(card.distance(), "Gaia distance");
		assertFalse(card.named());
		for (StarDescriber.Text fact : StarFacts.all(StarCatalog.single(deep, i), 0, 2026, false)) {
			assertFalse(fact.key() != null && (fact.key().contains("rank") || fact.key().contains("brightest")),
				"no ranking facts for a star outside the ranked catalog: " + fact.key());
		}
	}

	@Test
	void luminosityFollowsMagnitudeAndDistance() {
		int i = deep.findTycho("TYC 4669-731-1");
		StarCatalog one = StarCatalog.single(deep, i);
		// V 9.14 at ~1,660 ly (509 pc): absolute magnitude ≈ 0.6, so ≈ 60 Suns.
		assertTrue(one.luminosity[0] > 40.0F && one.luminosity[0] < 90.0F, "got " + one.luminosity[0]);
		assertFalse(one.ranked);
	}
}
