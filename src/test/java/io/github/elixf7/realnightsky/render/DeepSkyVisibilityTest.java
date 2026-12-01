package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DeepSkyVisibilityTest {
	private static final float ANDROMEDA = 190.0F;
	private static final float ORION = 85.0F;
	private static final float SMC = 320.0F;
	private static final float LMC = 646.0F;

	@Test
	void faintOnTheGroundBrighterUpHigh() {
		for (float size : new float[] {ORION, ANDROMEDA, SMC, LMC}) {
			assertTrue(DeepSkyVisibility.level(size, 1.0F, false) > 3.0F * DeepSkyVisibility.level(size, 0.0F, false), "size " + size);
		}
		assertTrue(DeepSkyVisibility.level(ANDROMEDA, 0.0F, false) < 0.5F, "Andromeda is faint from the ground");
		assertTrue(DeepSkyVisibility.level(ANDROMEDA, 1.0F, false) > 1.0F, "and bright from a mountaintop");
	}

	@Test
	void bigGlowsNeedADarkSky() {
		float lmc = DeepSkyVisibility.twilightMagnitude(0.9F, LMC, 550.0F, 0.0F);
		float smc = DeepSkyVisibility.twilightMagnitude(2.7F, SMC, 185.0F, 0.0F);
		float andromeda = DeepSkyVisibility.twilightMagnitude(3.4F, ANDROMEDA, 60.0F, 0.0F);
		float pleiades = DeepSkyVisibility.twilightMagnitude(1.6F, 110.0F, 110.0F, 0.0F);
		assertEquals(6.5F, lmc, 0.05F, "the LMC is among the last things out");
		assertEquals(6.4F, smc, 0.1F);
		assertTrue(andromeda > 5.0F && andromeda < 5.6F, "Andromeda " + andromeda);
		assertTrue(pleiades < andromeda, "the Pleiades come out before Andromeda");
		// Gone at dawn well before sunrise: sun at -5° (Minecraft's sky is already blue) hides both clouds.
		float dawn = StarVisibility.duskLimit(-5.0F);
		assertEquals(0.0F, StarVisibility.duskVisibility(lmc, dawn), 1e-6F);
		assertEquals(0.0F, StarVisibility.duskVisibility(smc, dawn), 1e-6F);
		// Fully in once the sky is fully dark.
		assertEquals(1.0F, StarVisibility.duskVisibility(lmc, StarVisibility.duskLimit(-12.0F)), 1e-6F);
	}

	@Test
	void spyglassDoesNotBrightenAGlow() {
		float naked = DeepSkyVisibility.twilightMagnitude(0.9F, LMC, 550.0F, 0.0F);
		float scoped = DeepSkyVisibility.twilightMagnitude(0.9F, LMC, 550.0F, 5.0F);
		assertEquals(naked, scoped, 1e-6F, "surface brightness sets the LMC's twilight, scoped or not");
		// A small bright object still gets the gain, like a star.
		assertTrue(DeepSkyVisibility.twilightMagnitude(5.3F, 36.0F, 36.0F, 3.0F) < 5.3F, "Omega Centauri through the scope");
	}

	@Test
	void magellanicCloudsStayDimmer() {
		assertTrue(DeepSkyVisibility.level(LMC, 0.0F, false) < 0.4F * DeepSkyVisibility.level(ANDROMEDA, 0.0F, false));
		assertTrue(DeepSkyVisibility.level(LMC, 1.0F, false) < 0.4F * DeepSkyVisibility.level(ANDROMEDA, 1.0F, false));
		assertTrue(DeepSkyVisibility.level(SMC, 1.0F, false) < DeepSkyVisibility.level(ANDROMEDA, 1.0F, false));
		assertEquals(DeepSkyVisibility.level(ORION, 0.5F, false), DeepSkyVisibility.level(ANDROMEDA, 0.5F, false), 1e-6F,
			"objects up to Andromeda's size count as small");
	}

	@Test
	void spyglassFollowsHeightToo() {
		assertEquals(1.0F, DeepSkyVisibility.level(ORION, 1.0F, true), 1e-6F, "full level from a mountaintop");
		assertTrue(DeepSkyVisibility.level(ORION, 0.0F, true) < 0.5F, "dimmer from the ground");
		assertTrue(DeepSkyVisibility.level(LMC, 1.0F, true) < 0.7F, "the biggest stay dimmer");
		// Raising the spyglass on the ground brightens a picture, but no longer by a huge jump.
		float naked = DeepSkyVisibility.level(ANDROMEDA, 0.0F, false);
		float scoped = DeepSkyVisibility.level(ANDROMEDA, 0.0F, true);
		assertTrue(scoped > naked && scoped < 1.5F * naked);
	}

	@Test
	void milkyWayDimmerOnTheGroundBrighterUpHigh() {
		assertTrue(DeepSkyVisibility.milkyWay(0.0F) < 0.5F, "dim from the ground (bright overhead in the south)");
		assertTrue(DeepSkyVisibility.milkyWay(1.0F) <= 1.0F);
		assertTrue(DeepSkyVisibility.milkyWay(1.0F) > 2.0F * DeepSkyVisibility.milkyWay(0.0F), "clearly better from a peak");
		assertTrue(DeepSkyVisibility.dustShare(0.0F) < 0.4F && DeepSkyVisibility.dustLevel(0.0F) < 0.5F, "thin, dim dust from the ground");
		assertTrue(DeepSkyVisibility.dustShare(1.0F) > 2.0F * DeepSkyVisibility.dustShare(0.0F), "more dust from a peak");
		assertTrue(DeepSkyVisibility.dustLevel(1.0F) < 1.0F, "but held back, so the glow carries the band");
		assertTrue(DeepSkyVisibility.glowBoost(1.0F) > DeepSkyVisibility.glowBoost(0.0F));
		assertEquals(1.0F, DeepSkyVisibility.glowBoost(0.0F), 1e-6F, "the ground view barely changes");
	}

	@Test
	void faintGlowsDimByTheirSurfaceBrightness() {
		assertEquals(1.0F, DeepSkyVisibility.faintness(3.4F, 190, 60), 1e-6F, "Andromeda keeps its brightness");
		assertEquals(1.0F, DeepSkyVisibility.faintness(4.0F, 85, 60), 1e-6F, "the Orion Nebula too");
		float ic1613 = DeepSkyVisibility.faintness(9.2F, 16, 15);
		assertTrue(ic1613 < 0.85F && ic1613 > 0.5F, "a big, faint dwarf galaxy is held back, got " + ic1613);
		assertEquals(DeepSkyVisibility.FAINT_FLOOR, DeepSkyVisibility.faintness(12.0F, 30, 30), 1e-6F, "never below the floor");
	}

	/**
	 * Phase 16 brightness check (plan F17): the big, faint new objects are barely there from the ground through the
	 * spyglass and readable from a peak, and none outshines Andromeda or the Orion Nebula.
	 */
	@Test
	void bigFaintPhase16ObjectsStayHonest() throws java.io.IOException {
		io.github.elixf7.realnightsky.data.DeepSkyCatalog catalog = io.github.elixf7.realnightsky.data.DeepSkyCatalog.loadBundled();
		float andromedaPeak = shown(catalog.byId("m31"), 1.0F, true), orionPeak = shown(catalog.byId("m42"), 1.0F, true);
		for (String id : new String[] {"c20", "c33", "c34", "c63", "c5", "c51", "c57", "ngc1499", "c49", "ic434"}) {
			io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e = catalog.byId(id);
			float ground = shown(e, 0.0F, true), peak = shown(e, 1.0F, true);
			System.out.printf("%-8s ground %.2f  peak %.2f  naked ground %.2f%n", id, ground, peak, shown(e, 0.0F, false));
			assertTrue(ground <= 0.45F, id + " should be barely there from the ground, got " + ground);
			assertTrue(peak >= 0.3F, id + " should be readable from a peak, got " + peak);
			assertTrue(peak <= Math.max(andromedaPeak, orionPeak), id + " outshines Andromeda and Orion");
		}
		// The North America Nebula is a naked-eye glow, but fainter than Andromeda from the same place.
		io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry na = catalog.byId("c20");
		assertTrue(shown(na, 0.0F, false) < 0.7F * shown(catalog.byId("m31"), 0.0F, false), "North America vs Andromeda, naked eye");
		assertTrue(shown(na, 1.0F, true) < 0.75F * andromedaPeak, "North America vs Andromeda through the spyglass");
	}

	/** Picture level for an object (the renderer's level × faintness). */
	private static float shown(io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e, float height, boolean scoped) {
		return DeepSkyVisibility.level(e.major(), height, scoped) * DeepSkyVisibility.faintness(e.magnitude(), e.major(), e.minor())
			* (e.redGlow() ? DeepSkyVisibility.RED_GLOW : 1.0F);
	}
}
