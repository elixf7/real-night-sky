package io.github.elixf7.realnightsky.hud;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.learn.Sketch;
import org.junit.jupiter.api.Test;

class AtlasPlatesTest {
	@Test
	void pleiadesPlateShowsItsStars() throws Exception {
		StarCatalog stars = StarCatalog.loadBundled();
		DeepSkyCatalog deepSky = DeepSkyCatalog.loadBundled();
		DeepSkyCatalog.Entry m45 = deepSky.byId("m45");
		Sketch empty = AtlasPlates.background(126, 142, 1);
		Sketch withStars = AtlasPlates.background(126, 142, 1);
		AtlasPlates.catalogStars(withStars, m45.direction(), 1.5F, stars);
		int changed = 0, bright = 0;
		for (int i = 0; i < empty.pixels.length; i++) {
			if (empty.pixels[i] != withStars.pixels[i]) {
				changed++;
			}
			int p = withStars.pixels[i];
			if (((p >> 16) & 0xFF) + ((p >> 8) & 0xFF) + (p & 0xFF) > 500) {
				bright++;
			}
		}
		assertTrue(bright >= 6, "the Seven Sisters are bright squares: " + bright);
		// The whole plate: the painted glow must not hide the stars.
		Sketch plate = AtlasPlates.deepSky(m45, 126, 142, stars);
		int white = 0;
		for (int p : plate.pixels) {
			if (((p >> 16) & 0xFF) > 220 && ((p >> 8) & 0xFF) > 220 && (p & 0xFF) > 220) {
				white++;
			}
		}
		assertTrue(white >= 10, "bright star pixels on the Pleiades plate: " + white);
	}
}
