package io.github.elixf7.realnightsky.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LatitudeAnchorTest {
	@Test
	void theChosenLatitudeIsTheSkyWhereItWasChosen() {
		RealNightSkyConfig config = new RealNightSkyConfig();
		config.setLatitudeHere("Home", 40.0, 3_000.0);
		assertEquals(40.0, config.latitudeAt("Home", 3_000.0), 1e-9, "a base far from Z = 0 gets the sky that was asked for");
		assertEquals(58.0, config.latitudeAt("Home", 2_000.0), 1e-9, "1,000 blocks north of the base");
		assertEquals(22.0, config.latitudeAt("Home", 4_000.0), 1e-9, "1,000 blocks south of the base");
	}

	@Test
	void choosingAgainMovesTheSkyHere() {
		RealNightSkyConfig config = new RealNightSkyConfig();
		config.setLatitudeHere("Home", 40.0, 3_000.0);
		config.setLatitudeHere("Home", -34.0, 3_500.0);
		assertEquals(-34.0, config.latitudeAt("Home", 3_500.0), 1e-9);
	}

	@Test
	void eachWorldKeepsItsOwnSkyAndNewWorldsStartAtTheEquator() {
		RealNightSkyConfig config = new RealNightSkyConfig();
		config.setLatitudeHere("Home", 40.0, 3_000.0);
		assertEquals(0.0, config.latitudeAt("Other", 0.0), 1e-9, "a world never set: the equator at Z = 0");
		assertEquals(90.0, config.latitudeAt("Other", -5_000.0), 1e-9, "north pole 5,000 blocks north");
		assertEquals(-90.0, config.latitudeAt("Other", 5_000.0), 1e-9, "south pole 5,000 blocks south");
		assertEquals(40.0, config.latitudeAt("Home", 3_000.0), 1e-9);
		RealNightSkyConfig reloaded = new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(config), RealNightSkyConfig.class);
		assertEquals(40.0, reloaded.latitudeAt("Home", 3_000.0), 1e-9, "survives saving and loading");
	}

	@Test
	void withTravelOffItIsTheSameEverywhere() {
		RealNightSkyConfig config = new RealNightSkyConfig();
		config.latitudeFromPosition = false;
		config.setLatitudeHere("Home", 40.0, 3_000.0);
		assertEquals(40.0, config.latitudeAt("Home", -9_000.0), 1e-9);
	}
}
