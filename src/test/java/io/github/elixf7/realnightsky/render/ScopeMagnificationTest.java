package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ScopeMagnificationTest {
	@Test
	void zoomIsTheFovRatioAndNeverBelowOne() {
		assertEquals(10.0F, ScopeMagnification.zoom(70.0F, 7.0F), 1e-4F);
		assertEquals(40.0F, ScopeMagnification.zoom(70.0F, 1.75F), 1e-3F);
		assertEquals(1.0F, ScopeMagnification.zoom(70.0F, 80.5F), "sprinting widens the FOV: no zoom");
	}

	@Test
	void starsGrowByTheSettingAtTheSpyglassAndGentlyBeyond() {
		assertEquals(1.0F, ScopeMagnification.sizeFactor(1.0F, 2.5F));
		assertEquals(2.5F, ScopeMagnification.sizeFactor(10.0F, 2.5F), 1e-4F);
		float at40 = ScopeMagnification.sizeFactor(40.0F, 2.5F);
		assertTrue(at40 > 4.0F && at40 < 4.6F, "about 4.35x at 40x, got " + at40);
		assertEquals(1.0F, ScopeMagnification.sizeFactor(10.0F, 1.0F), "100% = no growth");
	}

	@Test
	void starsStopGrowingAbove40x() {
		float at40 = ScopeMagnification.sizeFactor(40.0F, 2.5F);
		assertEquals(at40, ScopeMagnification.sizeFactor(60.0F, 2.5F));
		assertEquals(at40, ScopeMagnification.sizeFactor(80.0F, 2.5F));
	}

	@Test
	void scopeLevelAndGain() {
		assertEquals(0.0F, ScopeMagnification.scopeLevel(1.2F));
		assertEquals(1.0F, ScopeMagnification.scopeLevel(10.0F));
		assertEquals(ScopeMagnification.GAIN_MAGNITUDES, ScopeMagnification.gain(10.0F));
		float half = ScopeMagnification.scopeLevel(4.75F);
		assertTrue(half > 0.4F && half < 0.6F);
	}

	@Test
	void gainBrightensFaintStarsOnly() {
		assertEquals(1.0F, SkyMesh.gainFactor(1.0F, 2.5F), 1e-4F, "bright stars are already at full intensity");
		assertTrue(SkyMesh.gainFactor(5.0F, 2.5F) > 1.5F, "a mag 5 star looks like a mag 2.5 one");
	}
}
