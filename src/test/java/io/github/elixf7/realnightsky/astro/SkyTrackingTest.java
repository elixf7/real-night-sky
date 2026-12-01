package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SkyTrackingTest {
	private static final double LATITUDE = Math.toRadians(40.0);
	private static final double JD = 2461000.5;

	/** A view a little off a star keeps the same spot on the sky as the sky turns: it stays that far from the star. */
	@Test
	void viewTurnsWithTheSky() {
		Mat3 before = SkyOrientation.equatorialToWorld(JD, 1.0, LATITUDE);
		Mat3 after = SkyOrientation.equatorialToWorld(JD, 1.2, LATITUDE); // ~46 minutes of sky turning
		double[] starEq = SkyTracking.unit(new double[] {0.3, 0.8, 0.5});
		double[] starBefore = before.apply(starEq[0], starEq[1], starEq[2]);
		double[] starAfter = after.apply(starEq[0], starEq[1], starEq[2]);
		double[] spotEq = SkyTracking.unit(new double[] {0.31, 0.79, 0.52});
		double[] view = before.apply(spotEq[0], spotEq[1], spotEq[2]);

		double[] tracked = SkyTracking.track(view, before, after, starBefore, starAfter);

		double[] expected = after.apply(spotEq[0], spotEq[1], spotEq[2]);
		for (int i = 0; i < 3; i++) {
			assertEquals(expected[i], tracked[i], 1e-9);
		}
	}

	/** An object drifting against the stars (a planet) carries the view with it. */
	@Test
	void viewFollowsTheObjectsOwnDrift() {
		Mat3 sky = SkyOrientation.equatorialToWorld(JD, 1.0, LATITUDE);
		double[] from = SkyTracking.unit(new double[] {0.0, 0.6, 0.8});
		double[] to = SkyTracking.unit(new double[] {0.01, 0.6, 0.8});

		double[] tracked = SkyTracking.track(from, sky, sky, from, to);

		for (int i = 0; i < 3; i++) {
			assertEquals(to[i], tracked[i], 1e-9);
		}
	}
}
