package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.StarIndex;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class DeepStarLayerTest {
	@Test
	void limitGrowsWithZoom() {
		assertEquals(9.0F, ScopeMagnification.deepLimit(10.0F));
		assertEquals(9.0F, ScopeMagnification.deepLimit(15.0F));
		assertEquals(9.5F, ScopeMagnification.deepLimit(25.0F), 1e-5F);
		assertEquals(10.0F, ScopeMagnification.deepLimit(40.0F), 1e-5F);
		assertEquals(10.25F, ScopeMagnification.deepLimit(60.0F), 1e-5F);
		assertTrue(ScopeMagnification.deepLimit(80.0F) >= 10.5F, "the whole catalog at 80x");
		float previous = 0.0F;
		for (float zoom = 10.0F; zoom <= 90.0F; zoom += 0.5F) {
			float limit = ScopeMagnification.deepLimit(zoom);
			assertTrue(limit >= previous, "never gets brighter as the zoom grows");
			previous = limit;
		}
	}

	@Test
	void bandsFadeInAroundTheLimit() {
		int band875 = (int) ((8.875F - DeepStarLayer.FIRST_MAG) / DeepStarLayer.BAND_WIDTH); // 8.75-9.0
		assertEquals(1.0F, DeepStarLayer.limitFade(band875, 9.0F), 1e-5F, "gap-filling stars to 9.0 show in full at 10x");
		int band1062 = (int) ((10.625F - DeepStarLayer.FIRST_MAG) / DeepStarLayer.BAND_WIDTH);
		assertEquals(0.0F, DeepStarLayer.limitFade(band1062, 10.0F), 1e-5F);
		int band1012 = (int) ((10.125F - DeepStarLayer.FIRST_MAG) / DeepStarLayer.BAND_WIDTH);
		float partial = DeepStarLayer.limitFade(band1012, 10.0F);
		assertTrue(partial > 0.0F && partial < 1.0F, "just past the limit: partly faded in, got " + partial);
		assertTrue(DeepStarLayer.bandMiddle(DeepStarLayer.BANDS - 1) > 10.5F, "the last band covers the catalog's end");
		int band1037 = (int) ((10.375F - DeepStarLayer.FIRST_MAG) / DeepStarLayer.BAND_WIDTH); // 10.25-10.5
		assertEquals(1.0F, DeepStarLayer.limitFade(band1037, ScopeMagnification.deepLimit(80.0F)), 1e-5F, "all of it at 80x");
	}

	@Test
	void deeperStarsAreDimmer() {
		assertEquals(StarStyle.intensityFor(8.0F), StarStyle.deepIntensityFor(8.0F));
		assertEquals(0.30F, StarStyle.deepIntensityFor(9.0F), 1e-5F);
		assertEquals(0.18F, StarStyle.deepIntensityFor(10.5F), 1e-5F);
	}

	@Test
	void collectFindsTheStarsAroundTheView() throws IOException {
		DeepStarCatalog catalog = DeepStarCatalog.loadBundled();
		StarIndex index = new StarIndex(catalog.x, catalog.y, catalog.z, catalog.mag, catalog.count);
		// Toward the Cygnus Milky Way (RA 20h 30m, Dec +40°), 1.8° around: the 80× build radius.
		double ra = Math.toRadians(307.5), dec = Math.toRadians(40.0);
		double[] center = {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
		double radius = Math.toRadians(1.8);
		int end = catalog.countBrighterThan(10.5F);
		int[] found = DeepStarLayer.collect(index, catalog, center, radius, end);
		int expected = 0;
		double cos = Math.cos(radius);
		for (int i = 0; i < end; i++) {
			if (center[0] * catalog.x[i] + center[1] * catalog.y[i] + center[2] * catalog.z[i] >= cos) {
				expected++;
			}
		}
		assertEquals(expected, found.length, "the grid finds exactly the stars a full scan finds");
		assertTrue(found.length > 50, "a rich Milky Way field, got " + found.length);
		for (int k = 1; k < found.length; k++) {
			assertTrue(found[k] > found[k - 1], "brightest first");
		}
	}
}
