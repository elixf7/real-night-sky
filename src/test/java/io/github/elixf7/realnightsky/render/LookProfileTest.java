package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.config.SkyLook;
import org.junit.jupiter.api.Test;

/**
 * Phase 11: the Complementary look is frozen (playtest, 2026-11-28). These numbers are the constants the renderer used
 * before sky looks existed: BRIGHTNESS_BOOST 1.25, PLANET_BRIGHTNESS 1.4, and a plain square root on every level.
 */
class LookProfileTest {
	@Test
	void complementaryKeepsTheOldConstants() {
		LookProfile p = LookProfile.COMPLEMENTARY;
		assertTrue(p.sqrtColors());
		assertEquals(1.25F, p.starLevel());
		assertEquals(1.4F, p.planetBoost());
		assertEquals(1.0F, p.faintLift());
		assertEquals(1.0F, p.glowGain());
		assertEquals(1.0F, p.dustGain());
		assertEquals(1.0F, p.deepSkyGain());
		assertEquals(1.0F, p.artGain());
		assertEquals(1.0F, p.lineGain());
		assertFalse(p.horizonFade());
	}

	@Test
	void complementaryEncodesExactlyAsBefore() {
		for (float level = 0.0F; level <= 2.0F; level += 0.01F) {
			assertEquals((float) Math.sqrt(level), LookProfile.COMPLEMENTARY.encode(level), "level " + level);
		}
	}

	@Test
	void withoutTheSquareRootLevelsPassThrough() {
		LookProfile plain = LookProfile.COMPLEMENTARY.withSqrtColors(false);
		assertFalse(plain.sqrtColors());
		for (float level = 0.0F; level <= 2.0F; level += 0.01F) {
			assertEquals(level, plain.encode(level));
		}
		assertSame(LookProfile.COMPLEMENTARY, LookProfile.COMPLEMENTARY.withSqrtColors(true));
	}

	@Test
	void liftRaisesFaintLevelsOnly() {
		LookProfile lifted = new LookProfile(false, 1.0F, 1.0F, 0.5F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, false);
		assertEquals(0.0F, lifted.encode(0.0F));
		assertEquals(0.5F, lifted.encode(0.25F), 1.0e-6F);
		assertEquals(1.0F, lifted.encode(1.0F));
		assertEquals(1.5F, lifted.encode(1.5F));
		for (float level = 0.01F; level < 1.0F; level += 0.01F) {
			assertTrue(lifted.encode(level) > level && lifted.encode(level) < 1.0F);
		}
	}

	/** Candidate C (playtest, 2026-11-29): softer stars, a brighter Milky Way, our own horizon fade. */
	@Test
	void vanillaIsCandidateC() {
		LookProfile p = LookProfile.VANILLA;
		assertFalse(p.sqrtColors());
		assertEquals(0.9F, p.starLevel());
		assertEquals(1.5F, p.glowGain());
		assertEquals(1.2F, p.dustGain());
		assertEquals(1.3F, p.deepSkyGain());
		assertTrue(p.horizonFade());
		assertTrue(p.encode(p.starLevel()) < 1.0F, "the brightest stars stay below pure white");
	}

	@Test
	void everyLookHasAProfile() {
		assertSame(LookProfile.VANILLA, LookProfile.of(SkyLook.VANILLA));
		assertSame(LookProfile.COMPLEMENTARY, LookProfile.of(SkyLook.COMPLEMENTARY));
		assertSame(LookProfile.OTHER_SHADERS, LookProfile.of(SkyLook.OTHER_SHADERS));
		assertFalse(LookProfile.VANILLA.sqrtColors());
	}
}
