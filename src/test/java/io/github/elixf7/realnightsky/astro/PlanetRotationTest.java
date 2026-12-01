package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import java.io.IOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The rotation model against JPL Horizons' sub-observer points (apparent, from Earth's center, TT). */
class PlanetRotationTest {
	private static Planets planets;

	@BeforeAll
	static void load() throws IOException {
		planets = Planets.loadBundled();
	}

	/** JD (TT), Horizons ObsSub-LON (west), ObsSub-LAT (planetodetic), fetched 2026-11-26. */
	private static final double[][] MARS = {
		{2461395.5, 341.794608, 23.070673}, {2461606.5, 191.454037, 26.259387}, {2461817.5, 279.864152, -24.397784},
		{2462028.5, 7.771003, 16.943205}, {2462239.5, 193.274739, 24.179927}, {2462450.5, 333.868529, -3.871945},
		{2462661.5, 49.065445, -4.362862}};
	private static final double[][] JUPITER = {
		{2461395.5, 307.693356, -0.514572}, {2461606.5, 21.499573, -0.620095}, {2461817.5, 86.197044, -2.429366},
		{2462028.5, 151.147381, -2.374247}, {2462239.5, 226.117035, -3.552659}, {2462450.5, 281.722836, -3.350601},
		{2462661.5, 4.936151, -3.692749}};
	private static final double[][] SATURN = {
		{2461395.5, 63.903909, -7.573813}, {2461606.5, 123.032290, -17.476472}, {2461817.5, 202.041396, -15.777142},
		{2462028.5, 268.499160, -22.854186}, {2462239.5, 337.906538, -23.723005}, {2462450.5, 54.243325, -26.517726},
		{2462661.5, 113.153171, -29.360289}};

	@Test
	void centralMeridiansMatchHorizons() {
		// Horizons gives planetodetic latitudes; ours is planetocentric, converted here with each planet's flattening.
		check(Planet.MARS, MARS, 0.00589, 0.1, 0.3);
		check(Planet.JUPITER, JUPITER, 0.06487, 0.1, 0.3);
		check(Planet.SATURN, SATURN, 0.09796, 0.1, 0.3);
	}

	private static void check(Planet planet, double[][] rows, double flattening, double lonTolerance, double latTolerance) {
		for (double[] row : rows) {
			double tt = row[0] - 2451545.0;
			SolarSystem.PlanetView view = SolarSystem.compute(planets, tt).planet(planet);
			PlanetRotation.Orientation o = PlanetRotation.orientation(planet, tt, view.direction(), view.distanceAu());
			double dLon = Math.abs(((o.centralMeridian() - row[1]) % 360 + 540) % 360 - 180);
			double detic = Math.toDegrees(Math.atan(Math.tan(Math.toRadians(o.subEarthLatitude())) / Math.pow(1 - flattening, 2)));
			double dLat = Math.abs(detic - row[2]);
			System.out.printf("%s JD %.1f: CM %.2f vs %.2f, lat %.2f vs %.2f%n", planet, row[0], o.centralMeridian(), row[1],
				detic, row[2]);
			assertTrue(dLon < lonTolerance, planet + " central meridian off by " + dLon + "° at JD " + row[0]);
			assertTrue(dLat < latTolerance, planet + " sub-Earth latitude off by " + dLat + "° at JD " + row[0]);
		}
	}
}
