package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.astro.Planets.Body;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The planets and moons as we see them on a given date (Phase 8): direction, brightness, size, lighting and
 * orientation, everything the renderer, the picker and the cards need. No Minecraft imports.
 *
 * Plain idea: ask {@link Planets} where everything is, then work out the things you'd notice looking up: how bright,
 * how big, which side is lit, which way the planet's poles point, and whether a moon is hidden behind Jupiter,
 * lost in its shadow, or throwing its own shadow onto Jupiter's face. All directions are unit vectors in the star
 * catalog's frame (equatorial J2000), so they go through the same sky matrix as the stars.
 */
public final class SolarSystem {
	/** What we know about each planet, in the order they're drawn. */
	public enum Planet {
		MERCURY(Body.MERCURY, "mercury", 2439.7, 0xD9C3B0, 281.01, 61.42, "rocky"),
		VENUS(Body.VENUS, "venus", 6051.8, 0xFFF3D6, 272.76, 67.16, "rocky"),
		MARS(Body.MARS, "mars", 3396.2, 0xFF8A4C, 317.68, 52.89, "rocky"),
		JUPITER(Body.JUPITER, "jupiter", 71492.0, 0xFFE9C4, 268.06, 64.50, "gas_giant"),
		SATURN(Body.SATURN, "saturn", 60268.0, 0xF4D995, 40.59, 83.54, "gas_giant"),
		URANUS(Body.URANUS, "uranus", 25559.0, 0xB8F0F0, 257.31, -15.18, "ice_giant"),
		NEPTUNE(Body.NEPTUNE, "neptune", 24764.0, 0x8FB0FF, 299.36, 43.46, "ice_giant"),
		/** Not a planet since 2006, and far too faint to see (magnitude 14), but included anyway. */
		PLUTO(null, "pluto", 1188.3, 0xD8C4A8, 132.99, -6.16, "dwarf");

		/** Its VSOP87 body, or null for Pluto (computed from JPL's orbital elements instead). */
		public final @Nullable Body body;
		public final String id;
		public final double radiusKm;
		/** Naked-eye color, a little richer than the real one (playtest, 2026-11-24). */
		public final int rgb;
		/** North pole direction (J2000 unit vector; IAU values). */
		public final double[] pole;
		/** "rocky", "gas_giant" or "ice_giant". */
		public final String kind;

		Planet(@Nullable Body body, String id, double radiusKm, int rgb, double poleRa, double poleDec, String kind) {
			this.body = body;
			this.id = id;
			this.radiusKm = radiusKm;
			this.rgb = rgb;
			double ra = Math.toRadians(poleRa);
			double dec = Math.toRadians(poleDec);
			this.pole = new double[] {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
			this.kind = kind;
		}
	}

	/**
	 * The moons we show. The Galilean moons and Titan are bright enough for any spyglass; Saturn's next four (Phase 15)
	 * appear as the zoom reaches their magnitude (to 10.5 at 80×); the last four are famous but fainter than that, so
	 * they're "exceptions", drawn faintly at the top zoom only (D-023).
	 */
	public enum Moon {
		IO(Planet.JUPITER, "io", 1821.6, 5.0, null, false),
		EUROPA(Planet.JUPITER, "europa", 1560.8, 5.3, null, false),
		GANYMEDE(Planet.JUPITER, "ganymede", 2634.1, 4.6, null, false),
		CALLISTO(Planet.JUPITER, "callisto", 2410.3, 5.7, null, false),
		TITAN(Planet.SATURN, "titan", 2574.7, 8.3, MoonOrbits.TITAN, false),
		RHEA(Planet.SATURN, "rhea", 763.5, 10.0, MoonOrbits.RHEA, false),
		TETHYS(Planet.SATURN, "tethys", 531.1, 10.2, MoonOrbits.TETHYS, false),
		DIONE(Planet.SATURN, "dione", 561.4, 10.4, MoonOrbits.DIONE, false),
		/** Two-faced: magnitude 10.2 near western elongation, 11.9 near eastern (see {@link SolarSystem#iapetusMagnitude}). */
		IAPETUS(Planet.SATURN, "iapetus", 734.3, 11.05, MoonOrbits.IAPETUS, false),
		ENCELADUS(Planet.SATURN, "enceladus", 252.1, 11.7, MoonOrbits.ENCELADUS, true),
		TITANIA(Planet.URANUS, "titania", 788.9, 13.5, MoonOrbits.TITANIA, true),
		OBERON(Planet.URANUS, "oberon", 761.4, 13.7, MoonOrbits.OBERON, true),
		TRITON(Planet.NEPTUNE, "triton", 1352.6, 13.47, MoonOrbits.TRITON, true);

		public final Planet planet;
		public final String id;
		public final double radiusKm;
		/** Typical magnitude near opposition (it changes a little with distance; Iapetus a lot with its position). */
		public final double magnitude;
		/** Its mean orbit, or null for the Galilean moons (Astronomy Engine's series). */
		public final MoonOrbits.@Nullable Orbit orbit;
		/** Fainter than the deepest zoom's limit, but famous: shown faintly at the top zoom only. */
		public final boolean exception;

		Moon(Planet planet, String id, double radiusKm, double magnitude, MoonOrbits.@Nullable Orbit orbit, boolean exception) {
			this.planet = planet;
			this.id = id;
			this.radiusKm = radiusKm;
			this.magnitude = magnitude;
			this.orbit = orbit;
			this.exception = exception;
		}
	}

	/**
	 * A planet tonight.
	 *
	 * @param direction      apparent direction (unit, J2000)
	 * @param distanceAu     from the Earth
	 * @param diameterArcsec apparent equatorial diameter
	 * @param sunward        unit vector on the sky toward the Sun's side: the lit limb faces this way
	 * @param ringTilt       Saturn: tilt of the rings toward us (degrees, signed); 0 otherwise
	 * @param retrograde     moving backward (westward) against the stars right now
	 */
	public record PlanetView(Planet planet, double[] direction, double magnitude, double distanceAu, double diameterArcsec,
		double phaseAngle, double phaseFraction, double[] sunward, double ringTilt, boolean retrograde) {}

	/**
	 * A moon tonight.
	 *
	 * @param hidden         behind its planet or in its shadow (not drawn)
	 * @param shadowDirection when its shadow falls on the planet's visible face: the shadow's direction (unit,
	 *                        J2000), else null
	 */
	public record MoonView(Moon moon, double[] direction, double distanceAu, boolean hidden, double[] shadowDirection, double magnitude) {}

	public record Snapshot(double ttDays, List<PlanetView> planets, List<MoonView> moons, double[] sunDirection) {
		public PlanetView planet(Planet p) {
			for (PlanetView view : planets) {
				if (view.planet() == p) {
					return view;
				}
			}
			throw new IllegalArgumentException(p.name());
		}
	}

	private static final double ARCSEC_PER_RADIAN = 206264.806;

	private SolarSystem() {}

	/** Everything for one TT time. */
	public static Snapshot compute(Planets planets, double tt) {
		double[] earth = planets.helio(Body.EARTH, tt);
		double[] sunGeo = scale(earth, -1.0);
		double[] sunDirection = unit(sunGeo);
		List<PlanetView> views = new ArrayList<>();
		double[] jupiterGeo = null;
		java.util.Map<Planet, double[]> geos = new java.util.EnumMap<>(Planet.class);
		for (Planet p : Planet.values()) {
			double[] geo = geo(planets, p, tt);
			Planets.Illumination light = p.body == null ? planets.plutoIllumination(tt) : planets.illumination(p.body, tt);
			double distance = Planets.length(geo);
			double[] dir = unit(geo);
			double diameter = 2.0 * p.radiusKm / Planets.KM_PER_AU / distance * ARCSEC_PER_RADIAN;
			// Retrograde: the ecliptic longitude shrinks over the next half day (difference wrapped to -π..π).
			double change = eclipticLongitude(geo(planets, p, tt + 0.5)) - eclipticLongitude(geo);
			change = Math.atan2(Math.sin(change), Math.cos(change));
			boolean retrograde = change < 0.0;
			views.add(new PlanetView(p, dir, light.magnitude(), distance, diameter, light.phaseAngle(), light.phaseFraction(),
				onSky(dir, sunDirection), light.ringTilt(), retrograde));
			if (p == Planet.JUPITER) {
				jupiterGeo = geo;
			}
			geos.put(p, geo);
		}
		List<MoonView> moons = new ArrayList<>();
		double jupiterLight = Planets.length(jupiterGeo) / Planets.C_AUDAY;
		double[][] offsets = planets.jupiterMoons(tt - jupiterLight);
		double[] jupiterHelio = planets.helio(Body.JUPITER, tt - jupiterLight);
		for (int m = 0; m < 4; m++) {
			moons.add(moonView(Moon.values()[m], jupiterGeo, jupiterHelio, offsets[m]));
		}
		// The rest from their mean orbits (Titan since Phase 8; Saturn's, Uranus's and Neptune's others since Phase 15).
		for (Moon m : Moon.values()) {
			if (m.orbit == null) {
				continue;
			}
			double[] hostGeo = geos.get(m.planet);
			double light = Planets.length(hostGeo) / Planets.C_AUDAY;
			double[] offset = MoonOrbits.position(m.orbit, tt - light);
			MoonView view = moonView(m, hostGeo, planets.helio(m.planet.body, tt - light), offset);
			if (m == Moon.IAPETUS) {
				view = new MoonView(view.moon(), view.direction(), view.distanceAu(), view.hidden(), view.shadowDirection(),
					iapetusMagnitude(offset, hostGeo, m.orbit.aKm() / Planets.KM_PER_AU));
			}
			moons.add(view);
		}
		return new Snapshot(tt, views, moons, sunDirection);
	}

	/** A moon's view: where it is, and whether its planet hides it or it shades its planet. */
	static MoonView moonView(Moon moon, double[] planetGeo, double[] planetHelio, double[] offset) {
		double[] geo = add(planetGeo, offset);
		double radius = moon.planet.radiusKm / Planets.KM_PER_AU;
		double[] los = unit(planetGeo);               // from us toward the planet
		double[] sunward = unit(scale(planetHelio, -1.0)); // from the planet toward the Sun
		// Hidden behind the planet: farther than the planet and within its disc as we see it.
		double along = dot(offset, los);
		boolean behind = along > 0.0 && perpendicular(offset, los) < radius;
		// In the planet's shadow: on the side away from the Sun, within the shadow's width.
		boolean eclipsed = dot(offset, sunward) < 0.0 && perpendicular(offset, sunward) < radius;
		// Casting a shadow on the planet: between the planet and the Sun, within its width. The shadow lands where the
		// line from the Sun through the moon meets the planet: the moon's sideways offset, on the sunlit surface.
		double[] shadow = null;
		if (dot(offset, sunward) > 0.0 && perpendicular(offset, sunward) < radius) {
			double[] side = sub(offset, scale(sunward, dot(offset, sunward)));
			double depth = Math.sqrt(Math.max(0.0, radius * radius - dot(side, side)));
			double[] onSurface = add(side, scale(sunward, depth));
			// Only if that point faces us (otherwise the shadow is on the far side).
			if (dot(onSurface, los) < 0.0) {
				shadow = unit(add(planetGeo, onSurface));
			}
		}
		return new MoonView(moon, unit(geo), Planets.length(geo), behind || eclipsed, shadow, moon.magnitude);
	}

	/**
	 * Iapetus is two-faced: its trailing side is bright ice, its leading side dark as coal. We see the bright side when
	 * it's west of Saturn (western elongation, magnitude ~10.2) and the dark side when it's east (~11.9).
	 *
	 * @param offset    Iapetus relative to Saturn (AU, J2000)
	 * @param saturnGeo Saturn from Earth (AU)
	 */
	static double iapetusMagnitude(double[] offset, double[] saturnGeo, double orbitAu) {
		double[] d = unit(saturnGeo);
		double[] east = unit(new double[] {-d[1], d[0], 0.0}); // toward increasing right ascension on the sky
		double k = Math.max(-1.0, Math.min(1.0, dot(offset, east) / orbitAu)); // −1 at western elongation
		return 11.05 + 0.85 * k;
	}

	/** Where a planet appears from the Earth (AU, J2000): VSOP87 for the eight planets, JPL elements for Pluto. */
	static double[] geo(Planets planets, Planet planet, double tt) {
		return planet.body == null ? planets.geoPluto(tt) : planets.geo(planet.body, tt);
	}

	/** Ecliptic longitude (J2000 ecliptic, radians, -π..π) of an equatorial J2000 vector. */
	static double eclipticLongitude(double[] v) {
		double eps = Math.toRadians(23.4392911);
		return Math.atan2(Math.cos(eps) * v[1] + Math.sin(eps) * v[2], v[0]);
	}

	/**
	 * A planet's apparent direction (unit, J2000) on each day from {@code fromDays} to {@code toDays} around
	 * {@code tt}: its path against the stars, with retrograde loops.
	 */
	public static double[][] path(Planets planets, Planet planet, double tt, int fromDays, int toDays) {
		double[][] out = new double[toDays - fromDays + 1][];
		for (int d = fromDays; d <= toDays; d++) {
			out[d - fromDays] = unit(geo(planets, planet, tt + d));
		}
		return out;
	}

	/** The part of {@code toward} perpendicular to the line of sight {@code dir}: which way that is on the sky. */
	static double[] onSky(double[] dir, double[] toward) {
		double[] side = sub(toward, scale(dir, dot(toward, dir)));
		double length = Planets.length(side);
		return length < 1e-12 ? new double[] {0, 0, 1} : scale(side, 1.0 / length);
	}

	private static double perpendicular(double[] v, double[] axisUnit) {
		double[] side = sub(v, scale(axisUnit, dot(v, axisUnit)));
		return Planets.length(side);
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] add(double[] a, double[] b) {
		return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
	}

	static double[] sub(double[] a, double[] b) {
		return Planets.sub(a, b);
	}

	static double[] scale(double[] a, double k) {
		return new double[] {a[0] * k, a[1] * k, a[2] * k};
	}

	static double[] unit(double[] a) {
		return scale(a, 1.0 / Planets.length(a));
	}
}
