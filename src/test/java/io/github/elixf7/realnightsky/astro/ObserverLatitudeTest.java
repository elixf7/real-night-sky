package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ObserverLatitudeTest {
	@Test
	void theSettingIsTheLatitudeAtZZero() {
		assertEquals(40.0, ObserverLatitude.at(40.0, 0.0, 10_000), 1e-9);
	}

	@Test
	void northIsNegativeZ() {
		assertEquals(58.0, ObserverLatitude.at(40.0, -1_000.0, 10_000), 1e-9, "1,000 blocks north of 40° N");
		assertEquals(22.0, ObserverLatitude.at(40.0, 1_000.0, 10_000), 1e-9, "1,000 blocks south");
		assertEquals(-34.0, ObserverLatitude.at(40.0, 74.0 * 10_000 / 180.0, 10_000), 1e-9, "far enough south for the Southern Cross");
	}

	@Test
	void poleToPoleIsTheWholeSpan() {
		double north = -50.0 * 10_000 / 180.0;
		assertEquals(90.0, ObserverLatitude.at(40.0, north, 10_000), 1e-9);
		assertEquals(-90.0, ObserverLatitude.at(40.0, north + 10_000, 10_000), 1e-9);
		assertEquals(10_000 / 180.0, ObserverLatitude.blocksPerDegree(10_000), 1e-9);
	}

	@Test
	void stopsAtThePoles() {
		assertEquals(90.0, ObserverLatitude.at(40.0, -1e7, 10_000), 1e-9);
		assertEquals(-90.0, ObserverLatitude.at(40.0, 1e7, 10_000), 1e-9);
	}

	@Test
	void sillySpansAreClamped() {
		assertEquals(ObserverLatitude.at(0.0, 100.0, ObserverLatitude.MIN_SPAN), ObserverLatitude.at(0.0, 100.0, 0), 1e-9);
	}
}
