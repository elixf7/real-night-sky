package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/** Phase 5 must not change the ground-level night sky: same stars, same brightness. */
class SkyMeshBandsTest {
	@Test
	void bandEdgeSitsAtTheGroundLimit() {
		assertEquals(0, SkyMesh.band(2.8F));
		assertEquals(10, SkyMesh.band(5.5F));
		assertEquals(11, SkyMesh.band(5.51F));
		assertEquals(SkyMesh.BANDS - 1, SkyMesh.band(6.5F));
	}

	@Test
	void groundNightShowsExactlyTheOldStarsAtFullBrightness() throws IOException {
		SkyMesh mesh = new SkyMesh(StarCatalog.loadBundled());
		assertEquals(2733, mesh.groundFaintCount, "faint stars at ground level (Phase 3 log: 2733 static)");
		assertEquals(132, mesh.bright.length);
		float night = StarVisibility.duskLimit(-30.0F);
		for (int band = 0; band < SkyMesh.BANDS; band++) {
			float factor = SkyMesh.bandFactor(band, night, 0.0F, 0.0F);
			int stars = mesh.bandStars(band);
			if (band <= SkyMesh.band(5.5F)) {
				assertEquals(1.0F, factor, 1e-6, "band " + band + " fully shown");
			} else {
				assertEquals(0.0F, factor, 1e-6, "band " + band + " hidden on the ground");
			}
			assertTrue(stars >= 0);
		}
		int shown = 0;
		for (int band = 0; band <= SkyMesh.band(5.5F); band++) {
			shown += mesh.bandStars(band);
		}
		assertEquals(2733, shown, "the shown bands hold exactly the ground-level stars");
	}

	@Test
	void mountaintopShowsTheWholeCatalogBrighter() throws IOException {
		SkyMesh mesh = new SkyMesh(StarCatalog.loadBundled());
		float night = StarVisibility.duskLimit(-30.0F);
		for (int band = 0; band < SkyMesh.BANDS; band++) {
			assertTrue(SkyMesh.bandFactor(band, night, 1.0F, 0.0F) > 1.0F, "band " + band + " visible and boosted");
		}
		assertEquals(8920 - 132, mesh.faint.length);
	}

	/** Phase 11 performance pass: stars are filed by twinkle group, then band, so bands in a row can share a draw. */
	@Test
	void faintStarsAreFiledByGroupThenBand() throws IOException {
		SkyMesh mesh = new SkyMesh(StarCatalog.loadBundled());
		assertEquals(0, mesh.rangeFirst(0, 0));
		assertEquals(mesh.faint.length, mesh.rangeFirst(SkyMesh.TWINKLE_GROUPS - 1, SkyMesh.BANDS));
		for (int g = 0; g < SkyMesh.TWINKLE_GROUPS; g++) {
			for (int band = 0; band < SkyMesh.BANDS; band++) {
				assertTrue(mesh.rangeFirst(g, band) <= mesh.rangeFirst(g, band + 1));
				for (int k = mesh.rangeFirst(g, band); k < mesh.rangeFirst(g, band + 1); k++) {
					assertEquals(band, SkyMesh.band(mesh.catalog.mag[mesh.faint[k]]), "star " + k + " is in the band its range says");
				}
			}
		}
	}

	/** On the ground without a spyglass nothing is baked, so the star buffer holds exactly the numbers it always did. */
	@Test
	void nothingIsBakedOnTheGround() throws IOException {
		SkyMesh mesh = new SkyMesh(StarCatalog.loadBundled());
		float[] bake = new float[SkyMesh.BANDS];
		for (int band = 0; band < SkyMesh.BANDS; band++) {
			bake[band] = SkyMesh.bakedFactor(band, 0.0F, 0.0F);
			assertEquals(1.0F, bake[band], 0.0F, "band " + band);
		}
		assertEquals(1.0F, mesh.bakeScale(bake), 0.0F);
	}

	/**
	 * Baking the mountain boost and the spyglass gain into the buffer must not change what's drawn: a star's baked
	 * brightness times its band's remaining per-draw factor equals its plain brightness times the full band factor,
	 * and no baked brightness passes 1 (a vertex color can't hold more).
	 */
	@Test
	void bakingKeepsEveryStarsBrightness() throws IOException {
		SkyMesh mesh = new SkyMesh(StarCatalog.loadBundled());
		float[] bake = new float[SkyMesh.BANDS];
		for (float dusk : new float[] {StarVisibility.duskLimit(-30.0F), StarVisibility.duskLimit(-6.0F), StarVisibility.duskLimit(-2.0F)}) {
			for (float height : new float[] {0.0F, 0.3F, 1.0F}) {
				for (float gain : new float[] {0.0F, 1.1F, 2.5F}) {
					for (int band = 0; band < SkyMesh.BANDS; band++) {
						bake[band] = SkyMesh.bakedFactor(band, height, gain);
					}
					float scale = mesh.bakeScale(bake);
					for (int i : mesh.faint) {
						float magnitude = mesh.catalog.mag[i];
						int band = SkyMesh.band(magnitude);
						float full = SkyMesh.bandFactor(band, dusk, height, gain);
						float baked = StarStyle.intensityFor(magnitude) * bake[band] / scale;
						assertTrue(baked <= 1.0F + 1e-6F, "baked brightness within a vertex color");
						float perDraw = full / bake[band] * scale;
						assertEquals(StarStyle.intensityFor(magnitude) * full, baked * perDraw, 1e-5F * Math.max(1.0F, full));
					}
				}
			}
		}
	}
}
