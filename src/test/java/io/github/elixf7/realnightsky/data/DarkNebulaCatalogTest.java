package io.github.elixf7.realnightsky.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Phase 16: dark nebula outlines and the "am I looking into it?" test. */
class DarkNebulaCatalogTest {
	private static DarkNebulaCatalog dark;
	private static DeepSkyCatalog deepSky;

	@BeforeAll
	static void load() throws IOException {
		dark = DarkNebulaCatalog.loadBundled();
		deepSky = DeepSkyCatalog.loadBundled();
	}

	private static double[] at(double raDeg, double decDeg) {
		double a = Math.toRadians(raDeg), d = Math.toRadians(decDeg);
		return new double[] {Math.cos(d) * Math.cos(a), Math.cos(d) * Math.sin(a), Math.sin(d)};
	}

	@Test
	void everyOutlineHasACatalogEntry() {
		assertEquals(3, dark.outlines.size());
		for (DarkNebulaCatalog.Outline o : dark.outlines) {
			DeepSkyCatalog.Entry e = deepSky.byId(o.id());
			assertNotNull(e, o.id());
			assertEquals(DeepSkyCatalog.Kind.DARK_NEBULA, e.kind());
			assertTrue(o.contains(e.direction()), o.id() + " doesn't contain its own position");
		}
	}

	@Test
	void coalsackBesideTheSouthernCross() {
		assertEquals("c99", dark.containing(at(193.5, -62.6)).id());
		// Acrux (12h26.6m −63°06′) is just outside the cloud's western edge, as in the real sky.
		assertNull(dark.containing(at(186.65, -63.10)));
		// Mimosa (12h47.7m −59°41′) is north of it.
		assertNull(dark.containing(at(191.93, -59.69)));
	}

	@Test
	void pipeFromStemToBowl() {
		assertEquals("pipe", dark.containing(at(263.3, -26.0)).id()); // the bowl, Barnard 78
		assertEquals("pipe", dark.containing(at(258.4, -27.4)).id()); // the stem near Barnard 59
		assertFalse(dark.byId("pipe").contains(at(247.35, -26.43))); // Antares is well outside
	}
}
