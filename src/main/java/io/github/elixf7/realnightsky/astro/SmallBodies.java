package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.astro.Planets.Body;
import io.github.elixf7.realnightsky.astro.SmallBody.CometLaw;
import io.github.elixf7.realnightsky.astro.SmallBody.Kind;
import io.github.elixf7.realnightsky.data.SmallBodyTable;
import io.github.elixf7.realnightsky.data.SmallBodyTable.Segment;
import io.github.elixf7.realnightsky.data.SmallBodyTable.Track;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Where the asteroids, comets and spacecraft are, and how they look from the Earth (Phase 17). No Minecraft imports.
 *
 * Plain idea: the table gives a body's position and velocity every few days; between two rows we draw the smooth
 * curve that matches both ends (cubic Hermite interpolation). Then, as for the planets, we look from the Earth at
 * where the body was when the light we see left it (light time), and work out its brightness, distance and, for a
 * comet, which way its tail points (straight away from the Sun). JWST has no table: it's an estimate, a loop
 * around the point opposite the Sun fitted to Horizons (playtest, 2026-11-27).
 *
 * Times are TT days since J2000, like {@link Planets}. Directions are unit vectors in equatorial J2000, so they go
 * through the same sky matrix as the stars.
 */
public final class SmallBodies {
	/** Days of blending at each joint of a comet's brightness law, so nothing pops. */
	static final double LAW_BLEND_DAYS = 3.0;
	/** Comet tails (assumption, to tune at the art gate): physical length TAIL_AU / r, capped, fading out by 3 AU. */
	static final double TAIL_AU = 0.02, TAIL_MAX_AU = 0.05, TAIL_FADE_START = 1.5, TAIL_FADE_END = 3.0;

	/** JWST's loop around the anti-Sun point (build_small_bodies.py fit to Horizons 2025–2031: rms 1.95°, max 4.2°). */
	static final double JWST_PERIOD = 180.1;
	static final double[] JWST_LON = {-0.4055, -24.3352, 18.0260, -3.3402, -0.9435};
	static final double[] JWST_LAT = {-1.5596, 8.6147, 10.3546, -0.5030, 1.8857};
	/** Its mean distance from the Earth, 1.53 million km (Horizons, 2025–2031); it swings 1.24–1.75. */
	public static final double JWST_DISTANCE_AU = 0.01022;

	private static final double OBLIQUITY = Math.toRadians(23.4392911);
	private static final double COS_E = Math.cos(OBLIQUITY), SIN_E = Math.sin(OBLIQUITY);

	/**
	 * One body tonight.
	 *
	 * @param direction          apparent direction from the Earth (unit, J2000)
	 * @param distanceAu         from the Earth
	 * @param sunDistanceAu      from the Sun
	 * @param lightDays          how long its light (or radio signal) takes to reach us
	 * @param magnitude          visual magnitude; NaN for spacecraft (never visible)
	 * @param phaseAngle         Sun–body–Earth angle, degrees
	 * @param radialKmS          speed away from the Sun, km/s (negative = falling inward); NaN for JWST
	 * @param daysFromPerihelion comets: days since the nearest perihelion (negative = before); NaN otherwise
	 * @param tailPa             comets: the tail's position angle on the sky (degrees from north through east)
	 * @param tailLengthDeg      comets: the tail's apparent length (0 when inactive)
	 * @param trailPa            comets: position angle of where it came from (the dust tail bends this way)
	 */
	public record View(SmallBody body, double[] direction, double distanceAu, double sunDistanceAu, double lightDays,
		double magnitude, double phaseAngle, double radialKmS, double daysFromPerihelion, double tailPa, double tailLengthDeg,
		double trailPa) {
		public boolean visible() {
			return !Double.isNaN(magnitude);
		}
	}

	public record Snapshot(double ttDays, Map<SmallBody, View> views) {
		/** The body's view, or null when it's outside the table's dates. */
		public @Nullable View view(SmallBody body) {
			return views.get(body);
		}

		public List<View> all() {
			return new ArrayList<>(views.values());
		}
	}

	private SmallBodies() {}

	/** True when we know where the body is at {@code tt} (JWST: always; the rest: 2025–2045). */
	public static boolean covers(SmallBodyTable table, SmallBody body, double tt) {
		if (body.estimated()) {
			return true;
		}
		Track track = table.track(body.id);
		return track != null && tt >= track.first() && tt <= track.last();
	}

	/** First and last day of the table for a body (TT days since J2000), or null for JWST / a missing track. */
	public static double @Nullable [] coverage(SmallBodyTable table, SmallBody body) {
		Track track = body.estimated() ? null : table.track(body.id);
		return track == null ? null : new double[] {track.first(), track.last()};
	}

	// ---------------------------------------------------------------- positions

	/** Sun-centered position and velocity {x, y, z, vx, vy, vz} (AU, AU/day), or null outside the table. */
	public static double @Nullable [] state(Track track, double tt) {
		Segment s = track.segment(tt);
		if (s == null) {
			return null;
		}
		double h = s.step();
		int i = Math.min(s.rows() - 2, Math.max(0, (int) Math.floor((tt - s.start()) / h)));
		double u = (tt - s.start() - i * h) / h;
		double u2 = u * u, u3 = u2 * u;
		double h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
		double d00 = (6 * u2 - 6 * u) / h, d10 = 3 * u2 - 4 * u + 1, d01 = (-6 * u2 + 6 * u) / h, d11 = 3 * u2 - 2 * u;
		float[] d = s.data();
		int a = i * 6, b = a + 6;
		double[] out = new double[6];
		for (int k = 0; k < 3; k++) {
			double p0 = d[a + k], v0 = d[a + 3 + k], p1 = d[b + k], v1 = d[b + 3 + k];
			out[k] = h00 * p0 + h10 * h * v0 + h01 * p1 + h11 * h * v1;
			out[3 + k] = d00 * p0 + d10 * v0 + d01 * p1 + d11 * v1;
		}
		return out;
	}

	/**
	 * The body's Sun-centered state at the time its light left, and its position from the Earth (astrometric: light
	 * time applied, Earth at {@code tt}). Returns {state (6), geo (3)} or null outside the table.
	 */
	static double @Nullable [] @Nullable [] retarded(Track track, double[] earth, double tt) {
		double[] st = state(track, tt);
		if (st == null) {
			return null;
		}
		double[] geo = Planets.sub(st, earth);
		for (int iteration = 0; iteration < 2; iteration++) {
			double[] next = state(track, tt - Planets.length(geo) / Planets.C_AUDAY);
			if (next == null) {
				break; // the light left before the table starts: a few hours at most, keep the last estimate
			}
			st = next;
			geo = Planets.sub(st, earth);
		}
		return new double[][] {st, geo};
	}

	/** The body's direction from the Earth (unit, J2000), or null outside the table. For paths and Find. */
	public static double @Nullable [] direction(Planets planets, @Nullable SmallBodyTable table, SmallBody body, double tt) {
		double[] earth = planets.helio(Body.EARTH, tt);
		if (body.estimated()) {
			return jwstDirection(earth, tt);
		}
		Track track = table == null ? null : table.track(body.id);
		double[][] r = track == null ? null : retarded(track, earth, tt);
		return r == null ? null : unit(r[1]);
	}

	/**
	 * JWST's estimated direction: the anti-Sun point (the Earth's own direction from the Sun) plus a 180-day loop in
	 * ecliptic longitude and latitude. Within 5° of Horizons for 2025–2031 (SmallBodiesTest); it works for any date.
	 */
	public static double[] jwstDirection(double[] earthHelio, double tt) {
		double ey = earthHelio[1] * COS_E + earthHelio[2] * SIN_E;
		double antiSunLon = Math.atan2(ey, earthHelio[0]);
		double w = 2 * Math.PI / JWST_PERIOD * tt;
		double c1 = Math.cos(w), s1 = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
		double dLon = JWST_LON[0] + JWST_LON[1] * c1 + JWST_LON[2] * s1 + JWST_LON[3] * c2 + JWST_LON[4] * s2;
		double lat = Math.toRadians(JWST_LAT[0] + JWST_LAT[1] * c1 + JWST_LAT[2] * s1 + JWST_LAT[3] * c2 + JWST_LAT[4] * s2);
		double lon = antiSunLon + Math.toRadians(dLon);
		double x = Math.cos(lat) * Math.cos(lon), y = Math.cos(lat) * Math.sin(lon), z = Math.sin(lat);
		return new double[] {x, y * COS_E - z * SIN_E, y * SIN_E + z * COS_E};
	}

	// ---------------------------------------------------------------- brightness

	/** IAU H-G magnitude (as Horizons and the MPC use for asteroids). */
	public static double hgMagnitude(double h, double g, double sunDistance, double earthDistance, double phaseDeg) {
		double t = Math.tan(Math.toRadians(phaseDeg) / 2.0);
		double phi1 = Math.exp(-3.33 * Math.pow(t, 0.63));
		double phi2 = Math.exp(-1.87 * Math.pow(t, 1.22));
		return h + 5.0 * Math.log10(sunDistance * earthDistance) - 2.5 * Math.log10((1.0 - g) * phi1 + g * phi2);
	}

	/** A comet's total magnitude by its law (pieces by days from perihelion, blended at the joints). */
	public static double cometMagnitude(CometLaw law, double daysFromPerihelion, double r, double delta, double phaseDeg) {
		double d = Double.isNaN(daysFromPerihelion) ? CometLaw.OPEN : daysFromPerihelion;
		double[][] p = law.pieces();
		// Joints: every finite piece edge. Within LAW_BLEND_DAYS of one, mix the laws on either side.
		for (double[] piece : p) {
			for (double edge : new double[] {piece[0], piece[1]}) {
				if (Math.abs(edge) < CometLaw.OPEN && Math.abs(d - edge) < LAW_BLEND_DAYS) {
					double w = (d - edge + LAW_BLEND_DAYS) / (2 * LAW_BLEND_DAYS);
					double before = lawAt(law, edge - 1e-6, r, delta, phaseDeg);
					double after = lawAt(law, edge + 1e-6, r, delta, phaseDeg);
					return before + (after - before) * w;
				}
			}
		}
		return lawAt(law, d, r, delta, phaseDeg);
	}

	private static double lawAt(CometLaw law, double d, double r, double delta, double phaseDeg) {
		double[][] p = law.pieces();
		for (double[] piece : p) {
			if (d >= piece[0] && d < piece[1]) {
				return piece[2] + 5.0 * Math.log10(delta) + piece[3] * Math.log10(r);
			}
		}
		if (!Double.isNaN(law.asteroidH())) {
			return hgMagnitude(law.asteroidH(), law.asteroidG(), r, delta, phaseDeg);
		}
		double[] edge = d < p[0][0] ? p[0] : p[p.length - 1];
		return edge[2] + 5.0 * Math.log10(delta) + edge[3] * Math.log10(r);
	}

	/** Days since the nearest perihelion we know of (negative = before it), or NaN for non-comets. */
	public static double daysFromPerihelion(SmallBodyTable table, SmallBody body, double tt) {
		if (body.cometLaw == null) {
			return Double.NaN;
		}
		double best = Double.NaN;
		for (double peri : perihelia(table, body)) {
			if (Double.isNaN(best) || Math.abs(tt - peri) < Math.abs(best)) {
				best = tt - peri;
			}
		}
		return best;
	}

	/** The next perihelion after {@code tt} (TT days since J2000), or NaN if we don't know one. */
	public static double nextPerihelion(SmallBodyTable table, SmallBody body, double tt) {
		double next = Double.NaN;
		for (double peri : perihelia(table, body)) {
			if (peri > tt && (Double.isNaN(next) || peri < next)) {
				next = peri;
			}
		}
		return next;
	}

	private static double[] perihelia(SmallBodyTable table, SmallBody body) {
		Track track = table.track(body.id);
		double[] inTable = track == null ? new double[0] : track.perihelia();
		CometLaw law = body.cometLaw;
		if (law == null || Double.isNaN(law.nextPerihelionJd())) {
			return inTable;
		}
		double[] all = java.util.Arrays.copyOf(inTable, inTable.length + 1);
		all[inTable.length] = law.nextPerihelionJd() - AstroTime.J2000;
		return all;
	}

	// ---------------------------------------------------------------- views

	/** Everything for one TT time: one view per body we know the position of (only JWST while the table loads). */
	public static Snapshot compute(Planets planets, @Nullable SmallBodyTable table, double tt) {
		double[] earth = planets.helio(Body.EARTH, tt);
		Map<SmallBody, View> views = new EnumMap<>(SmallBody.class);
		for (SmallBody body : SmallBody.values()) {
			View v = view(table, body, earth, tt);
			if (v != null) {
				views.put(body, v);
			}
		}
		return new Snapshot(tt, views);
	}

	/** One body's view, given the Earth's Sun-centered position at {@code tt}; null outside the table. */
	public static @Nullable View view(@Nullable SmallBodyTable table, SmallBody body, double[] earth, double tt) {
		if (body.estimated()) {
			double[] dir = jwstDirection(earth, tt);
			double sunDist = Planets.length(earth); // within 1% (it's 0.01 AU beyond the Earth)
			return new View(body, dir, JWST_DISTANCE_AU, sunDist + JWST_DISTANCE_AU, JWST_DISTANCE_AU / Planets.C_AUDAY,
				Double.NaN, 180.0, Double.NaN, Double.NaN, 0.0, 0.0, 0.0);
		}
		Track track = table == null ? null : table.track(body.id);
		double[][] r = track == null ? null : retarded(track, earth, tt);
		if (r == null) {
			return null;
		}
		double[] st = r[0];
		double[] geo = r[1];
		double[] pos = {st[0], st[1], st[2]};
		double[] vel = {st[3], st[4], st[5]};
		double sunDist = Planets.length(pos);
		double dist = Planets.length(geo);
		double phase = Planets.angleDegrees(pos, geo);
		double[] dir = unit(geo);
		double radial = dot(pos, vel) / sunDist * Planets.KM_PER_AU / 86400.0;
		double magnitude = Double.NaN;
		double fromPeri = Double.NaN;
		double tailPa = 0.0, tailLength = 0.0, trailPa = 0.0;
		if (body.kind == Kind.ASTEROID) {
			magnitude = hgMagnitude(body.h, body.g, sunDist, dist, phase);
		} else if (body.kind == Kind.COMET && body.cometLaw != null) {
			fromPeri = daysFromPerihelion(table, body, tt);
			magnitude = cometMagnitude(body.cometLaw, fromPeri, sunDist, dist, phase);
			double length = tailLengthAu(sunDist);
			// The tail tip in space: straight out from the Sun. Seen from the Earth this gives the projected
			// anti-Sun direction and the foreshortened length for free.
			double[] tip = Planets.sub(scaleAdd(pos, Math.max(length, 1e-4) / sunDist), earth);
			double[] tipDir = unit(tip);
			tailPa = positionAngle(dir, tipDir);
			tailLength = length > 0 ? Planets.angleDegrees(geo, tip) : 0.0;
			double[] past = Planets.sub(new double[] {pos[0] - vel[0], pos[1] - vel[1], pos[2] - vel[2]}, earth);
			trailPa = positionAngle(dir, unit(past));
		}
		return new View(body, dir, dist, sunDist, dist / Planets.C_AUDAY, magnitude, phase, radial, fromPeri, tailPa, tailLength, trailPa);
	}

	/** A comet tail's physical length (AU) at {@code r} AU from the Sun: 0 beyond 3 AU (assumption). */
	static double tailLengthAu(double r) {
		double fade = Math.max(0.0, Math.min(1.0, (TAIL_FADE_END - r) / (TAIL_FADE_END - TAIL_FADE_START)));
		return Math.min(TAIL_MAX_AU, TAIL_AU / r) * fade;
	}

	/** Position angle (degrees, 0..360, north through east) of {@code to} as seen from {@code from} (both unit). */
	public static double positionAngle(double[] from, double[] to) {
		double ra = Math.atan2(from[1], from[0]);
		double dec = Math.asin(Math.max(-1, Math.min(1, from[2])));
		double[] north = {-Math.sin(dec) * Math.cos(ra), -Math.sin(dec) * Math.sin(ra), Math.cos(dec)};
		double[] east = {-Math.sin(ra), Math.cos(ra), 0.0};
		double pa = Math.toDegrees(Math.atan2(dot(to, east), dot(to, north)));
		return pa < 0 ? pa + 360.0 : pa;
	}

	/** {@code ±days} around {@code tt}, one point a day (null points are left out): for the selected-body path. */
	public static double[][] path(Planets planets, @Nullable SmallBodyTable table, SmallBody body, double tt, int before, int after) {
		List<double[]> points = new ArrayList<>();
		for (int d = -before; d <= after; d++) {
			double[] dir = direction(planets, table, body, tt + d);
			if (dir != null) {
				points.add(dir);
			}
		}
		return points.toArray(new double[0][]);
	}

	private static double[] scaleAdd(double[] p, double k) {
		return new double[] {p[0] * (1 + k), p[1] * (1 + k), p[2] * (1 + k)};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] unit(double[] v) {
		double l = Planets.length(v);
		return new double[] {v[0] / l, v[1] / l, v[2] / l};
	}
}
