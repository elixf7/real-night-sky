package io.github.elixf7.realnightsky.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

/** Phase 11: how Auto picks a look, and that older config files load with the new defaults. */
class SkyLookTest {
	@Test
	void autoFollowsTheShaderPack() {
		assertEquals(SkyLook.VANILLA, SkyLook.AUTO.resolve(false, ""));
		assertEquals(SkyLook.COMPLEMENTARY, SkyLook.AUTO.resolve(true, "ComplementaryReimagined_r5.9.3.zip"));
		assertEquals(SkyLook.COMPLEMENTARY, SkyLook.AUTO.resolve(true, "ComplementaryUnbound_r5.9.3.zip"));
		assertEquals(SkyLook.COMPLEMENTARY, SkyLook.AUTO.resolve(true, "complementaryreimagined_r5.9.3 + EuphoriaPatches_1.9.1"));
		assertEquals(SkyLook.OTHER_SHADERS, SkyLook.AUTO.resolve(true, "BSL_v10.1.8.zip"));
	}

	@Test
	void anUnknownPackNameCountsAsComplementary() {
		assertEquals(SkyLook.COMPLEMENTARY, SkyLook.AUTO.resolve(true, ""));
	}

	@Test
	void aManualChoiceIsKept() {
		for (SkyLook look : new SkyLook[] {SkyLook.VANILLA, SkyLook.COMPLEMENTARY, SkyLook.OTHER_SHADERS}) {
			assertEquals(look, look.resolve(false, ""));
			assertEquals(look, look.resolve(true, "BSL_v10.1.8.zip"));
		}
	}

	@Test
	void olderConfigFilesGetTheNewDefaults() {
		RealNightSkyConfig loaded = new Gson().fromJson("{\"latitude\": 12.5, \"milkyWayBrightness\": 80}", RealNightSkyConfig.class);
		assertEquals(SkyLook.AUTO, loaded.skyLook);
		assertEquals(100, loaded.starBrightness);
		assertEquals(80, loaded.milkyWayBrightness);
	}

	@Test
	void theChoiceSurvivesSaving() {
		RealNightSkyConfig config = new RealNightSkyConfig();
		config.skyLook = SkyLook.VANILLA;
		config.starBrightness = 0;
		RealNightSkyConfig loaded = new Gson().fromJson(new Gson().toJson(config), RealNightSkyConfig.class);
		assertEquals(SkyLook.VANILLA, loaded.skyLook);
		assertEquals(0, loaded.starBrightness);
	}
}
