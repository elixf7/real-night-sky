package io.github.elixf7.realnightsky.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.astro.SmallBody;
import org.junit.jupiter.api.Test;

/** Phase 17 settings: everything on by default (playtest, 2026-11-27), and each switch hides its own kind only. */
class VisitorSettingsTest {
	@Test
	void defaultsAreAllOn() {
		RealNightSkyConfig defaults = new RealNightSkyConfig();
		assertTrue(defaults.showAsteroids && defaults.showComets && defaults.showSpacecraft && defaults.faintVisitorMarkers);
	}

	@Test
	void eachSwitchHidesItsKind() {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		boolean a = config.showAsteroids, c = config.showComets, s = config.showSpacecraft;
		try {
			config.showAsteroids = true;
			config.showComets = true;
			config.showSpacecraft = false;
			assertFalse(Planetarium.shows(SmallBody.VOYAGER1));
			assertFalse(Planetarium.shows(SmallBody.JWST));
			assertTrue(Planetarium.shows(SmallBody.VESTA) && Planetarium.shows(SmallBody.ENCKE));
			config.showSpacecraft = true;
			config.showComets = false;
			assertFalse(Planetarium.shows(SmallBody.HALLEY));
			assertTrue(Planetarium.shows(SmallBody.CERES) && Planetarium.shows(SmallBody.PIONEER10));
			config.showComets = true;
			config.showAsteroids = false;
			assertFalse(Planetarium.shows(SmallBody.JUNO));
			assertTrue(Planetarium.shows(SmallBody.TEMPEL_TUTTLE));
		} finally {
			config.showAsteroids = a;
			config.showComets = c;
			config.showSpacecraft = s;
		}
	}
}
