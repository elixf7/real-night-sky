package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StarVisibilityTest {
	@Test
	void duskLimitRunsFromBrightestToAll() {
		assertEquals(-1.0F, StarVisibility.duskLimit(10.0F), 1e-6);
		assertEquals(-1.0F, StarVisibility.duskLimit(1.0F), 1e-6);
		assertEquals(7.5F, StarVisibility.duskLimit(-10.0F), 1e-6);
		assertEquals(7.5F, StarVisibility.duskLimit(-40.0F), 1e-6);
		float previous = -10;
		for (float alt = 2; alt >= -12; alt -= 0.5F) {
			float limit = StarVisibility.duskLimit(alt);
			assertTrue(limit >= previous, "dusk limit never falls as the sun sinks");
			previous = limit;
		}
	}

	@Test
	void brightStarsComeOutFirst() {
		float limit = StarVisibility.duskLimit(-3.0F);
		assertTrue(StarVisibility.duskVisibility(-1.44F, limit) > StarVisibility.duskVisibility(2.0F, limit));
		assertEquals(0.0F, StarVisibility.duskVisibility(4.0F, limit), 1e-6, "faint stars still hidden at sun −3°");
	}

	@Test
	void allGroundStarsFullyInBeforeFullDusk() {
		// Every ground-level star (≤ 5.5) is fully in by sun −9°.
		assertEquals(1.0F, StarVisibility.duskVisibility(5.5F, StarVisibility.duskLimit(-9.0F)), 1e-6);
		assertEquals(1.0F, StarVisibility.duskVisibility(6.5F, StarVisibility.duskLimit(-10.0F)), 1e-6);
	}

	@Test
	void heightFactorScalesWithTheSetting() {
		assertEquals(0.0F, StarVisibility.heightFactor(64, 200), 1e-6);
		assertEquals(0.0F, StarVisibility.heightFactor(80, 200), 1e-6);
		assertEquals(1.0F, StarVisibility.heightFactor(200, 200), 1e-6);
		assertEquals(1.0F, StarVisibility.heightFactor(300, 200), 1e-6);
		assertEquals(0.5F, StarVisibility.heightFactor(140, 200), 1e-6, "halfway up the ramp");
		assertEquals(0.5F, StarVisibility.heightFactor(115, 150), 1e-6, "ramp stretches to a lower setting");
	}

	@Test
	void groundLevelIsUnchanged() {
		assertEquals(1.0F, StarVisibility.mountainVisibility(5.5F, 0.0F), 1e-6);
		assertEquals(0.0F, StarVisibility.mountainVisibility(5.51F, 0.0F), 1e-6);
		assertEquals(0.0F, StarVisibility.mountainVisibility(5.75F, 0.0F), 1e-6);
		assertEquals(1.0F, StarVisibility.brightnessBoost(6.0F, 0.0F), 1e-6);
		assertEquals(1.0F, StarVisibility.brightnessBoost(-1.0F, 0.0F), 1e-6);
	}

	@Test
	void mountaintopRevealsAndBrightens() {
		assertEquals(1.0F, StarVisibility.mountainVisibility(6.5F, 1.0F), 1e-6);
		assertTrue(StarVisibility.mountainVisibility(5.75F, 0.5F) > 0.0F);
		assertTrue(StarVisibility.mountainVisibility(6.5F, 0.5F) < StarVisibility.mountainVisibility(5.75F, 0.5F));
		assertEquals(1.15F, StarVisibility.brightnessBoost(1.0F, 1.0F), 1e-6);
		assertEquals(1.40F, StarVisibility.brightnessBoost(6.5F, 1.0F), 1e-6);
	}

	@Test
	void sunAltitudeFromAngle() {
		assertEquals(90.0F, StarVisibility.sunAltitude(0.0F, 0.0F), 1e-4);
		assertEquals(0.0F, StarVisibility.sunAltitude((float) (Math.PI / 2), 0.0F), 1e-4);
		assertEquals(-10.0F, StarVisibility.sunAltitude((float) Math.toRadians(100), 0.0F), 1e-3);
		assertEquals(50.0F, StarVisibility.sunAltitude(0.0F, -40.0F), 1e-3, "tilted pack: noon sun lower");
	}

	/** Phase 11: the Vanilla look's fade toward the horizon. */
	@Test
	void extinctionFadesTowardTheHorizon() {
		assertEquals(1.0F, StarVisibility.extinction(1.0), 1.0e-6F);
		assertEquals(0.80F, StarVisibility.extinction(Math.sin(Math.toRadians(30))), 0.01F);
		assertEquals(0.35F, StarVisibility.extinction(Math.sin(Math.toRadians(10))), 0.01F);
		assertEquals(0.0F, StarVisibility.extinction(0.0));
		assertEquals(0.0F, StarVisibility.extinction(-0.5));
		float previous = 0.0F;
		for (int altitude = 1; altitude <= 90; altitude++) {
			float now = StarVisibility.extinction(Math.sin(Math.toRadians(altitude)));
			assertTrue(now >= previous, "altitude " + altitude);
			previous = now;
		}
	}
}
