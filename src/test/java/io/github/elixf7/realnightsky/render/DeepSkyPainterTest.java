package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class DeepSkyPainterTest {
	/** North up, east left: how a north-up photo of the object looks. */
	private static DeepSkyPainter.Request upright(DeepSkyCatalog.Entry e, float arcminPerTexel) {
		return new DeepSkyPainter.Request(e.painter(), e.major(), e.minor(), e.positionAngle(), arcminPerTexel, -1, 0, 0, 1, 1, false);
	}

	@Test
	void catalogHasAllMessierObjects() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		assertTrue(catalog.entries.size() > 117); // Phase 16 added Caldwell and OpenNGC to mag 10.5 (DeepSkyCatalogTest)
		for (int m = 1; m <= 110; m++) {
			assertTrue(catalog.messier(m) != null, "M" + m);
		}
		DeepSkyCatalog.Entry andromeda = catalog.byId("m31");
		assertTrue(andromeda.nakedEye());
		assertEquals(41.27, andromeda.decDeg(), 0.01);
		assertEquals(DeepSkyCatalog.Kind.GALAXY, andromeda.kind());
		assertEquals("NGC 224", andromeda.designation());
		long nakedEye = catalog.entries.subList(0, 117).stream().filter(DeepSkyCatalog.Entry::nakedEye).count(); // the Phase 9 objects
		assertEquals(13, nakedEye);
	}

	@Test
	void aWindowIsTheSamePatchOfTheWholePicture() throws IOException {
		DeepSkyCatalog.Entry m31 = DeepSkyCatalog.loadBundled().byId("m31");
		float scale = 2.0F;
		DeepSkyPainter.Picture whole = DeepSkyPainter.paint(upright(m31, scale));
		while (whole.size() % 2 != 0) { // an even size keeps both grids on whole texels
			scale *= 1.01F;
			whole = DeepSkyPainter.paint(upright(m31, scale));
		}
		int window = 64, ox = 18, oy = -10;
		DeepSkyPainter.Picture part = DeepSkyPainter.paint(new DeepSkyPainter.Request(m31.painter(), m31.major(), m31.minor(),
			m31.positionAngle(), scale, -1, 0, 0, 1, 1, false, window, ox, oy));
		assertEquals(window, part.size());
		int shift = whole.size() / 2 - window / 2;
		int differences = 0;
		for (int j = 3; j < window - 3; j++) { // edges skipped: the clean-up pass sees fewer neighbours there
			for (int i = 3; i < window - 3; i++) {
				if (part.pixels()[j * window + i] != whole.pixels()[(j + oy + shift) * whole.size() + (i + ox + shift)]) {
					differences++;
				}
			}
		}
		assertEquals(0, differences, "window texels match the whole picture's");
	}

	@Test
	void paintingIsRepeatableAndStaysInTheRamps() throws IOException {
		DeepSkyCatalog.Entry orion = DeepSkyCatalog.loadBundled().byId("m42");
		DeepSkyPainter.Picture a = DeepSkyPainter.paint(upright(orion, 0.9F));
		DeepSkyPainter.Picture b = DeepSkyPainter.paint(upright(orion, 0.9F));
		assertArrayEquals(a.pixels(), b.pixels());
		// Every opaque texel is a ramp color, a dimmed darkest color (the dithered rim), or a sparkle blend: few colors.
		Set<Integer> colors = new HashSet<>();
		for (int p : a.pixels()) {
			if (p != 0) {
				colors.add(p);
			}
		}
		assertTrue(colors.size() <= 3 * 6 + 3, "flat bands, not a photo: " + colors.size() + " colors");
		assertTrue(colors.size() >= 6, "several bands show");
	}

	@Test
	void hugeObjectsAreCapped() throws IOException {
		DeepSkyCatalog.Entry lmc = DeepSkyCatalog.loadBundled().byId("lmc");
		float scale = DeepSkyPainter.fitScale(lmc.painter(), lmc.major(), lmc.minor(), lmc.positionAngle(), 0.07F);
		DeepSkyPainter.Picture picture = DeepSkyPainter.paint(upright(lmc, scale));
		assertTrue(picture.size() <= DeepSkyPainter.MAX_SIZE);
	}

	@Test
	void tinyObjectsAreBoostedOnlyUntilTheZoomShowsThemWell() {
		// Spyglass scales: 3 px texels at 10× (0.88′ per texel) and at 80× (0.11′ per texel), 1440p.
		float at10 = DeepSkyPainter.drawnRadiusArcmin("m57", 1.4F, 1.0F, 60, 0.876F);
		float at80 = DeepSkyPainter.drawnRadiusArcmin("m57", 1.4F, 1.0F, 60, 0.1095F);
		assertEquals(3.0F, at10, 0.01F, "the Ring is drawn 3× its size at 10×");
		assertTrue(at80 < 1.4F, "and close to its true size at 80× (1.3×: 24 texels minimum), got " + at80);
		assertEquals(1.0F, DeepSkyPainter.drawnRadiusArcmin("m57", 1.4F, 1.0F, 60, 0.05F), 0.01F, "true size once it's 24 texels across");
		float previousTexels = 0;
		for (float scale = 0.9F; scale > 0.1F; scale *= 0.87F) {
			float texels = 2 * DeepSkyPainter.drawnRadiusArcmin("m57", 1.4F, 1.0F, 60, scale) / scale;
			assertTrue(texels >= previousTexels - 1e-3F, "never shrinks on screen as you zoom in");
			previousTexels = texels;
		}
		assertFalse(DeepSkyPainter.draws("none"));
	}

	@Test
	void tiersFollowTheTexelsAcross() {
		assertEquals(DeepSkyPainter.T0, DeepSkyPainter.tier(5));
		assertEquals(DeepSkyPainter.T1, DeepSkyPainter.tier(19));
		assertEquals(DeepSkyPainter.T2, DeepSkyPainter.tier(59));
		assertEquals(DeepSkyPainter.T3, DeepSkyPainter.tier(149));
		assertEquals(DeepSkyPainter.T4, DeepSkyPainter.tier(150));
	}

	@Test
	void clusterStarsAreListedForTheRendererNotPainted() {
		// M13 is 20′: at 80× (0.11′ per texel) about 180 texels across, so every star shows; at 10× only the brightest few.
		String m13 = "king:c=1.53,rc=0.62,rh=1.69,mu=16.59,e=0.11"; // its painter in deep_sky.tsv (Harris values)
		float[] close = DeepSkyPainter.sparkles(m13, 20, 20, 0, 0.1095F);
		float[] far = DeepSkyPainter.sparkles(m13, 20, 20, 0, 0.876F);
		assertTrue(close.length / 5 > 100, "a globular cluster has hundreds of stars to draw as star squares");
		assertTrue(far.length < close.length, "fewer stars while it's small");
		assertTrue(DeepSkyPainter.maxSparkles(m13, 20, 20, 0) >= close.length / 5);
		float[] ring = DeepSkyPainter.sparkles("m57", 1.4F, 1.0F, 60, 0.1095F);
		assertEquals(0, ring.length % 5);
	}

	@Test
	void nothingIsCutOffAtThePicturesEdge() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		for (DeepSkyCatalog.Entry e : catalog.entries) {
			if (!DeepSkyPainter.draws(e.painter())) {
				continue;
			}
			for (float scale : new float[] {0.876F, 0.35F, 0.1095F}) {
				float s = DeepSkyPainter.fitScale(e.painter(), e.major(), e.minor(), e.positionAngle(), scale);
				DeepSkyPainter.Picture p = DeepSkyPainter.paint(upright(e, s));
				int n = p.size();
				for (int k = 0; k < n; k++) {
					int[] border = {k, (n - 1) * n + k, k * n, k * n + n - 1};
					for (int idx : border) {
						assertEquals(0, p.pixels()[idx] >>> 24, e.id() + " is cut off at the edge (scale " + s + ")");
					}
				}
			}
		}
	}

	/** Not a check: writes build/deep_sky_preview.png with the showpieces at spyglass scale, for a look by eye. */
	@Test
	void writePreviewSheet() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		String[] ids = {"m42", "m45", "m31", "m57", "m27", "m13", "m51", "m104", "m1", "m8", "m16", "m17", "m20", "m33", "m64", "m81",
			"m82", "m87", "m97", "m76", "m101", "m11", "m24", "double_cluster", "omega_centauri", "tuc47", "lmc", "smc", "carina_nebula",
			"m3", "m44", "m49", "m102", "m78", "m43"};
		int cell = 260, cols = 7, rows = (ids.length + cols - 1) / cols;
		BufferedImage sheet = new BufferedImage(cols * cell, rows * cell, BufferedImage.TYPE_INT_RGB);
		for (int k = 0; k < ids.length; k++) {
			DeepSkyCatalog.Entry e = catalog.byId(ids[k]);
			// Spyglass scales: 3 px texels at 10× (3.43 px/′) for big objects, at 40× (13.7 px/′) for small ones.
			float radius = DeepSkyPainter.drawnRadiusArcmin(e.painter(), e.major(), e.minor(), e.positionAngle(), 0.22F);
			float pxPerArcmin = radius > 12 ? 3.425F : 13.7F;
			float scale = 3.0F / pxPerArcmin;
			scale = Math.max(scale, 2 * radius / (cell / 3.0F - 4));
			DeepSkyPainter.Picture p = DeepSkyPainter.paint(upright(e, scale));
			int ox = (k % cols) * cell + cell / 2, oy = (k / cols) * cell + cell / 2;
			for (int j = 0; j < p.size(); j++) {
				for (int i = 0; i < p.size(); i++) {
					int argb = p.pixels()[j * p.size() + i];
					for (int dy = 0; dy < 3; dy++) {
						for (int dx = 0; dx < 3; dx++) {
							int x = ox + (i - p.size() / 2) * 3 + dx, y = oy - (j - p.size() / 2) * 3 - dy;
							if (x >= (k % cols) * cell && y >= (k / cols) * cell && x < (k % cols + 1) * cell && y < (k / cols + 1) * cell) {
								sheet.setRGB(x, y, (argb & 0xFFFFFF) | 0x04050C);
							}
						}
					}
				}
			}
		}
		new File("build").mkdirs();
		ImageIO.write(sheet, "png", new File("build/deep_sky_preview.png"));
	}
}
