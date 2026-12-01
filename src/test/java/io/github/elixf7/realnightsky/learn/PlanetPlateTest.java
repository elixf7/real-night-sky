package io.github.elixf7.realnightsky.learn;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlanetPlateTest {
	private static final String[] WORLDS = {"mercury", "venus", "mars", "jupiter", "saturn", "uranus", "neptune", "pluto",
		"io", "europa", "ganymede", "callisto", "titan"};

	@Test
	void everyWorldPaintsAnOpaqueDisc() {
		for (String w : WORLDS) {
			int r = PlanetPlate.radius(w);
			Sketch s = PlanetPlate.paint(w, r, 0.3);
			assertEquals(PlanetPlate.size(w, r), s.width, w);
			int c = s.width / 2;
			assertEquals(0xFF, s.get(c, c) >>> 24, w + ": the middle is painted and opaque");
			assertEquals(0, s.get(0, c - r - 1 < 0 ? 0 : 0), w + ": the corner stays empty");
		}
	}

	@Test
	void sameWorldSamePixelsAndLitFromTheUpperLeft() {
		assertArrayEquals(PlanetPlate.paint("jupiter", 30, 0).pixels, PlanetPlate.paint("jupiter", 30, 0).pixels, "deterministic");
		Sketch s = PlanetPlate.paint("uranus", 21, 0);
		int c = s.width / 2;
		int lit = brightness(s.get(c - 12, c - 12)), dark = brightness(s.get(c + 12, c + 12));
		assertTrue(lit > dark, "upper left brighter than lower right: " + lit + " vs " + dark);
	}

	@Test
	void saturnsRingsOpenWithTheTilt() {
		Sketch edgeOn = PlanetPlate.paint("saturn", 24, 0.04);
		Sketch open = PlanetPlate.paint("saturn", 24, 0.45);
		int c = open.width / 2;
		int x = c + (int) (24 * 2.0);
		assertEquals(0, edgeOn.get(x, c + 8), "edge-on rings are a thin line");
		assertNotEquals(0, open.get(x, c + 4) | open.get(x, c - 4) | open.get(x, c), "open rings reach out past the globe");
	}

	private static int brightness(int argb) {
		return ((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF);
	}
}
