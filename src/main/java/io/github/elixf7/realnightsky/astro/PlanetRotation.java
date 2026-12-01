package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;

/**
 * How each planet is turned (Phase 15): where its north pole points and which longitude faces us, from the IAU
 * WGCCRE 2015 rotation model (Archinal et al. 2018; values as in NAIF's pck00011.tpc). No Minecraft imports.
 *
 * Plain idea: a planet's spin is a pole direction plus an angle W that grows steadily with time (W = W0 + Ẇ·d). W is
 * where the planet's zero-longitude line sits, measured along its equator from where that equator crosses Earth's.
 * From that we build three axes fixed to the planet's surface; looking at them from Earth tells which longitude is in
 * the middle of the disc (the "central meridian") and how far its pole tips toward us. Light takes minutes to hours to
 * reach us (Jupiter turns ~27° in that time), so we use the planet as it was when the light left it.
 */
public final class PlanetRotation {
	/**
	 * IAU rotation elements: pole RA/Dec (degrees, plus a rate per Julian century) and W0, Ẇ (degrees, degrees per day).
	 * Small periodic (nutation) terms are left out, except Mars's slow ones (see {@link #orientation}).
	 */
	public record Elements(double ra0, double raRate, double dec0, double decRate, double w0, double wRate) {}

	/** Mercury and Venus: IAU values (Mercury 329.5988 + 6.1385108 d; Venus turns backward). */
	private static final Elements MERCURY = new Elements(281.0103, -0.0328, 61.4155, -0.0049, 329.5988, 6.1385108);
	private static final Elements VENUS = new Elements(272.76, 0, 67.16, 0, 160.20, -1.4813688);
	/** From NAIF pck00011.tpc (verified 2026-11-26): BODY499, 599 (System III), 699, 799, 899. */
	private static final Elements MARS = new Elements(317.269202, -0.10927547, 54.432516, -0.05827105, 176.049863, 350.891982443297);
	private static final Elements JUPITER = new Elements(268.056595, -0.006499, 64.495303, 0.002413, 284.95, 870.5360000);
	private static final Elements SATURN = new Elements(40.589, -0.036, 83.537, -0.004, 38.90, 810.7939024);
	private static final Elements URANUS = new Elements(257.311, 0, -15.175, 0, 203.81, -501.1600928);
	private static final Elements NEPTUNE = new Elements(299.36, 0, 43.46, 0, 249.978, 541.1397757);

	/** Light time per AU, in days. */
	private static final double LIGHT_DAYS_PER_AU = 0.0057755183;

	/**
	 * A planet's surface axes at one moment (unit vectors, J2000 equatorial): x through longitude 0 on the equator,
	 * y through 90° east, z the north pole. Plus what Earth sees: the sub-Earth latitude (planetocentric, degrees)
	 * and the central meridian (west longitude, degrees 0–360, the convention planetary maps and observers use).
	 */
	public record Orientation(double[] x, double[] y, double[] pole, double subEarthLatitude, double centralMeridian) {}

	private PlanetRotation() {}

	public static Elements elements(Planet planet) {
		return switch (planet) {
			case MERCURY -> MERCURY;
			case VENUS -> VENUS;
			case MARS -> MARS;
			case JUPITER -> JUPITER;
			case SATURN -> SATURN;
			case URANUS -> URANUS;
			case NEPTUNE -> NEPTUNE;
			case PLUTO -> new Elements(132.993, 0, -6.163, 0, 302.695, 56.3625225);
		};
	}

	/**
	 * The planet's orientation as seen from Earth.
	 *
	 * @param ttDays     days from J2000 (TT)
	 * @param toPlanet   unit vector from Earth to the planet (J2000)
	 * @param distanceAu Earth–planet distance, for the light time
	 */
	public static Orientation orientation(Planet planet, double ttDays, double[] toPlanet, double distanceAu) {
		Elements el = elements(planet);
		double d = ttDays - distanceAu * LIGHT_DAYS_PER_AU; // the planet as the light left it
		double t = d / 36525.0;
		double raDeg = el.ra0() + el.raRate() * t, decDeg = el.dec0() + el.decRate() * t;
		double wDeg = el.w0() + el.wRate() * d;
		if (planet == Planet.MARS) {
			// The 2015 model's slow terms (period ~70,000 years, so nearly constant now): 0.42° in RA, 1.59° in Dec and
			// 0.58° in W, the last entries of NAIF's BODY499_NUT_PREC arrays. Without them the sub-Earth latitude is
			// ~1.7° off Horizons.
			double slow = Math.toRadians(0.5042615 * t);
			raDeg += 0.419057 * Math.sin(Math.toRadians(79.398797) + slow);
			decDeg += 1.591274 * Math.cos(Math.toRadians(166.325722) + slow);
			wDeg += 0.584542 * Math.sin(Math.toRadians(95.391654) + slow);
		}
		double ra = Math.toRadians(raDeg);
		double dec = Math.toRadians(decDeg);
		double[] pole = {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
		double[] node = {-Math.sin(ra), Math.cos(ra), 0.0}; // where the planet's equator crosses Earth's, going north
		double[] nodeNinety = cross(pole, node);
		double w = Math.toRadians(wDeg);
		double cw = Math.cos(w), sw = Math.sin(w);
		double[] x = {node[0] * cw + nodeNinety[0] * sw, node[1] * cw + nodeNinety[1] * sw, node[2] * cw + nodeNinety[2] * sw};
		double[] y = cross(pole, x);
		double[] toEarth = {-toPlanet[0], -toPlanet[1], -toPlanet[2]};
		double sz = dot(toEarth, pole);
		double eastLongitude = Math.toDegrees(Math.atan2(dot(toEarth, y), dot(toEarth, x)));
		double westLongitude = ((-eastLongitude) % 360.0 + 360.0) % 360.0;
		return new Orientation(x, y, pole, Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, sz)))), westLongitude);
	}

	/**
	 * Mars's season: its solar longitude Ls (degrees; 0 = northern spring, 90 = northern summer, 270 = northern winter),
	 * the angle of the Sun along Mars's orbit from Mars's own spring equinox.
	 */
	public static double marsSolarLongitude(Planets planets, double ttDays) {
		double[] r = planets.helio(Planets.Body.MARS, ttDays);
		double[] r1 = planets.helio(Planets.Body.MARS, ttDays + 1.0);
		double[] normal = unit(cross(r, new double[] {r1[0] - r[0], r1[1] - r[1], r1[2] - r[2]})); // the orbit's pole
		Elements el = MARS;
		double t = ttDays / 36525.0;
		double slow = Math.toRadians(0.5042615 * t);
		double ra = Math.toRadians(el.ra0() + el.raRate() * t + 0.419057 * Math.sin(Math.toRadians(79.398797) + slow));
		double dec = Math.toRadians(el.dec0() + el.decRate() * t + 1.591274 * Math.cos(Math.toRadians(166.325722) + slow));
		double[] pole = {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
		double[] equinox = unit(cross(pole, normal)); // where the Sun crosses Mars's equator going north
		double[] sun = unit(new double[] {-r[0], -r[1], -r[2]});
		double ls = Math.toDegrees(Math.atan2(dot(normal, cross(equinox, sun)), dot(equinox, sun)));
		return (ls + 360.0) % 360.0;
	}

	static double[] unit(double[] v) {
		double l = Math.sqrt(dot(v, v));
		return new double[] {v[0] / l, v[1] / l, v[2] / l};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}
}
