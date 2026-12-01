package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import org.jspecify.annotations.Nullable;

/**
 * Glue for the planets (Phase 8): keeps tonight's {@link SolarSystem.Snapshot} up to date with the sky clock.
 *
 * Plain idea: every frame the sky clock gives a date; if it moved more than a moment since last time, ask the
 * planet code where everything is now. The moons move quickly enough (Io circles Jupiter in under two days, and the
 * virtual calendar runs fast) that this happens often, but each update is a fraction of a millisecond.
 */
public final class Planetarium {
	/** Recompute when the virtual date moves more than this (days): ~1.7 virtual seconds. */
	private static final double REFRESH_DAYS = 2.0e-5;

	private static SolarSystem.@Nullable Snapshot snapshot;
	/** Asteroids, comets and spacecraft (Phase 17), refreshed with the planets. */
	private static SmallBodies.@Nullable Snapshot visitors;
	private static double snapshotJd = Double.NaN;

	private Planetarium() {}

	/** Called once per frame with the sky's Julian Day (UT). */
	public static void update(double julianDayUt) {
		Planets planets = SkyData.planets();
		if (planets == null) {
			return;
		}
		if (snapshot == null || Double.isNaN(snapshotJd) || Math.abs(julianDayUt - snapshotJd) > REFRESH_DAYS) {
			double tt = Planets.ttDays(julianDayUt);
			snapshot = SolarSystem.compute(planets, tt);
			visitors = SmallBodies.compute(planets, SkyData.smallBodies(), tt);
			snapshotJd = julianDayUt;
		}
	}

	/** The selected planet's path (unit J2000 directions, one per day, ±90 days), or null. */
	private static double @Nullable [][] path;
	private static SolarSystem.@Nullable Planet pathPlanet;
	private static double pathTt = Double.NaN;
	/** Days before and after tonight on the path. */
	public static final int PATH_DAYS = 90;

	/**
	 * Keeps the path of the selected planet (or none) current: recomputed when the selection changes or the date
	 * moves half a day (181 positions, a few milliseconds).
	 */
	public static void updatePath(SolarSystem.@Nullable Planet planet) {
		Planets planets = SkyData.planets();
		SolarSystem.Snapshot now = snapshot;
		if (planet == null || planets == null || now == null) {
			path = null;
			pathPlanet = null;
			return;
		}
		if (planet != pathPlanet || Double.isNaN(pathTt) || Math.abs(now.ttDays() - pathTt) > 0.5) {
			path = SolarSystem.path(planets, planet, now.ttDays(), -PATH_DAYS, PATH_DAYS);
			pathPlanet = planet;
			pathTt = now.ttDays();
		}
	}

	public static double @Nullable [][] path() {
		return path;
	}

	/** The selected asteroid's or comet's path (Phase 17), like a planet's; spacecraft barely move, so they have none. */
	private static double @Nullable [][] visitorPath;
	private static @Nullable SmallBody visitorPathBody;
	private static double visitorPathTt = Double.NaN;

	public static void updateVisitorPath(@Nullable SmallBody body) {
		Planets planets = SkyData.planets();
		SolarSystem.Snapshot now = snapshot;
		if (body == null || body.kind == SmallBody.Kind.CRAFT || planets == null || now == null) {
			visitorPath = null;
			visitorPathBody = null;
			return;
		}
		if (body != visitorPathBody || Double.isNaN(visitorPathTt) || Math.abs(now.ttDays() - visitorPathTt) > 0.5) {
			visitorPath = SmallBodies.path(planets, SkyData.smallBodies(), body, now.ttDays(), PATH_DAYS, PATH_DAYS);
			visitorPathBody = body;
			visitorPathTt = now.ttDays();
		}
	}

	public static double @Nullable [][] visitorPath() {
		return visitorPath;
	}

	public static @Nullable SmallBody visitorPathBody() {
		return visitorPathBody;
	}

	/** Tonight's asteroids, comets and spacecraft (all of them; see {@link #shows} for the settings), or null. */
	public static SmallBodies.@Nullable Snapshot visitors() {
		return visitors;
	}

	/** Whether the settings show this kind of visitor (Phase 17: each kind can be turned off). */
	public static boolean shows(SmallBody body) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		return switch (body.kind) {
			case ASTEROID -> config.showAsteroids;
			case COMET -> config.showComets;
			case CRAFT -> config.showSpacecraft;
		};
	}

	/** A visitor's view tonight if it's switched on and inside our table's dates, else null. */
	public static SmallBodies.@Nullable View visitor(SmallBody body) {
		SmallBodies.Snapshot v = visitors;
		return v == null || !shows(body) ? null : v.view(body);
	}

	public static SolarSystem.@Nullable Planet pathPlanet() {
		return pathPlanet;
	}

	/** Tonight's planets and moons, or null before the first update. */
	public static SolarSystem.@Nullable Snapshot snapshot() {
		return snapshot;
	}
}
