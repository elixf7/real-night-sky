package io.github.elixf7.realnightsky.render;

import static io.github.elixf7.realnightsky.config.ConstellationStyle.ART;
import static io.github.elixf7.realnightsky.config.ConstellationStyle.LINES;
import static io.github.elixf7.realnightsky.config.ConstellationStyle.LINES_AND_ART;
import static io.github.elixf7.realnightsky.config.ConstellationStyle.OFF;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConstellationVisibilityTest {
	@Test
	void showsWhileHoldingButNotInTheScope() {
		assertFalse(ConstellationVisibility.wanted(LINES_AND_ART, false, false, false, false), "empty hands");
		assertTrue(ConstellationVisibility.wanted(LINES_AND_ART, true, false, false, false), "holding");
		assertFalse(ConstellationVisibility.wanted(LINES_AND_ART, true, true, false, false), "looking through it");
		assertTrue(ConstellationVisibility.wanted(LINES_AND_ART, true, true, false, true), "in-scope setting on");
		assertTrue(ConstellationVisibility.wanted(LINES, false, false, true, false), "without-spyglass setting on");
		assertFalse(ConstellationVisibility.wanted(ART, true, true, true, false), "the scope view has its own switch");
	}

	@Test
	void offMeansOff() {
		for (boolean holding : new boolean[] {false, true}) {
			for (boolean scoping : new boolean[] {false, true}) {
				for (boolean anywhere : new boolean[] {false, true}) {
					assertFalse(ConstellationVisibility.wanted(OFF, holding, scoping, anywhere, true));
				}
			}
		}
	}

	@Test
	void focusPicksTheNearestAndDoesNotFlicker() {
		double radius = Math.toRadians(12);
		double margin = Math.toRadians(2);
		double[] angles = {Math.toRadians(5), Math.toRadians(6), Double.POSITIVE_INFINITY};
		assertEquals(0, ConstellationVisibility.focus(-1, angles, radius, margin));
		assertEquals(1, ConstellationVisibility.focus(1, angles, radius, margin), "keeps the current one when only 1° farther");
		angles[1] = Math.toRadians(8);
		assertEquals(0, ConstellationVisibility.focus(1, angles, radius, margin), "switches when 3° farther");
		assertEquals(-1, ConstellationVisibility.focus(-1, new double[] {Math.toRadians(13)}, radius, margin));
		assertEquals(0, ConstellationVisibility.focus(0, new double[] {Math.toRadians(13)}, radius, margin), "lingers just past the edge");
		assertEquals(-1, ConstellationVisibility.focus(0, new double[] {Math.toRadians(15)}, radius, margin));
	}

	@Test
	void fadeTakesAboutAThirdOfASecond() {
		float fade = 0;
		for (int frame = 0; frame < 18; frame++) { // 0.3 s at 60 fps
			fade = ConstellationVisibility.approach(fade, true, 1 / 60.0F);
		}
		assertEquals(1.0F, fade, 1e-4);
		fade = ConstellationVisibility.approach(fade, false, 0.15F);
		assertEquals(0.5F, fade, 1e-4);
		assertEquals(0.0F, ConstellationVisibility.approach(fade, false, 10), 0);
	}

	@Test
	void linesComeOutAtDuskAfterTheBrightStars() {
		assertEquals(0.0F, ConstellationVisibility.duskFactor(1.0F), 0);
		assertEquals(0.5F, ConstellationVisibility.duskFactor(3.0F), 1e-6);
		assertEquals(1.0F, ConstellationVisibility.duskFactor(5.0F), 0);
		assertEquals(1.0F, ConstellationVisibility.duskFactor(Float.POSITIVE_INFINITY), 0, "dusk order off");
	}

	@Test
	void artFollowsTheLines() {
		assertEquals(0.0F, ConstellationVisibility.artFactor(1, 0.2F, 0.6F, true), 0, "waits for half the draw-in");
		assertEquals(1.0F, ConstellationVisibility.artFactor(1, 1.0F, 0.6F, true), 1e-6);
		assertEquals(0.5F, ConstellationVisibility.artFactor(1, 0.25F, 0.6F, false), 1e-6, "no lines: starts at once");
		assertEquals(0.4F, ConstellationVisibility.artFactor(0.4F, 5, 0.6F, true), 1e-6, "fades out with the figure");
	}

	@Test
	void highlightHoldsThenFades() {
		assertEquals(1.0F, ConstellationVisibility.highlight(0.0F), 0);
		assertEquals(1.0F, ConstellationVisibility.highlight(1.9F), 0);
		assertEquals(0.5F, ConstellationVisibility.highlight(2.5F), 1e-6);
		assertEquals(0.0F, ConstellationVisibility.highlight(3.0F), 0);
		assertEquals(0.0F, ConstellationVisibility.highlight(-1.0F), 0);
	}
}
