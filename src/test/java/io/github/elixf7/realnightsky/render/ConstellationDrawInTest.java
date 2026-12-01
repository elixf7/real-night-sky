package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;

class ConstellationDrawInTest {
	/** A segment between two made-up stars, placed along the equator at 5° per HIP number. */
	private static String row(int hipA, int hipB) {
		double a = Math.toRadians(hipA * 5);
		double b = Math.toRadians(hipB * 5);
		return "FIG\t" + hipA + "\t" + Math.cos(a) + "\t" + Math.sin(a) + "\t0\t3\t"
			+ hipB + "\t" + Math.cos(b) + "\t" + Math.sin(b) + "\t0\t3\n";
	}

	@Test
	void growsOutwardFromTheSeed() throws IOException {
		// Chain 1-2-3-4, plus a loose piece 8-9.
		ConstellationCatalog catalog = ConstellationCatalog.read(new StringReader(row(1, 2) + row(2, 3) + row(3, 4) + row(8, 9)));
		ConstellationDrawIn drawIn = new ConstellationDrawIn(catalog.segments);
		float total = drawIn.plan(catalog, 0, 2);
		assertEquals(0.0F, drawIn.start[0], 0, "1-2 starts at the seed");
		assertTrue(drawIn.fromB[0], "1-2 grows from star 2");
		assertEquals(0.0F, drawIn.start[1], 0, "2-3 starts at the seed");
		assertFalse(drawIn.fromB[1]);
		assertTrue(drawIn.start[2] > 0, "3-4 waits for 2-3");
		assertEquals(0.0F, drawIn.start[3], 0, "the loose piece starts at once, from its own star");
		assertFalse(drawIn.fromB[3], "from star 8, the one nearer the seed");
		assertEquals(drawIn.start[2] + drawIn.length[2], total, 1e-6);
		assertEquals(0.0F, drawIn.progress(2, 0.0F), 0);
		assertEquals(1.0F, drawIn.progress(2, total), 1e-6);
	}

	@Test
	void orionTakesAboutHalfASecond() throws IOException {
		ConstellationCatalog catalog = ConstellationCatalog.loadBundled();
		int orion = catalog.indexOf("Ori");
		ConstellationDrawIn drawIn = new ConstellationDrawIn(catalog.segments);
		float total = drawIn.plan(catalog, orion, 27989); // from Betelgeuse
		assertTrue(total > 0.4F && total < 1.0F, "total " + total);
		for (int s = catalog.first[orion]; s < catalog.first[orion + 1]; s++) {
			boolean touchesSeed = catalog.ahip[s] == 27989 || catalog.bhip[s] == 27989;
			assertEquals(touchesSeed, drawIn.start[s] == 0.0F, "segment " + s);
		}
	}
}
