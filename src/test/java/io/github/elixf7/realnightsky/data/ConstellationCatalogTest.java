package io.github.elixf7.realnightsky.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;

class ConstellationCatalogTest {
	@Test
	void bundledFiguresAreComplete() throws IOException {
		ConstellationCatalog catalog = ConstellationCatalog.loadBundled();
		assertEquals(88, catalog.count());
		assertEquals(695, catalog.segments);
		assertEquals(24, segmentsOf(catalog, "Ori"));
		assertEquals(2, segmentsOf(catalog, "Cru"));
		assertEquals(19, segmentsOf(catalog, "UMa"));
		float faintest = 0;
		for (int s = 0; s < catalog.segments; s++) {
			assertUnit(catalog.ax[s], catalog.ay[s], catalog.az[s]);
			assertUnit(catalog.bx[s], catalog.by[s], catalog.bz[s]);
			faintest = Math.max(faintest, Math.max(catalog.amag[s], catalog.bmag[s]));
		}
		// HIP 33165 (CMa, mag 6.65) and HIP 30665 (Mon, mag 6.6) are past the star catalog's 6.5 cut but still here.
		assertEquals(6.65F, faintest, 1e-3);
		// Orion's first line is the belt, starting at Alnitak (HIP 26727).
		assertEquals(26727, catalog.ahip[catalog.first[catalog.indexOf("Ori")]]);
	}

	@Test
	void rejectsBadRows() {
		String row = "\t1\t1\t0\t0\t1\t2\t0\t1\t0\t2\n";
		assertThrows(IOException.class, () -> ConstellationCatalog.read(new StringReader("Ori\t1\t1\t0\t0\t1\n")));
		assertThrows(IOException.class, () -> ConstellationCatalog.read(new StringReader("Ori" + row + "CMa" + row + "Ori" + row)));
	}

	private static int segmentsOf(ConstellationCatalog catalog, String abbr) {
		int c = catalog.indexOf(abbr);
		assertTrue(c >= 0, abbr + " missing");
		return catalog.first[c + 1] - catalog.first[c];
	}

	private static void assertUnit(float x, float y, float z) {
		assertEquals(1.0, Math.sqrt(x * x + y * y + z * z), 1e-5);
	}
}
