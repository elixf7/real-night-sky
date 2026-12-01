package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.ConstellationFacts;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.astro.Sun;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import io.github.elixf7.realnightsky.learn.RiseSet;
import io.github.elixf7.realnightsky.learn.SkyIds;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * {@code /nightsky find <name>} (playtest, 2026-11-25: "I do not see Neptune"): says where something is in tonight's sky
 * and puts an arrow on the screen's edge pointing to it, then brackets on it once it's in view. Works for planets,
 * Pluto, the five big moons, the 88 constellations and the named stars. The marker goes away a few seconds after
 * the object has been near the middle of the view, or after five minutes.
 */
public final class SkyFinder {
	/** The locator bar goes away after this long (playtest, 2026-11-26: "after like 30 seconds"). */
	private static final long TIMEOUT_NANOS = 30L * 1_000_000_000L;
	/** "Found" once it's been this close to the middle of the view for this long. */
	private static final double FOUND_RADIANS = Math.toRadians(2.0);
	private static final long FOUND_NANOS = 1_000_000_000L;

	/** What to find: a {@link SolarSystem.Planet}, a {@link SolarSystem.Moon}, a star index, or a constellation index. */
	private record Target(Object what, Component name) {}

	private record ConstellationIndex(int index) {}

	private static @Nullable Target target;
	private static long setNanos;
	private static long nearSinceNanos;
	private static @Nullable Map<String, Object> names;

	private SkyFinder() {}

	/** Everything findable, by lowercase name (built on first use, in the current language). */
	public static Map<String, Object> names() {
		if (names == null) {
			Map<String, Object> map = new LinkedHashMap<>();
			for (SolarSystem.Planet p : SolarSystem.Planet.values()) {
				map.put(Component.translatable("realnightsky.planet." + p.id).getString().toLowerCase(Locale.ROOT), p);
			}
			for (SolarSystem.Moon m : SolarSystem.Moon.values()) {
				map.put(Component.translatable("realnightsky.moon." + m.id).getString().toLowerCase(Locale.ROOT), m);
			}
			// Phase 17: asteroids, comets and spacecraft, by name and by the short names people use.
			for (SmallBody b : SmallBody.values()) {
				map.put(Component.translatable("realnightsky.body." + b.id).getString().toLowerCase(Locale.ROOT), b);
				for (String alias : ALIASES.getOrDefault(b, new String[0])) {
					map.putIfAbsent(alias, b);
				}
			}
			ConstellationCatalog figures = Constellations.catalog();
			if (figures != null) {
				for (int c = 0; c < figures.count(); c++) {
					map.putIfAbsent(Component.translatable("realnightsky.constellation." + figures.abbreviation[c]).getString().toLowerCase(Locale.ROOT),
						new ConstellationIndex(c));
				}
			}
			// Deep-sky objects (Phase 9): by name, and as "m31" / "messier 31" / "ngc 224".
			io.github.elixf7.realnightsky.data.DeepSkyCatalog deepSky = SkyData.deepSky();
			if (deepSky != null) {
				for (io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e : deepSky.entries) {
					map.putIfAbsent(Component.translatable("realnightsky.dso." + e.id()).getString().toLowerCase(Locale.ROOT), e);
					if (e.messier() > 0) {
						map.putIfAbsent("m" + e.messier(), e);
						map.putIfAbsent("messier " + e.messier(), e);
					}
					if (!e.designation().isEmpty()) {
						map.putIfAbsent(e.designation().toLowerCase(Locale.ROOT), e);
					}
					if (e.caldwell() > 0) { // Phase 16: "c46", "caldwell 46"
						map.putIfAbsent("c" + e.caldwell(), e);
						map.putIfAbsent("caldwell " + e.caldwell(), e);
					}
				}
			}
			StarCatalog catalog = SkyData.catalog();
			StarNames starNames = SkyData.names();
			if (catalog != null && starNames != null) {
				for (int i = 0; i < catalog.nakedEyeCount; i++) {
					StarNames.Entry entry = starNames.get(catalog.hip[i]);
					if (entry != null && !entry.proper().isEmpty()) {
						map.putIfAbsent(entry.proper().toLowerCase(Locale.ROOT), Integer.valueOf(i));
					}
				}
			}
			names = map;
		}
		return names;
	}

	/** Other names for the visitors (Phase 17), lowercase. */
	private static final Map<SmallBody, String[]> ALIASES = Map.ofEntries(
		Map.entry(SmallBody.CERES, new String[] {"1 ceres"}),
		Map.entry(SmallBody.VESTA, new String[] {"4 vesta"}),
		Map.entry(SmallBody.PALLAS, new String[] {"2 pallas"}),
		Map.entry(SmallBody.JUNO, new String[] {"3 juno"}),
		Map.entry(SmallBody.ENCKE, new String[] {"encke", "2p", "2p/encke", "encke's comet"}),
		Map.entry(SmallBody.TEMPEL_TUTTLE, new String[] {"tempel-tuttle", "tempel tuttle", "55p", "55p/tempel-tuttle"}),
		Map.entry(SmallBody.HALLEY, new String[] {"halley", "1p", "1p/halley", "comet halley", "halley's comet"}),
		Map.entry(SmallBody.VOYAGER1, new String[] {"voyager1"}),
		Map.entry(SmallBody.VOYAGER2, new String[] {"voyager2"}),
		Map.entry(SmallBody.PIONEER10, new String[] {"pioneer10"}),
		Map.entry(SmallBody.PIONEER11, new String[] {"pioneer11"}),
		Map.entry(SmallBody.NEW_HORIZONS, new String[] {"newhorizons"}),
		Map.entry(SmallBody.JWST, new String[] {"jwst", "webb", "james webb space telescope", "james webb telescope"}));

	/** The Find marker's amethyst, for its pop-up messages (matches the locator bar marker). */
	public static final int MESSAGE_COLOR = 0xC9A8FF;

	/** Whether {@link #find} knows this name (a planet, moon, star, object, constellation or TYC number). */
	public static boolean known(String query) {
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (names().containsKey(q)) {
			return true;
		}
		io.github.elixf7.realnightsky.data.DeepStarCatalog deep = SkyData.deepStars();
		return q.startsWith("tyc") && deep != null && deep.findTycho(q) >= 0;
	}

	/** Display names for command suggestions. */
	public static Iterable<String> suggestions() {
		return names().entrySet().stream().map(e -> displayName(e.getValue(), e.getKey()).getString()).distinct().toList();
	}

	/**
	 * Starts finding something.
	 *
	 * @return a message for the player: where it is, or why it can't be seen
	 */
	public static Component find(String query) {
		Object what = names().get(query.trim().toLowerCase(Locale.ROOT));
		if (what == null && query.trim().toLowerCase(Locale.ROOT).startsWith("tyc")) {
			// Phase 13: a deeper star by its Tycho-2 number ("TYC 4669-731-1"), as its card shows it.
			io.github.elixf7.realnightsky.data.DeepStarCatalog deep = SkyData.deepStars();
			int i = deep == null ? -1 : deep.findTycho(query);
			if (i >= 0) {
				what = new io.github.elixf7.realnightsky.data.DeepStarCatalog.Ref(i);
			}
		}
		if (what == null) {
			return Component.translatable("realnightsky.find.unknown", query);
		}
		Component problem = visitorProblem(what);
		return problem != null ? problem : start(what, displayName(what, query), true);
	}

	/**
	 * Find in sky from the journal (Phase 10), by saved id. Below the horizon it doesn't point anywhere; it only says
	 * when and where to look.
	 *
	 * @return the message for the action bar, or null if the id isn't known
	 */
	public static @Nullable Component findId(String id) {
		return findId(id, null);
	}

	/**
	 * As {@link #findId(String)}, but with a different name on screen and in the message (the device uses "???" for
	 * things you haven't found yet, so finding them doesn't give the answer away).
	 */
	public static @Nullable Component findId(String id, @Nullable Component nameOverride) {
		Object what = whatForId(id);
		if (what == null) {
			return null;
		}
		Component problem = visitorProblem(what);
		return problem != null ? problem : start(what, nameOverride != null ? nameOverride : displayName(what, SkyIds.key(id)), false);
	}

	/**
	 * Why an asteroid, comet or spacecraft can't be found right now (Phase 17): its kind is switched off in the
	 * settings, or the date is outside our map of its path (2025–2045). Null if it can be found.
	 */
	private static @Nullable Component visitorProblem(Object what) {
		if (!(what instanceof SmallBody body)) {
			return null;
		}
		Component name = displayName(body, body.id);
		if (!Planetarium.shows(body)) {
			return Component.translatable("realnightsky.find.visitor_off", name);
		}
		SmallBodies.Snapshot visitors = Planetarium.visitors();
		if (visitors != null && visitors.view(body) == null) {
			return Component.translatable("realnightsky.find.no_path", name);
		}
		return null;
	}

	/** Points at {@code what} and says where it is. */
	private static Component start(Object what, Component name, boolean pointEvenIfBelow) {
		Minecraft minecraft = Minecraft.getInstance();
		Journal.aided(minecraft, journalKey(what));
		target = new Target(what, name);
		setNanos = System.nanoTime();
		nearSinceNanos = 0;
		double[] world = worldDirection();
		if (world == null) {
			return Component.translatable("realnightsky.find.no_sky");
		}
		double altitude = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, world[1]))));
		double azimuth = (Math.toDegrees(Math.atan2(world[0], -world[2])) + 360.0) % 360.0;
		String compass = compass(azimuth);
		if (altitude < 0.0) {
			if (!pointEvenIfBelow) {
				target = null;
			}
			Component when = whenUp(what, name);
			return when != null ? when
				: Component.translatable("realnightsky.find.below", name, String.format(Locale.ROOT, "%.0f", -altitude), compass);
		}
		Component where = Component.translatable("realnightsky.find.where", name, String.format(Locale.ROOT, "%.0f", altitude), compass,
			String.format(Locale.ROOT, "%.0f", azimuth));
		String tip = tip(what);
		return tip == null ? where : where.copy().append(" ").append(Component.translatable(tip));
	}

	/** For something below the horizon: when it's next up after dark, or which season to try. */
	private static @Nullable Component whenUp(Object what, Component name) {
		SkyModel.Sky sky = SkyModel.last();
		double[] d = catalogDirection(what);
		if (sky == null || d == null) {
			return null;
		}
		double ra = RiseSet.ra(d[0], d[1]);
		double dec = RiseSet.dec(d[2]);
		RiseSet.View view = RiseSet.view(ra, dec, sky.latitude(), sky.localSiderealTime(), Sun.rightAscension(sky.julianDay()));
		if (view.neverRises()) {
			return Component.translatable("realnightsky.find.never", name, String.format(Locale.ROOT, "%.0f", Math.toDegrees(sky.latitude())));
		}
		if (view.hoursUntilGood() < 0) {
			// Out of season: how many Minecraft days until it's well placed after dark (playtest, 2026-11-26: real minutes or
			// Minecraft days, never in-game hours), like the device's "Next" row.
			RealNightSkyConfig config = RealNightSkyConfig.get();
			double perDay = SkyClock.daysPerMinecraftDay(config.daysPerYear);
			double jd = sky.julianDay();
			int days = RiseSet.daysUntilVisible(ra, dec, sky.latitude(), sky.localSiderealTime(), Sun.rightAscension(jd),
				k -> Sun.rightAscension(jd + k * perDay), Math.max(1, (int) Math.round(config.daysPerYear)));
			if (days > 0) {
				return Component.translatable(days == 1 ? "realnightsky.find.next_day" : "realnightsky.find.next_days", name, days);
			}
			Component month = Component.translatable("realnightsky.month." + ConstellationFacts.bestMonth(Math.toDegrees(ra) / 15.0));
			return Component.translatable("realnightsky.find.not_tonight", name, month);
		}
		String where = Component.translatable("realnightsky.compass." + RiseSet.compass(view.azimuthWhenGood())).getString();
		if (view.hoursUntilGood() < 1.0) {
			return Component.translatable("realnightsky.find.soon", name, where);
		}
		// In real time: the sky's hours pass 72 times faster than ours (a Minecraft day is 20 minutes).
		return Component.translatable("realnightsky.find.rises", name, io.github.elixf7.realnightsky.learn.GameTime.realTime(view.hoursUntilGood()), where);
	}

	/** What {@link Journal#idOf} understands: constellations by abbreviation, everything else as is. */
	private static Object journalKey(Object what) {
		if (what instanceof ConstellationIndex(int c)) {
			ConstellationCatalog figures = Constellations.catalog();
			return figures == null ? what : figures.abbreviation[c];
		}
		return what;
	}

	/** The thing a journal id stands for (a star index, planet, moon, deep-sky entry or constellation), or null. */
	public static @Nullable Object whatForId(String id) {
		SkyIds.Kind kind = SkyIds.kind(id);
		if (kind == null) {
			return null;
		}
		String key = SkyIds.key(id);
		switch (kind) {
			case PLANET -> {
				for (SolarSystem.Planet p : SolarSystem.Planet.values()) {
					if (p.id.equalsIgnoreCase(key)) {
						return p;
					}
				}
			}
			case MOON -> {
				for (SolarSystem.Moon m : SolarSystem.Moon.values()) {
					if (m.id.equalsIgnoreCase(key)) {
						return m;
					}
				}
			}
			case DEEP_SKY -> {
				io.github.elixf7.realnightsky.data.DeepSkyCatalog deepSky = SkyData.deepSky();
				return deepSky == null ? null : deepSky.byId(key);
			}
			case ASTEROID, COMET, CRAFT -> {
				return SmallBody.byId(key);
			}
			case CONSTELLATION -> {
				ConstellationCatalog figures = Constellations.catalog();
				int c = figures == null ? -1 : figures.indexOf(key);
				return c < 0 ? null : new ConstellationIndex(c);
			}
			case STAR -> {
				StarCatalog catalog = SkyData.catalog();
				int hip = SkyIds.hip(id);
				int hd = SkyIds.hd(id); // Phase 17: star:hd93308 (Eta Carinae has no HIP number)
				if (catalog != null && (hip != 0 || hd != 0)) {
					for (int i = 0; i < catalog.count; i++) {
						if (hip != 0 ? catalog.hip[i] == hip : catalog.hip[i] == 0 && catalog.hd[i] == hd) {
							return Integer.valueOf(i);
						}
					}
				}
			}
		}
		return null;
	}

	/** Stops finding. */
	public static void clear() {
		target = null;
	}

	/** Called every client tick: clears the marker once it's found or timed out. */
	public static void tick(Minecraft minecraft) {
		if (target == null) {
			return;
		}
		long now = System.nanoTime();
		if (now - setNanos > TIMEOUT_NANOS) {
			target = null;
			return;
		}
		double[] world = worldDirection();
		if (world == null) {
			return;
		}
		Vector3fc look = minecraft.gameRenderer.mainCamera().forwardVector();
		double cos = look.x() * world[0] + look.y() * world[1] + look.z() * world[2];
		if (Math.acos(Math.max(-1.0, Math.min(1.0, cos))) < FOUND_RADIANS) {
			if (nearSinceNanos == 0) {
				nearSinceNanos = now;
			} else if (now - nearSinceNanos > FOUND_NANOS) {
				target = null;
			}
		} else {
			nearSinceNanos = 0;
		}
	}

	/** What's being found (a planet, moon, star index, SmallBody, ...), or null. */
	public static @Nullable Object target() {
		Target t = target;
		return t == null ? null : t.what();
	}

	/** The target's name, or null if nothing is being found. */
	public static @Nullable Component name() {
		return target == null ? null : target.name();
	}

	/** Where the target is right now (unit, world axes), or null. */
	public static double @Nullable [] worldDirection() {
		Target t = target;
		SkyModel.Sky sky = SkyModel.last();
		if (t == null || sky == null) {
			return null;
		}
		Mat3 toWorld = sky.equatorialToWorld();
		double[] d = catalogDirection(t.what());
		return d == null ? null : toWorld.apply(d[0], d[1], d[2]);
	}

	public static double @Nullable [] catalogDirection(Object what) {
		if (what instanceof SmallBody body) {
			SmallBodies.View view = Planetarium.visitor(body);
			return view == null ? null : view.direction();
		}
		SolarSystem.Snapshot snapshot = Planetarium.snapshot();
		if (what instanceof SolarSystem.Planet planet) {
			return snapshot == null ? null : snapshot.planet(planet).direction();
		}
		if (what instanceof SolarSystem.Moon moon) {
			if (snapshot == null) {
				return null;
			}
			for (SolarSystem.MoonView view : snapshot.moons()) {
				if (view.moon() == moon) {
					return view.direction();
				}
			}
			return null;
		}
		if (what instanceof Integer star) {
			StarCatalog catalog = SkyData.catalog();
			return catalog == null ? null : new double[] {catalog.x[star], catalog.y[star], catalog.z[star]};
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepStarCatalog.Ref(int i)) {
			io.github.elixf7.realnightsky.data.DeepStarCatalog deep = SkyData.deepStars();
			return deep == null ? null : new double[] {deep.x[i], deep.y[i], deep.z[i]};
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e) {
			return e.direction();
		}
		if (what instanceof ConstellationIndex(int c)) {
			ConstellationCatalog figures = Constellations.catalog();
			if (figures == null) {
				return null;
			}
			double x = 0, y = 0, z = 0;
			for (int s = figures.first[c]; s < figures.first[c + 1]; s++) {
				x += figures.ax[s] + figures.bx[s];
				y += figures.ay[s] + figures.by[s];
				z += figures.az[s] + figures.bz[s];
			}
			double length = Math.sqrt(x * x + y * y + z * z);
			return length == 0 ? null : new double[] {x / length, y / length, z / length};
		}
		return null;
	}

	private static Component displayName(Object what, String fallback) {
		if (what instanceof SolarSystem.Planet planet) {
			return Component.translatable("realnightsky.planet." + planet.id);
		}
		if (what instanceof SolarSystem.Moon moon) {
			return Component.translatable("realnightsky.moon." + moon.id);
		}
		if (what instanceof SmallBody body) {
			return Component.translatable("realnightsky.body." + body.id);
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e) {
			return Component.translatable("realnightsky.dso." + e.id());
		}
		if (what instanceof ConstellationIndex(int c)) {
			ConstellationCatalog figures = Constellations.catalog();
			return figures == null ? Component.literal(fallback) : Component.translatable("realnightsky.constellation." + figures.abbreviation[c]);
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepStarCatalog.Ref(int i)) {
			io.github.elixf7.realnightsky.data.DeepStarCatalog deep = SkyData.deepStars();
			String tycho = deep == null ? null : deep.tychoName(i);
			return Component.literal(tycho == null ? fallback : tycho);
		}
		if (what instanceof Integer star) {
			StarCatalog catalog = SkyData.catalog();
			StarNames starNames = SkyData.names();
			StarNames.Entry entry = catalog == null || starNames == null ? null : starNames.get(catalog.hip[star]);
			return Component.literal(entry == null ? fallback : entry.proper());
		}
		return Component.literal(fallback);
	}

	/** A hint for things you can't see with your eyes alone. */
	private static @Nullable String tip(Object what) {
		if (what == SolarSystem.Planet.PLUTO) {
			return "realnightsky.find.tip_pluto";
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry e) {
			return e.nakedEye() ? "realnightsky.find.tip_dark_sky" : "realnightsky.find.tip_spyglass";
		}
		if (what == SolarSystem.Planet.NEPTUNE || what instanceof SolarSystem.Moon) {
			return "realnightsky.find.tip_spyglass";
		}
		if (what instanceof io.github.elixf7.realnightsky.data.DeepStarCatalog.Ref) {
			return "realnightsky.find.tip_deep_star";
		}
		if (what instanceof SmallBody body) {
			if (body.kind == SmallBody.Kind.CRAFT) {
				return body.estimated() ? "realnightsky.find.tip_jwst" : "realnightsky.find.tip_craft";
			}
			SmallBodies.View view = Planetarium.visitor(body);
			return view != null && view.magnitude() <= 6.0 ? "realnightsky.find.tip_visitor_eye" : "realnightsky.find.tip_visitor";
		}
		return null;
	}

	private static String compass(double azimuth) {
		String[] points = {"north", "north-northeast", "northeast", "east-northeast", "east", "east-southeast", "southeast",
			"south-southeast", "south", "south-southwest", "southwest", "west-southwest", "west", "west-northwest", "northwest",
			"north-northwest"};
		return points[(int) Math.round(azimuth / 22.5) % 16];
	}
}
