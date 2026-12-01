package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StarDescriberTest {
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

	@Test
	void designations() {
		assertEquals("Alpha Orionis", StarDescriber.designation("58Alp Ori"));
		assertEquals("Alpha¹ Centauri", StarDescriber.designation("Alp1Cen"));
		assertEquals("Alpha Canis Majoris", StarDescriber.designation("9Alp CMa"));
		assertEquals("80 Ursae Majoris", StarDescriber.designation("80    UMa"));
		assertEquals("Mu Cephei", StarDescriber.designation("Mu  Cep"));
		assertEquals("Beta¹ Cygni", StarDescriber.designation("6Bet1Cyg"));
		assertEquals("Alpha² Librae", StarDescriber.designation("9Alp2Lib"));
		assertNull(StarDescriber.designation(""));
		assertNull(StarDescriber.designation("Foo Xyz"));
	}

	@Test
	void everyCatalogConstellationHasAGenitive() {
		assertEquals(88, StarDescriber.GENITIVE.size());
		for (String code : catalog.constellations) {
			assertTrue(StarDescriber.GENITIVE.containsKey(code), code);
		}
	}

	@Test
	void betelgeuse() {
		StarDescriber.Card card = StarDescriber.describe(catalog, byHip(27989), names, 2026);
		assertEquals("Betelgeuse", card.name().literal());
		assertEquals("Alpha Orionis", card.subtitle().literal());
		assertEquals("Ori", card.constellation());
		assertEquals(StarDescriber.Fame.NAMED, card.fame());
		assertTrue(card.named());
		assertEquals("star_red_supergiant", card.icon());
		Text type = card.type();
		assertEquals("realnightsky.card.type", type.key());
		assertEquals("realnightsky.star.color.red", ((Text) type.args()[0]).key());
		assertEquals("realnightsky.star.size.supergiant", ((Text) type.args()[1]).key());
		assertEquals("498", card.distance().args()[0]);
		assertEquals("realnightsky.fact.star.27989", card.handFactKey());
		// remarkable facts come first: its rank in the whole sky
		assertEquals("realnightsky.fact.sky_rank", card.computedFact().get(0).key());
		assertEquals(2, card.computedFact().size());
	}

	@Test
	void nearbyStarsGetAnExactYearAndSunLikeStarsAreYellowDwarfs() {
		assertEquals("2017", StarFacts.lightLeft(8.6F, 2026).args()[0]);
		assertEquals("realnightsky.fact.light_around", StarFacts.lightLeft(498.0F, 2026).key());
		assertEquals("1530", StarFacts.lightLeft(498.0F, 2026).args()[0]);
		StarDescriber.Card sirius = StarDescriber.describe(catalog, byHip(32349), names, 2026);
		assertEquals("realnightsky.fact.sky_brightest", sirius.computedFact().get(0).key());
		StarDescriber.Card rigil = StarDescriber.describe(catalog, byHip(71683), names, 2026);
		assertEquals("Alpha¹ Centauri", rigil.subtitle().literal());
		assertEquals("realnightsky.star.color.yellow", ((Text) rigil.type().args()[0]).key());
		assertEquals("realnightsky.star.size.dwarf", ((Text) rigil.type().args()[1]).key());
	}

	@Test
	void catalogMistakesAreFixedByColor() {
		// HYG lists Capella as M1 and Dubhe as F7V; their colors say yellow giant and orange giant.
		StarDescriber.Card capella = StarDescriber.describe(catalog, byHip(24608), names, 2026);
		assertEquals("realnightsky.star.color.yellow", ((Text) capella.type().args()[0]).key());
		assertEquals("realnightsky.star.size.giant", ((Text) capella.type().args()[1]).key());
		StarDescriber.Card dubhe = StarDescriber.describe(catalog, byHip(54061), names, 2026);
		assertEquals("realnightsky.star.color.orange", ((Text) dubhe.type().args()[0]).key());
		assertEquals("realnightsky.star.size.giant", ((Text) dubhe.type().args()[1]).key());
		// Mira really is red: its color swings with its brightness, so it keeps its class.
		StarDescriber.Card mira = StarDescriber.describe(catalog, byHip(10826), names, 2026);
		assertEquals("realnightsky.star.color.red", ((Text) mira.type().args()[0]).key());
	}

	@Test
	void unnamedSpyglassStar() {
		int i = byHip(22099); // mag 8.2, K0, 886 ly, no name
		StarDescriber.Card card = StarDescriber.describe(catalog, i, names, 2026);
		assertEquals("HIP 22099", card.name().literal());
		assertEquals("HD 30172", card.subtitle().literal());
		assertEquals(StarDescriber.Fame.CATALOG, card.fame());
		assertFalse(card.named());
		assertEquals("realnightsky.card.magnitude_hint.spyglass", card.magnitudeHint().key());
		assertNotNull(card.distance());
		assertTrue(card.icon().startsWith("star_orange"));
	}

	@Test
	void formatting() {
		assertEquals("4.4", StarDescriber.formatDistance(4.37F));
		assertEquals("498", StarDescriber.formatDistance(497.9F));
		assertEquals("1,344", StarDescriber.formatDistance(1344.2F));
		assertEquals("12,400", StarDescriber.formatDistance(12_420F));
		assertEquals("1.8", StarDescriber.formatTimes(1.83F));
		assertEquals("34", StarDescriber.formatTimes(34.4F));
		assertEquals("13,000", StarDescriber.formatTimes(13_415F));
		assertEquals("brightest", StarDescriber.brightnessWord(0.45F));
		assertEquals("faint", StarDescriber.brightnessWord(6.0F));
		assertEquals("spyglass", StarDescriber.brightnessWord(8.2F));
	}

	@Test
	void giantsAreGuessedFromLuminosityWhenTheClassIsMissing() {
		assertEquals("orange", StarDescriber.colorWord('K', Float.NaN));
		assertEquals("blue_white", StarDescriber.colorWord((char) 0, -0.1F));
		assertEquals("star_orange_giant", StarDescriber.icon('K', "orange", 4, false));
		assertEquals("star_white_variable", StarDescriber.icon('A', "white", 6, true));
	}
}
