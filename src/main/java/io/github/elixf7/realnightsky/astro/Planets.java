package io.github.elixf7.realnightsky.astro;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the planets and Jupiter's big moons are, and how bright (Phase 8). No Minecraft imports.
 *
 * Plain idea: each planet's position comes from a sum of a few dozen wave terms (the VSOP87 theory, truncated);
 * add them up for a date and you get where the planet is around the Sun. Subtract where the Earth is, allow for the
 * time light takes to reach us, and you get where it appears in our sky. Jupiter's moons work the same way around
 * Jupiter. Titan, Saturn's big moon, follows a simple ellipse from JPL's mean orbital elements.
 *
 * Ported from Astronomy Engine (MIT, Don Cross), whose own tables are copied into
 * {@code assets/realnightsky/data/astronomy_tables.tsv} by tools/DumpAstronomyTables.java. Unit tests compare every
 * function here with the library itself. All vectors are equatorial J2000 (the star catalog's frame), in AU.
 * Times are "TT days": days since 2000-01-01 12:00 Terrestrial Time.
 */
public final class Planets {
	public static final String RESOURCE = "/assets/realnightsky/data/astronomy_tables.tsv";

	/** Bodies in table order. */
	public enum Body {
		MERCURY, VENUS, EARTH, MARS, JUPITER, SATURN, URANUS, NEPTUNE
	}

	/** Speed of light in AU per day. */
	public static final double C_AUDAY = 173.1446326846693;
	public static final double KM_PER_AU = 1.4959787069098932e8;
	private static final double PI2 = 2.0 * Math.PI;
	private static final double DAYS_PER_MILLENNIUM = 365250.0;
	/** Titan's mean longitude correction, fitted to JPL Horizons (see {@link #titan}). */
	static final double TITAN_FITTED_OFFSET = 203.1;

	/** Jupiter's equator → J2000 equator (applied transposed, as Astronomy Engine does). */
	private static final double[][] JUPITER_TO_EQJ = {
		{9.99432765338654e-01, -3.36771074697641e-02, 0.00000000000000e+00},
		{3.03959428906285e-02, 9.02057912352809e-01, 4.30543388542295e-01},
		{-1.44994559663353e-02, -4.30299169409101e-01, 9.02569881273754e-01}};

	/** vsop[body][coordinate 0 lon, 1 lat, 2 rad][power] = flat (amplitude, phase, frequency) triples. */
	private final double[][][][] vsop;
	/** Jupiter moons: (mu, al0, al1) and series a, l, z, zeta as flat triples. */
	private final double[][] moonHead;
	private final double[][][] moonSeries;

	private Planets(double[][][][] vsop, double[][] moonHead, double[][][] moonSeries) {
		this.vsop = vsop;
		this.moonHead = moonHead;
		this.moonSeries = moonSeries;
	}

	public static Planets read(Reader reader) throws IOException {
		List<List<List<List<Double>>>> v = new ArrayList<>();
		for (int b = 0; b < Body.values().length; b++) {
			List<List<List<Double>>> coords = new ArrayList<>();
			for (int c = 0; c < 3; c++) {
				coords.add(new ArrayList<>());
			}
			v.add(coords);
		}
		double[][] head = new double[4][];
		List<List<List<Double>>> moon = new ArrayList<>();
		for (int m = 0; m < 4; m++) {
			List<List<Double>> series = new ArrayList<>();
			for (int s = 0; s < 4; s++) {
				series.add(new ArrayList<>());
			}
			moon.add(series);
		}
		BufferedReader in = new BufferedReader(reader);
		String line;
		while ((line = in.readLine()) != null) {
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			String[] f = line.split("\t");
			switch (f[0]) {
				case "vsop" -> {
					List<List<Double>> powers = v.get(Integer.parseInt(f[1])).get(Integer.parseInt(f[2]));
					int power = Integer.parseInt(f[3]);
					while (powers.size() <= power) {
						powers.add(new ArrayList<>());
					}
					List<Double> terms = powers.get(power);
					terms.add(Double.parseDouble(f[4]));
					terms.add(Double.parseDouble(f[5]));
					terms.add(Double.parseDouble(f[6]));
				}
				case "jmoon" -> head[Integer.parseInt(f[1])] =
					new double[] {Double.parseDouble(f[2]), Double.parseDouble(f[3]), Double.parseDouble(f[4])};
				case "jterm" -> {
					int s = switch (f[2]) {
						case "a" -> 0;
						case "l" -> 1;
						case "z" -> 2;
						case "zeta" -> 3;
						default -> throw new IOException("Bad moon series " + f[2]);
					};
					List<Double> terms = moon.get(Integer.parseInt(f[1])).get(s);
					terms.add(Double.parseDouble(f[3]));
					terms.add(Double.parseDouble(f[4]));
					terms.add(Double.parseDouble(f[5]));
				}
				default -> throw new IOException("Bad astronomy table row: " + line);
			}
		}
		double[][][][] vsop = new double[Body.values().length][3][][];
		for (int b = 0; b < vsop.length; b++) {
			for (int c = 0; c < 3; c++) {
				List<List<Double>> powers = v.get(b).get(c);
				if (powers.isEmpty()) {
					throw new IOException("No VSOP terms for " + Body.values()[b] + " coordinate " + c);
				}
				vsop[b][c] = new double[powers.size()][];
				for (int p = 0; p < powers.size(); p++) {
					vsop[b][c][p] = toArray(powers.get(p));
				}
			}
		}
		double[][][] series = new double[4][4][];
		for (int m = 0; m < 4; m++) {
			if (head[m] == null) {
				throw new IOException("Missing Jupiter moon " + m);
			}
			for (int s = 0; s < 4; s++) {
				series[m][s] = toArray(moon.get(m).get(s));
			}
		}
		return new Planets(vsop, head, series);
	}

	public static Planets loadBundled() throws IOException {
		try (InputStream in = Planets.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	private static double[] toArray(List<Double> values) {
		double[] out = new double[values.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = values.get(i);
		}
		return out;
	}

	// ---------------------------------------------------------------- time

	/** TT days since J2000 for a Julian Day in Universal Time (our sky clock's JD). */
	public static double ttDays(double julianDayUt) {
		double ut = julianDayUt - 2451545.0;
		return ut + deltaT(ut) / 86400.0;
	}

	/** ΔT = TT − UT in seconds (Espenak and Meeus polynomials, as in Astronomy Engine). */
	static double deltaT(double ut) {
		double y = 2000.0 + (ut - 14.0) / 365.24217;
		double u;
		if (y < 1961.0) {
			// Before 1961 only matters for tests far in the past; the 1941-1961 fit is close enough back to 1900.
			u = y - 1950.0;
			return 29.07 + 0.407 * u - u * u / 233.0 + u * u * u / 2547.0;
		}
		if (y < 1986.0) {
			u = y - 1975.0;
			return 45.45 + 1.067 * u - u * u / 260.0 - u * u * u / 718.0;
		}
		if (y < 2005.0) {
			u = y - 2000.0;
			double u2 = u * u, u3 = u * u2;
			return 63.86 + 0.3345 * u - 0.060374 * u2 + 0.0017275 * u3 + 0.000651814 * u2 * u2 + 0.00002373599 * u2 * u3;
		}
		if (y < 2050.0) {
			u = y - 2000.0;
			return 62.92 + 0.32217 * u + 0.005589 * u * u;
		}
		u = (y - 1820.0) / 100.0;
		if (y < 2150.0) {
			return -20.0 + 32.0 * u * u - 0.5628 * (2150.0 - y);
		}
		return -20.0 + 32.0 * u * u;
	}

	// ---------------------------------------------------------------- positions

	/** Position around the Sun (AU, equatorial J2000) at a TT time. */
	public double[] helio(Body body, double tt) {
		double t = tt / DAYS_PER_MILLENNIUM;
		double[][][] model = vsop[body.ordinal()];
		double lon = formula(model[0], t, true);
		double lat = formula(model[1], t, false);
		double rad = formula(model[2], t, false);
		double rCosLat = rad * Math.cos(lat);
		double ex = rCosLat * Math.cos(lon);
		double ey = rCosLat * Math.sin(lon);
		double ez = rad * Math.sin(lat);
		// VSOP87's ecliptic frame → equatorial J2000.
		return new double[] {
			ex + 0.000000440360 * ey - 0.000000190919 * ez,
			-0.000000479966 * ex + 0.917482137087 * ey - 0.397776982902 * ez,
			0.397776982902 * ey + 0.917482137087 * ez};
	}

	private static double formula(double[][] powers, double t, boolean clampAngle) {
		double coord = 0.0;
		double tpower = 1.0;
		for (double[] terms : powers) {
			double sum = 0.0;
			for (int k = 0; k < terms.length; k += 3) {
				sum += terms[k] * Math.cos(terms[k + 1] + t * terms[k + 2]);
			}
			coord += clampAngle ? (tpower * sum) % PI2 : tpower * sum;
			tpower *= t;
		}
		return coord;
	}

	/**
	 * Where a planet appears from the Earth (AU, equatorial J2000), corrected for light travel time and aberration
	 * the way Astronomy Engine does it: both the planet and the Earth are taken at the time the light left.
	 */
	public double[] geo(Body body, double tt) {
		double lightTime = tt;
		double[] pos = sub(helio(body, lightTime), helio(Body.EARTH, lightTime));
		for (int iteration = 0; iteration < 10; iteration++) {
			double next = tt - length(pos) / C_AUDAY;
			if (Math.abs(next - lightTime) < 1e-9) {
				break;
			}
			lightTime = next;
			pos = sub(helio(body, lightTime), helio(Body.EARTH, lightTime));
		}
		return pos;
	}

	/** How long light from the body takes to reach us, in days. */
	public double lightDays(Body body, double tt) {
		return length(geo(body, tt)) / C_AUDAY;
	}

	/**
	 * Brightness and lighting as seen from the Earth.
	 *
	 * @param magnitude       visual magnitude
	 * @param phaseAngle      Sun–planet–Earth angle, degrees (0 = full)
	 * @param phaseFraction   lit fraction of the disc, 0..1
	 * @param ringTilt        Saturn only: tilt of the rings toward us, degrees (signed); 0 otherwise
	 */
	public record Illumination(double magnitude, double phaseAngle, double phaseFraction, double helioDistance,
		double geoDistance, double ringTilt) {}

	public Illumination illumination(Body body, double tt) {
		double[] earth = helio(Body.EARTH, tt);
		double[] hc = helio(body, tt);
		double[] gc = sub(hc, earth);
		double phase = angleDegrees(gc, hc);
		double geoDist = length(gc);
		double helioDist = length(hc);
		double magnitude;
		double tilt = 0.0;
		if (body == Body.SATURN) {
			tilt = saturnRingTilt(gc, tt);
			double sinTilt = Math.sin(Math.toRadians(Math.abs(tilt)));
			magnitude = -9.0 + 0.044 * phase + sinTilt * (-2.6 + 1.2 * sinTilt) + 5.0 * Math.log10(helioDist * geoDist);
		} else {
			magnitude = visualMagnitude(body, phase, helioDist, geoDist);
		}
		return new Illumination(magnitude, phase, (1.0 + Math.cos(Math.toRadians(phase))) / 2.0, helioDist, geoDist, tilt);
	}

	/** Mallama and Hilton magnitude curves, as in Astronomy Engine. */
	static double visualMagnitude(Body body, double phase, double helioDist, double geoDist) {
		double c0, c1 = 0.0, c2 = 0.0, c3 = 0.0;
		switch (body) {
			case MERCURY -> {
				c0 = -0.60;
				c1 = 4.98;
				c2 = -4.88;
				c3 = 3.02;
			}
			case VENUS -> {
				if (phase < 163.6) {
					c0 = -4.47;
					c1 = 1.03;
					c2 = 0.57;
					c3 = 0.13;
				} else {
					c0 = 0.98;
					c1 = -1.02;
				}
			}
			case MARS -> {
				c0 = -1.52;
				c1 = 1.60;
			}
			case JUPITER -> {
				c0 = -9.40;
				c1 = 0.50;
			}
			case URANUS -> {
				c0 = -7.19;
				c1 = 0.25;
			}
			case NEPTUNE -> c0 = -6.87;
			default -> throw new IllegalArgumentException("No magnitude for " + body);
		}
		double x = phase / 100.0;
		return c0 + x * (c1 + x * (c2 + x * c3)) + 5.0 * Math.log10(helioDist * geoDist);
	}

	/**
	 * Tilt of Saturn's rings toward the Earth, degrees (Schlyter's formula as in Astronomy Engine). Astronomy Engine
	 * works in the true ecliptic of date; here the J2000 ecliptic plus the precession in longitude, within 0.05°.
	 */
	static double saturnRingTilt(double[] gc, double tt) {
		double eps = Math.toRadians(23.4392911);
		double x = gc[0];
		double y = Math.cos(eps) * gc[1] + Math.sin(eps) * gc[2];
		double z = -Math.sin(eps) * gc[1] + Math.cos(eps) * gc[2];
		double r = Math.sqrt(x * x + y * y + z * z);
		double centuries = tt / 36525.0;
		double elon = Math.toDegrees(Math.atan2(y, x)) + (5029.0966 * centuries + 1.11113 * centuries * centuries) / 3600.0;
		double elat = Math.toDegrees(Math.asin(z / r));
		double ir = Math.toRadians(28.06);
		double nr = 169.51 + 3.82e-5 * tt;
		double tilt = Math.asin(Math.sin(Math.toRadians(elat)) * Math.cos(ir)
			- Math.cos(Math.toRadians(elat)) * Math.sin(ir) * Math.sin(Math.toRadians(elon - nr)));
		return Math.toDegrees(tilt);
	}

	// ---------------------------------------------------------------- moons

	/**
	 * Io, Europa, Ganymede and Callisto relative to Jupiter (AU, equatorial J2000), at the TT time the light left
	 * Jupiter (pass {@code tt - lightDays(JUPITER, tt)} to match what we see). L1.2 theory (Lainey, Duriez, Vienne).
	 */
	public double[][] jupiterMoons(double tt) {
		double[][] out = new double[4][];
		for (int m = 0; m < 4; m++) {
			out[m] = jupiterMoon(m, tt);
		}
		return out;
	}

	private double[] jupiterMoon(int m, double tt) {
		double t = tt + 18262.5; // days since 1950-01-01
		double[][] s = moonSeries[m];
		double mu = moonHead[m][0];
		double e0 = 0.0;
		for (int k = 0; k < s[0].length; k += 3) {
			e0 += s[0][k] * Math.cos(s[0][k + 1] + t * s[0][k + 2]);
		}
		double e1 = moonHead[m][1] + t * moonHead[m][2];
		for (int k = 0; k < s[1].length; k += 3) {
			e1 += s[1][k] * Math.sin(s[1][k + 1] + t * s[1][k + 2]);
		}
		e1 %= PI2;
		if (e1 < 0) {
			e1 += PI2;
		}
		double e2 = 0.0, e3 = 0.0;
		for (int k = 0; k < s[2].length; k += 3) {
			double arg = s[2][k + 1] + t * s[2][k + 2];
			e2 += s[2][k] * Math.cos(arg);
			e3 += s[2][k] * Math.sin(arg);
		}
		double e4 = 0.0, e5 = 0.0;
		for (int k = 0; k < s[3].length; k += 3) {
			double arg = s[3][k + 1] + t * s[3][k + 2];
			e4 += s[3][k] * Math.cos(arg);
			e5 += s[3][k] * Math.sin(arg);
		}
		double[] jup = elementsToPosition(mu, e0, e1, e2, e3, e4, e5);
		double[][] r = JUPITER_TO_EQJ;
		return new double[] {
			r[0][0] * jup[0] + r[1][0] * jup[1] + r[2][0] * jup[2],
			r[0][1] * jup[0] + r[1][1] * jup[1] + r[2][1] * jup[2],
			r[0][2] * jup[0] + r[1][2] * jup[1] + r[2][2] * jup[2]};
	}

	/** ELEM2PV from the L1.2 FORTRAN code, positions only. */
	private static double[] elementsToPosition(double mu, double a, double al, double k, double h, double q, double p) {
		double ee = al + k * Math.sin(al) - h * Math.cos(al);
		double ce, se, de;
		do {
			ce = Math.cos(ee);
			se = Math.sin(ee);
			de = (al - ee + k * se - h * ce) / (1.0 - k * ce - h * se);
			ee += de;
		} while (Math.abs(de) >= 1.0e-12);
		ce = Math.cos(ee);
		se = Math.sin(ee);
		double dle = h * ce - k * se;
		double phi = Math.sqrt(1.0 - k * k - h * h);
		double psi = 1.0 / (1.0 + phi);
		double x1 = a * (ce - k - psi * h * dle);
		double y1 = a * (se - h + psi * k * dle);
		double f2 = 2.0 * Math.sqrt(1.0 - q * q - p * p);
		double p2 = 1.0 - 2.0 * p * p;
		double q2 = 1.0 - 2.0 * q * q;
		double pq = 2.0 * p * q;
		return new double[] {x1 * p2 + y1 * pq, x1 * pq + y1 * q2, (q * y1 - x1 * p) * f2};
	}

	/**
	 * Titan relative to Saturn (AU, equatorial J2000) from JPL's mean orbital elements (SAT441, epoch
	 * 2000-01-01.5 TDB, Laplace plane with pole RA 36.4°, Dec 84.0°; ssd.jpl.nasa.gov/sats/elem, 2026-11-24).
	 * A precessing ellipse: within 5% of the orbit from 2000 to 2050 (checked against JPL Horizons in the tests).
	 */
	public static double[] titan(double tt) {
		return MoonOrbits.position(MoonOrbits.TITAN, tt);
	}

	// ---------------------------------------------------------------- Pluto

	/**
	 * Pluto around the Sun (AU, equatorial J2000) from JPL's "Keplerian elements for approximate positions of the
	 * major planets" (Table 1, 1800-2050; ssd.jpl.nasa.gov/planets/approx_pos.html). Pluto is far too faint to see,
	 * so a few arcminutes is plenty (it is included anyway; tests compare it with Astronomy Engine).
	 */
	public static double[] plutoHelio(double tt) {
		double t = tt / 36525.0;
		double a = 39.48211675 - 0.00031596 * t;
		double e = 0.24882730 + 0.00005170 * t;
		double inc = Math.toRadians(17.14001206 + 0.00004818 * t);
		double meanLongitude = 238.92903833 + 145.20780515 * t;
		double periapsis = 224.06891629 - 0.04062942 * t;
		double node = Math.toRadians(110.30393684 - 0.01183482 * t);
		double omega = Math.toRadians(periapsis) - node;
		double m = Math.toRadians(((meanLongitude - periapsis) % 360.0 + 540.0) % 360.0 - 180.0);
		double ecc = m + e * Math.sin(m);
		for (int k = 0; k < 10; k++) {
			ecc -= (ecc - e * Math.sin(ecc) - m) / (1.0 - e * Math.cos(ecc));
		}
		double xp = a * (Math.cos(ecc) - e);
		double yp = a * Math.sqrt(1.0 - e * e) * Math.sin(ecc);
		double co = Math.cos(omega), so = Math.sin(omega), cn = Math.cos(node), sn = Math.sin(node), ci = Math.cos(inc), si = Math.sin(inc);
		double x = (co * cn - so * sn * ci) * xp + (-so * cn - co * sn * ci) * yp;
		double y = (co * sn + so * cn * ci) * xp + (-so * sn + co * cn * ci) * yp;
		double z = (so * si) * xp + (co * si) * yp;
		double eps = Math.toRadians(23.43928);
		return new double[] {x, y * Math.cos(eps) - z * Math.sin(eps), y * Math.sin(eps) + z * Math.cos(eps)};
	}

	/** Pluto as seen from the Earth (AU, equatorial J2000), corrected for light travel time like {@link #geo}. */
	public double[] geoPluto(double tt) {
		double lightTime = tt;
		double[] pos = sub(plutoHelio(lightTime), helio(Body.EARTH, lightTime));
		for (int iteration = 0; iteration < 10; iteration++) {
			double next = tt - length(pos) / C_AUDAY;
			if (Math.abs(next - lightTime) < 1e-9) {
				break;
			}
			lightTime = next;
			pos = sub(plutoHelio(lightTime), helio(Body.EARTH, lightTime));
		}
		return pos;
	}

	/** Pluto's brightness (Astronomy Engine's formula: c0 -1.00, c1 +4.00). */
	public Illumination plutoIllumination(double tt) {
		double[] hc = plutoHelio(tt);
		double[] gc = sub(hc, helio(Body.EARTH, tt));
		double phase = angleDegrees(gc, hc);
		double helioDist = length(hc);
		double geoDist = length(gc);
		double magnitude = -1.00 + phase / 100.0 * 4.00 + 5.0 * Math.log10(helioDist * geoDist);
		return new Illumination(magnitude, phase, (1.0 + Math.cos(Math.toRadians(phase))) / 2.0, helioDist, geoDist, 0.0);
	}

	// ---------------------------------------------------------------- vectors

	static double[] sub(double[] a, double[] b) {
		return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	static double length(double[] v) {
		return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
	}

	static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double angleDegrees(double[] a, double[] b) {
		double d = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (length(a) * length(b));
		return d <= -1.0 ? 180.0 : d >= 1.0 ? 0.0 : Math.toDegrees(Math.acos(d));
	}
}
