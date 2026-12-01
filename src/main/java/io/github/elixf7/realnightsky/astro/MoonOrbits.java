package io.github.elixf7.realnightsky.astro;

/**
 * Orbits for the moons that Astronomy Engine doesn't have (Phase 15; Titan since Phase 8): JPL's planetary satellite
 * mean elements (ssd.jpl.nasa.gov/sats/elem, epoch 2000-01-01.5 TDB, read 2026-11-26), each as a slowly turning
 * ellipse on its reference plane. No Minecraft imports.
 *
 * Plain idea: JPL publishes each moon's orbit size, shape and tilt, and where it was in 2000, but warns these "mean"
 * values aren't meant for exact positions. Like Titan in Phase 8, each moon's starting angle is therefore fitted to
 * JPL Horizons positions from 2000 to 2050 (the {@code offset} below), then checked against Horizons on other dates in
 * the tests. That keeps every moon within a few percent of its orbit, far closer than a pixel at 80×.
 */
public final class MoonOrbits {
	/**
	 * One moon's mean orbit.
	 *
	 * @param aKm          semi-major axis
	 * @param incDeg       inclination to the reference plane
	 * @param node0        ascending node (degrees, from the reference plane's node on the ICRF equator)
	 * @param nodeYears    nodal precession period (years; the node regresses); 0 = none
	 * @param omega0       argument of periapsis (degrees)
	 * @param apsisYears   apsidal precession period (years; periapsis advances); 0 = none
	 * @param m0           mean anomaly at epoch (degrees)
	 * @param periodDays   orbital period
	 * @param poleRa, poleDec the reference plane's pole (ICRF degrees): a Laplace plane, or the planet's equator
	 * @param offset       fitted to Horizons (degrees added to the mean longitude)
	 */
	public record Orbit(double aKm, double e, double incDeg, double node0, double nodeYears, double omega0, double apsisYears,
		double m0, double periodDays, double poleRa, double poleDec, double offset) {}

	/** Saturn's inner moons: their Laplace planes lie in Saturn's equator (pole RA 40.6°, Dec 83.5°, SAT441). */
	public static final Orbit ENCELADUS = new Orbit(238400, 0.005, 0.0, 0.0, 0, 119.5, 2.916, 57.0, 1.370218, 40.6, 83.5, 5.60);
	public static final Orbit TETHYS = new Orbit(295000, 0.001, 1.1, 273.0, 4.982, 335.3, 0.005, 0.0, 1.887802, 40.6, 83.5, 300.25);
	public static final Orbit DIONE = new Orbit(377700, 0.002, 0.0, 0.0, 0, 116.0, 11.698, 212.0, 2.736916, 40.6, 83.5, 209.10);
	public static final Orbit RHEA = new Orbit(527200, 0.001, 0.3, 133.7, 35.775, 44.3, 33.939, 31.5, 4.517503, 40.6, 83.5, 202.70);
	/** Titan (Phase 8 values and fit, SAT441; Laplace pole RA 36.4°, Dec 84.0°). */
	public static final Orbit TITAN = new Orbit(1221900, 0.029, 0.3, 78.6, 687.370, 78.3, 346.680, 11.7, 15.945448, 36.4, 84.0, 203.1);
	/** Iapetus's Laplace plane is tilted 14.8° from Saturn's equator (pole RA 288.7°, Dec 78.9°). */
	public static final Orbit IAPETUS = new Orbit(3561700, 0.028, 7.6, 86.5, 3130.302, 254.5, 1662.900, 74.8, 79.331002, 288.7, 78.9, 144.55);
	/**
	 * Uranus's moons: nearly circular, in Uranus's equator. Uranus spins backward, so they circle the opposite way around
	 * its IAU north pole (RA 257.311°, Dec −15.175°): the orbit pole is the reverse, RA 77.311°, Dec +15.175°. Taking
	 * JPL's angles on the IAU pole put them on the wrong side (fitting showed it); circular orbits on the reversed pole,
	 * started from Horizons, are within 0.5% of their orbits for 2000–2050.
	 */
	public static final Orbit TITANIA = new Orbit(436298, 0, 0, 0, 0, 0, 0, 0, 8.705869, 77.311, 15.175, 281.6);
	public static final Orbit OBERON = new Orbit(583511, 0, 0, 0, 0, 0, 0, 0, 13.463237, 77.311, 15.175, 352.5);
	/**
	 * Triton: circular and retrograde. Its plane swings around Neptune's pole over centuries, so here it's the plane
	 * measured from Horizons positions for 2024–2036 (pole RA 125.25°, Dec −20.0°), with the period (5.876820 d) and
	 * starting angle fitted too: within 2% of its orbit for 2026–2034 (the period in the mean-element summary we read,
	 * 5.8792 d, was off).
	 */
	public static final Orbit TRITON = new Orbit(354759, 0, 0, 0, 0, 0, 0, 0, 5.876820, 125.25, -20.0, 60.14);

	private MoonOrbits() {}

	/** The moon relative to its planet (AU, ICRF/J2000 equatorial) at {@code tt} days from J2000. */
	public static double[] position(Orbit o, double tt) {
		return position(o, tt, o.offset());
	}

	/** As {@link #position(Orbit, double)} with another fitted offset (for fitting). */
	static double[] position(Orbit o, double tt, double offset) {
		double a = o.aKm() / Planets.KM_PER_AU;
		double e = o.e();
		double inc = Math.toRadians(o.incDeg());
		double years = tt / 365.25;
		double node = Math.toRadians(o.node0() - (o.nodeYears() > 0 ? 360.0 * years / o.nodeYears() : 0)); // nodes regress
		double periapsisLongitude = Math.toRadians(o.node0() + o.omega0() + (o.apsisYears() > 0 ? 360.0 * years / o.apsisYears() : 0));
		double meanLongitude = Math.toRadians(o.node0() + o.omega0() + o.m0() + offset + 360.0 * tt / o.periodDays());
		double meanAnomaly = meanLongitude - periapsisLongitude;
		double ecc = meanAnomaly;
		for (int k = 0; k < 6; k++) {
			ecc = meanAnomaly + e * Math.sin(ecc);
		}
		double xv = a * (Math.cos(ecc) - e);
		double yv = a * Math.sqrt(1 - e * e) * Math.sin(ecc);
		double trueAnomaly = Math.atan2(yv, xv);
		double r = Math.hypot(xv, yv);
		double argument = trueAnomaly + periapsisLongitude - node; // from the node, in the orbit
		// Position in the reference-plane frame (x toward the plane's ascending node on the ICRF equator).
		double lx = r * (Math.cos(node) * Math.cos(argument) - Math.sin(node) * Math.sin(argument) * Math.cos(inc));
		double ly = r * (Math.sin(node) * Math.cos(argument) + Math.cos(node) * Math.sin(argument) * Math.cos(inc));
		double lz = r * Math.sin(argument) * Math.sin(inc);
		// Reference frame axes in ICRF: z = the pole, x = its node on the equator (RA + 90°), y = z × x.
		double ra = Math.toRadians(o.poleRa());
		double dec = Math.toRadians(o.poleDec());
		double[] zAxis = {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
		double[] xAxis = {-Math.sin(ra), Math.cos(ra), 0.0};
		double[] yAxis = PlanetRotation.cross(zAxis, xAxis);
		return new double[] {
			lx * xAxis[0] + ly * yAxis[0] + lz * zAxis[0],
			lx * xAxis[1] + ly * yAxis[1] + lz * zAxis[1],
			lx * xAxis[2] + ly * yAxis[2] + lz * zAxis[2]};
	}
}
