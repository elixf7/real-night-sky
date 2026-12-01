package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.Journal;
import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.ConstellationFacts;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.astro.StarFacts;
import io.github.elixf7.realnightsky.astro.Sun;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import io.github.elixf7.realnightsky.learn.PlanetPlate;
import io.github.elixf7.realnightsky.learn.Progress;
import io.github.elixf7.realnightsky.learn.RiseSet;
import io.github.elixf7.realnightsky.learn.SkyIds;
import io.github.elixf7.realnightsky.learn.Sketch;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * What the sky device shows (Phase 10, D-022 "sky device"), worked out once when it opens: tonight's targets, when
 * each found object is up tonight, the galleries, the stats and each object's page. No drawing here; see
 * {@link DeviceScreen}.
 *
 * Plain idea: everything is about tonight. "Tonight" is the dark window of the current night (or the next one, by
 * day): from when Minecraft's sun is 6° down at dusk to the same at dawn. For each object we know where in that window
 * it's well up (the green part of its dusk-to-dawn bar), or how many Minecraft days until it is.
 */
final class DeviceModel {
	enum Category {
		CONSTELLATIONS("realnightsky.journal.constellations", "object/constellation", SkyIds.Kind.CONSTELLATION),
		STARS("realnightsky.journal.stars", "object/star_white", SkyIds.Kind.STAR),
		PLANETS("realnightsky.journal.planets", "object/planet_jupiter", SkyIds.Kind.PLANET),
		DEEP_SKY("realnightsky.journal.deep_sky", "object/galaxy", SkyIds.Kind.DEEP_SKY);

		final String nameKey;
		final String icon;
		final SkyIds.Kind kind;

		Category(String nameKey, String icon, SkyIds.Kind kind) {
			this.nameKey = nameKey;
			this.icon = icon;
			this.kind = kind;
		}
	}

	/**
	 * Gallery tabs (Phase 16, playtest 2026-11-27: "tabs that can sort the objects by type", and a "major stars" tab so the
	 * star page isn't cluttered). Deep sky: by type, then the two classic checklists. Stars: the ~90 bright named stars
	 * first, then every named star and three kinds of star.
	 */
	enum Filter {
		ALL(Category.DEEP_SKY, "all"), GALAXIES(Category.DEEP_SKY, "galaxies"), NEBULAE(Category.DEEP_SKY, "nebulae"),
		CLUSTERS(Category.DEEP_SKY, "clusters"), MESSIER(Category.DEEP_SKY, "messier"), CALDWELL(Category.DEEP_SKY, "caldwell"),
		MAJOR(Category.STARS, "major"), NAMED(Category.STARS, "named"), GIANTS(Category.STARS, "giants"),
		VARIABLES(Category.STARS, "variables"), DOUBLES(Category.STARS, "doubles"),
		PLANETS_AND_MOONS(Category.PLANETS, "planets_and_moons"), SMALL_BODIES(Category.PLANETS, "small_bodies"),
		SPACECRAFT(Category.PLANETS, "spacecraft");

		/** Named stars at least this bright are "major" (about 90 stars: the ones people know by name). */
		static final float MAJOR_MAGNITUDE = 2.5F;

		final Category category;
		final String key;

		Filter(Category category, String key) {
			this.category = category;
			this.key = key;
		}

		String nameKey() {
			return "realnightsky.journal.filter." + key;
		}

		/** The tabs a category shows (none for constellations); the first is the default. */
		static List<Filter> of(Category c) {
			List<Filter> out = new ArrayList<>();
			for (Filter f : values()) {
				if (f.category == c) {
					out.add(f);
				}
			}
			return out;
		}
	}

	/** When an object is up: green parts of tonight's bar, or Minecraft days until it's back (-1: not this year). */
	record When(List<double[]> segments, int daysUntil, boolean neverHere, double altitude, double azimuth) {
		boolean upNow(double now) {
			if (altitude < RiseSet.GOOD_ALTITUDE_DEGREES || now < 0 || now > 1) {
				return false;
			}
			for (double[] s : segments) {
				if (now >= s[0] && now <= s[1]) {
					return true;
				}
			}
			return false;
		}
	}

	/** A suggested target on the Tonight tab. */
	record Target(String id, boolean found, String icon, Component name, Component hint, int difficulty, boolean spyglass,
		boolean revisit, int familiarity, When when) {}

	/** A tile in a gallery: a picture (thumbnail or sprite) and a name. */
	record Tile(String id, boolean found, Component name, @Nullable Sketch picture, @Nullable String sprite) {}

	/**
	 * An object's page. {@code about} is its Story: one connected passage, shown under the overview (playtest, 2026-11-26);
	 * {@code facts} is every rotating fact and myth for it, as one scrolling list.
	 */
	record Detail(String id, Sketch plate, Component title, @Nullable Component subtitle, int familiarity, List<Component[]> rows,
		When when, List<Tile> companions, @Nullable Component facts, @Nullable Component about) {}

	/** A night in the log, with what was found. */
	record LogNight(Component header, Component right, List<Tile> finds) {}

	private final boolean revealAll = RealNightSkyConfig.get().atlasRevealAll;
	final Progress progress;
	final @Nullable ConstellationCatalog figures;
	final @Nullable StarCatalog stars;
	final @Nullable StarNames names;
	final @Nullable DeepSkyCatalog deepSky;
	final SkyModel.@Nullable Sky sky;
	/** Tonight's dark window in in-game hours from now, and where "now" falls in it (0..1; below 0 = before dusk). */
	final double[] window;
	final double now;
	final List<Target> targets = new ArrayList<>();
	private final Minecraft minecraft;
	private final Map<Integer, Integer> starIndexByHip = new HashMap<>();
	private final Set<Integer> foundHips = new HashSet<>();
	private final Map<String, When> whenCache = new HashMap<>();
	private final double sunRa;

	DeviceModel(Minecraft minecraft) {
		this.minecraft = minecraft;
		this.progress = Journal.progress();
		this.figures = Constellations.catalog();
		this.stars = SkyData.catalog();
		this.names = SkyData.names();
		this.deepSky = SkyData.deepSky();
		this.sky = SkyModel.last();
		if (stars != null) {
			for (int i = 0; i < stars.count; i++) {
				if (stars.hip[i] != 0) {
					starIndexByHip.putIfAbsent(stars.hip[i], i);
				}
			}
		}
		for (String id : progress.found(SkyIds.Kind.STAR)) {
			foundHips.add(SkyIds.hip(id));
		}
		sunRa = sky == null ? 0 : Sun.rightAscension(sky.julianDay());
		window = sky == null ? new double[] {0, 12} : RiseSet.darkWindow(sky.localSiderealTime(), sunRa);
		now = -window[0] / (window[1] - window[0]);
		buildTargets();
	}

	// ---------------------------------------------------------------- when

	When when(String id) {
		return whenCache.computeIfAbsent(id, this::computeWhen);
	}

	private When computeWhen(String id) {
		Object what = SkyFinder.whatForId(id);
		double[] d = what == null ? null : SkyFinder.catalogDirection(what);
		if (d == null || sky == null) {
			return new When(List.of(), -1, false, -90, 0);
		}
		double ra = RiseSet.ra(d[0], d[1]), dec = RiseSet.dec(d[2]);
		RiseSet.View view = RiseSet.view(ra, dec, sky.latitude(), sky.localSiderealTime(), sunRa);
		List<double[]> segments = RiseSet.upSegments(ra, dec, sky.latitude(), sky.localSiderealTime(), window);
		int days = 0;
		if (segments.isEmpty() && !view.neverRises()) {
			RealNightSkyConfig config = RealNightSkyConfig.get();
			double perDay = SkyClock.daysPerMinecraftDay(config.daysPerYear);
			double jd = sky.julianDay();
			days = RiseSet.daysUntilVisible(ra, dec, sky.latitude(), sky.localSiderealTime(), sunRa,
				k -> Sun.rightAscension(jd + k * perDay), Math.max(1, (int) Math.round(config.daysPerYear)));
		}
		return new When(segments, days, view.neverRises(), view.altitudeDegrees(), view.azimuthDegrees());
	}

	/** Real seconds per in-game hour: a Minecraft day (24 in-game hours) lasts 20 real minutes. */
	static final double REAL_SECONDS_PER_GAME_HOUR = 50.0;

	/**
	 * In-game hours from now until it's next well placed after dark: later tonight, the next night, or in some days.
	 * Negative if it never is (from this latitude, this year).
	 */
	double hoursUntilNext(When w) {
		double length = window[1] - window[0];
		for (double[] s : w.segments()) {
			double start = window[0] + s[0] * length;
			if (start > 0) {
				return start;
			}
		}
		if (!w.segments().isEmpty()) {
			return window[0] + w.segments().get(0)[0] * length + 24.0; // tonight's chance has passed: the next night
		}
		if (w.daysUntil() > 0) {
			return w.daysUntil() * 24.0 + Math.max(0, window[0]);
		}
		return -1;
	}

	/**
	 * "E 34°" when it's up now; otherwise the next viewing in Minecraft days and real time ("in 6 min",
	 * "in 3 days · 1 h"); "never here" from latitudes where it never rises (playtest, 2026-11-26: no "later"/"earlier").
	 */
	Component whenText(When w) {
		if (w.upNow(now)) {
			return Component.literal(compassShort(w.azimuth()) + " " + Math.round(w.altitude()) + "°");
		}
		if (w.neverHere()) {
			return Component.translatable("realnightsky.device.never_here");
		}
		double hours = hoursUntilNext(w);
		if (hours < 0) {
			return Component.translatable("realnightsky.device.not_this_year");
		}
		Component real = realTime(hours);
		int days = (int) Math.floor(hours / 24.0);
		if (days < 1) {
			return Component.translatable("realnightsky.device.in_real", real);
		}
		return Component.translatable(days == 1 ? "realnightsky.device.in_one_day" : "realnightsky.device.in_days_real", days, real);
	}

	/** Real time for in-game hours: "<1 min", "7 min", "3 h". */
	static Component realTime(double gameHours) {
		return io.github.elixf7.realnightsky.learn.GameTime.realTime(gameHours);
	}

	/** The row label for {@link #whenText}: "Now" when it's up, else "Next". */
	Component whenLabel(When w) {
		return Component.translatable(w.upNow(now) ? "realnightsky.journal.row_now" : "realnightsky.device.row_next");
	}

	static String compassShort(double azimuth) {
		return Component.translatable("realnightsky.compass_short." + RiseSet.compass(azimuth)).getString();
	}

	// ---------------------------------------------------------------- Tonight's targets

	private void buildTargets() {
		if (sky == null) {
			return;
		}
		List<Target> fresh = new ArrayList<>();
		List<Target> priority = new ArrayList<>();
		// Constellations not found yet, well placed tonight.
		if (figures != null) {
			for (int c = 0; c < figures.count(); c++) {
				String id = SkyIds.constellation(figures.abbreviation[c]);
				if (progress.has(id)) {
					continue;
				}
				When w = when(id);
				if (w.segments().isEmpty() || w.altitude() < -30) {
					continue;
				}
				double brightest = 99;
				for (int s = figures.first[c]; s < figures.first[c + 1]; s++) {
					brightest = Math.min(brightest, Math.min(figures.amag[s], figures.bmag[s]));
				}
				int difficulty = brightest < 1.0 ? 1 : brightest < 2.6 ? 2 : 3;
				fresh.add(new Target(id, false, "constellation", unknown(), neighborHint(c), difficulty, false, false, 0, w));
			}
		}
		// The brightest named stars.
		if (stars != null && names != null) {
			for (int i = 0; i < stars.nakedEyeCount && stars.mag[i] < 1.6; i++) {
				StarNames.Entry entry = names.get(stars.hip[i]);
				String id = SkyIds.star(stars.hip[i]);
				if (entry == null || entry.proper().isEmpty() || progress.has(id) || when(id).segments().isEmpty()) {
					continue;
				}
				StarDescriber.Card card = StarDescriber.describe(stars, i, names, java.time.Year.now().getValue());
				Component hint = Component.literal(CardDrawing.component(card.type()).getString().toLowerCase(Locale.ROOT));
				fresh.add(new Target(id, false, card.icon(), unknown(), hint, 1, false, false, 0, when(id)));
			}
		}
		// Planets you haven't found, up tonight.
		for (SolarSystem.Planet p : SolarSystem.Planet.values()) {
			String id = SkyIds.planet(p.id);
			if (p == SolarSystem.Planet.PLUTO || progress.has(id) || when(id).segments().isEmpty()) {
				continue;
			}
			boolean faint = p == SolarSystem.Planet.URANUS || p == SolarSystem.Planet.NEPTUNE;
			int difficulty = faint || p == SolarSystem.Planet.MERCURY ? 3 : p == SolarSystem.Planet.MARS || p == SolarSystem.Planet.SATURN ? 2 : 1;
			fresh.add(new Target(id, false, "planet_" + p.id, unknown(), Component.translatable("realnightsky.journal.hint_planet." + p.kind), difficulty,
				faint, false, 0, when(id)));
		}
		for (SmallBody body : SmallBody.values()) {
			if (!visibleTonight(body)) {
				continue;
			}
			String id = body.skyId();
			boolean found = progress.has(id);
			boolean scoped = Planetarium.visitor(body).magnitude() > 6.5;
			Target target = new Target(id, found, body.icon, found ? displayName(id) : unknown(),
				Component.translatable("realnightsky.card.visitor." + body.kind.name().toLowerCase(Locale.ROOT)),
				scoped ? 3 : 2, scoped, found, progress.familiarity(id), when(id));
			// Comets and unusually bright asteroids are brief opportunities, even if you've seen them before.
			if (body.kind == SmallBody.Kind.COMET || !scoped) {
				priority.add(target);
			} else {
				fresh.add(target);
			}
		}
		// Deep-sky objects: the naked-eye ones and the brightest spyglass ones.
		if (deepSky != null) {
			for (DeepSkyCatalog.Entry e : deepSky.entries) {
				String id = SkyIds.deepSky(e.id());
				if (progress.has(id) || (!e.nakedEye() && e.magnitude() > 6.5F) || when(id).segments().isEmpty()) {
					continue;
				}
				int difficulty = e.nakedEye() && e.magnitude() < 4.0F ? 2 : 3;
				Component hint = Component.translatable("realnightsky.device.hint_in", Component.translatable("realnightsky.constellation." + constellationCode(e.constellation())));
				fresh.add(new Target(id, false, e.kind().icon, unknown(), hint, difficulty, !e.nakedEye(), false, 0, when(id)));
			}
		}
		// Things to go back to: planets with moons still to find, and found objects not yet known by heart.
		List<Target> back = new ArrayList<>();
		for (SolarSystem.Planet p : SolarSystem.Planet.values()) {
			String id = SkyIds.planet(p.id);
			if (!progress.has(id) || when(id).segments().isEmpty()) {
				continue;
			}
			int missing = 0;
			for (SolarSystem.Moon m : SolarSystem.Moon.values()) {
				if (m.planet == p && !progress.has(SkyIds.moon(m.id))) {
					missing++;
				}
			}
			if (missing > 0) {
				back.add(new Target(id, true, "planet_" + p.id, displayName(id), Component.translatable("realnightsky.device.hint_moons", missing), 2, true, true,
					progress.familiarity(id), when(id)));
			}
		}
		for (String id : progress.found(SkyIds.Kind.CONSTELLATION)) {
			if (progress.familiarity(id) < 3 && !when(id).segments().isEmpty()) {
				back.add(new Target(id, true, "constellation", displayName(id), Component.translatable(progress.nights(id) == 1 ? "realnightsky.device.hint_once" : "realnightsky.device.hint_again", progress.nights(id)), 1,
					false, true, progress.familiarity(id), when(id)));
			}
		}
		targets.addAll(selectTargets(priority, fresh, back, now));
	}

	static List<Target> selectTargets(List<Target> priority, List<Target> fresh, List<Target> back, double now) {
		int limit = 8;
		List<Target> targets = new ArrayList<>(limit);
		// Give brief opportunities the front slots before applying the regular mix of targets.
		Comparator<Target> order = Comparator.<Target>comparingInt(t -> t.when().upNow(now) ? 0 : 1).thenComparingInt(Target::difficulty);
		priority.stream().sorted(order).limit(limit).forEach(targets::add);
		fresh = fresh.stream().sorted(order).toList();
		back = back.stream().sorted(order).toList();
		Map<String, Integer> perKind = new HashMap<>();
		int[] caps = {3, 2, 2, 2}; // constellations, stars, planets, deep sky
		int wantBack = Math.min(limit - targets.size(), Math.min(2, back.size()));
		for (Target t : fresh) {
			if (targets.size() >= limit - wantBack) {
				break;
			}
			SkyIds.Kind kind = SkyIds.kind(t.id());
			int cap = switch (kind) {
				case CONSTELLATION -> caps[0];
				case STAR -> caps[1];
				case PLANET, ASTEROID, COMET -> caps[2];
				default -> caps[3];
			};
			int used = perKind.getOrDefault(kind.name(), 0);
			if (used < cap) {
				targets.add(t);
				perKind.put(kind.name(), used + 1);
			}
		}
		for (Target t : back) {
			if (targets.size() >= limit) {
				break;
			}
			targets.add(t);
		}
		for (Target t : fresh) {
			if (targets.size() >= limit) {
				break;
			}
			if (!targets.contains(t)) {
				targets.add(t);
			}
		}
		return targets;
	}

	private boolean visibleTonight(SmallBody body) {
		if (body.kind == SmallBody.Kind.CRAFT || !Planetarium.shows(body)) {
			return false;
		}
		var visitor = Planetarium.visitor(body);
		return visitor != null && visitor.magnitude() <= 10.5 && !when(body.skyId()).segments().isEmpty();
	}

	private static Component unknown() {
		return Component.literal("???");
	}

	// ---------------------------------------------------------------- galleries

	/** Found objects of a category that are up tonight (or soonest back), up-now first. */
	List<Tile> upTonight(Category category, int max) {
		List<String> ids = found(category);
		if (category == Category.PLANETS) {
			for (SmallBody body : SmallBody.values()) {
				if (progress.has(body.skyId()) && visibleTonight(body)) {
					ids.add(body.skyId());
				}
			}
		}
		if (category == Category.STARS) {
			ids.removeIf(id -> !named(id)); // the strip shows named stars, like the gallery
		}
		ids.sort(Comparator.<String>comparingInt(id -> when(id).upNow(now) ? 0 : when(id).segments().isEmpty() ? 2 : 1)
			.thenComparingDouble(id -> when(id).segments().isEmpty() ? when(id).daysUntil() : when(id).segments().get(0)[0]));
		List<Tile> out = new ArrayList<>();
		for (String id : ids) {
			if (out.size() >= max) {
				break;
			}
			out.add(tile(id, true));
		}
		return out;
	}

	private List<String> found(Category category) {
		List<String> ids = new ArrayList<>(progress.found(category.kind));
		if (category == Category.PLANETS) {
			ids.addAll(progress.found(SkyIds.Kind.MOON));
		}
		return ids;
	}

	/** Every object in the category, found first (by name), then the rest as silhouettes. */
	/** A tab's gallery: the objects in it, found ones first (or in catalog order for Messier and Caldwell). */
	List<Tile> gallery(Category category, @Nullable Filter filter) {
		if (filter == null || filter == Filter.ALL || filter == Filter.NAMED) {
			return gallery(category);
		}
		List<String> ids = filteredIds(filter);
		List<Tile> out = new ArrayList<>();
		if (filter == Filter.MESSIER || filter == Filter.CALDWELL || filter == Filter.PLANETS_AND_MOONS) {
			for (String id : ids) {
				out.add(tile(id, canRead(id))); // a checklist: in number order, found or not
			}
		} else {
			addSorted(out, ids);
		}
		return out;
	}

	/** How many of a tab's objects are found. */
	int foundCount(Category category, @Nullable Filter filter) {
		if (filter == null || filter == Filter.ALL || filter == Filter.NAMED) {
			return foundCount(category);
		}
		int n = 0;
		for (String id : filteredIds(filter)) {
			if (progress.has(id)) {
				n++;
			}
		}
		return n;
	}

	int total(Category category, @Nullable Filter filter) {
		return filter == null || filter == Filter.ALL || filter == Filter.NAMED ? total(category) : filteredIds(filter).size();
	}

	private final java.util.Map<Filter, List<String>> filtered = new java.util.EnumMap<>(Filter.class);

	/** The ids in a tab (worked out once per opening of the device). */
	private List<String> filteredIds(Filter filter) {
		return filtered.computeIfAbsent(filter, f -> {
			List<String> ids = new ArrayList<>();
			if (f == Filter.PLANETS_AND_MOONS) {
				for (SolarSystem.Planet planet : SolarSystem.Planet.values()) {
					ids.add(SkyIds.planet(planet.id));
				}
				for (SolarSystem.Moon moon : SolarSystem.Moon.values()) {
					ids.add(SkyIds.moon(moon.id));
				}
			} else if (f == Filter.SPACECRAFT || f == Filter.SMALL_BODIES) {
				for (SmallBody visitor : SmallBody.values()) {
					if ((visitor.kind == SmallBody.Kind.CRAFT) == (f == Filter.SPACECRAFT)) {
						ids.add(visitor.skyId());
					}
				}
			} else if (f.category == Category.DEEP_SKY && deepSky != null) {
				List<DeepSkyCatalog.Entry> list = new ArrayList<>(deepSky.entries);
				if (f == Filter.MESSIER) {
					list.removeIf(e -> e.messier() == 0);
					list.sort(Comparator.comparingInt(DeepSkyCatalog.Entry::messier));
				} else if (f == Filter.CALDWELL) {
					list.removeIf(e -> e.caldwell() == 0);
					list.sort(Comparator.comparingInt(DeepSkyCatalog.Entry::caldwell));
				} else {
					list.removeIf(e -> !inFilter(f, e));
					list.sort(Comparator.comparingDouble(e -> Float.isNaN(e.cardMagnitude()) ? e.magnitude() : e.cardMagnitude()));
				}
				for (DeepSkyCatalog.Entry e : list) {
					ids.add(SkyIds.deepSky(e.id()));
				}
			} else if (f.category == Category.STARS && stars != null && names != null) {
				Set<Integer> seen = new HashSet<>();
				for (int i = 0; i < stars.nakedEyeCount; i++) {
					StarNames.Entry entry = names.get(stars.hip[i]);
					if (entry != null && !entry.proper().isEmpty() && seen.add(stars.hip[i]) && inFilter(f, i)) {
						ids.add(SkyIds.star(stars.hip[i]));
					}
				}
			}
			return ids;
		});
	}

	private static boolean inFilter(Filter f, DeepSkyCatalog.Entry e) {
		return switch (f) {
			case GALAXIES -> e.kind() == DeepSkyCatalog.Kind.GALAXY;
			case NEBULAE -> e.kind() == DeepSkyCatalog.Kind.NEBULA || e.kind() == DeepSkyCatalog.Kind.PLANETARY_NEBULA
				|| e.kind() == DeepSkyCatalog.Kind.DARK_NEBULA;
			case CLUSTERS -> e.kind() == DeepSkyCatalog.Kind.OPEN_CLUSTER || e.kind() == DeepSkyCatalog.Kind.GLOBULAR_CLUSTER
				|| e.kind() == DeepSkyCatalog.Kind.STARS;
			default -> true;
		};
	}

	private boolean inFilter(Filter f, int i) {
		StarCatalog c = stars;
		if (c == null) {
			return false;
		}
		return switch (f) {
			case MAJOR -> c.mag[i] <= Filter.MAJOR_MAGNITUDE;
			case GIANTS -> c.luminosityClass[i] >= 1 && c.luminosityClass[i] <= 4; // hypergiants to giants
			case VARIABLES -> (c.flags[i] & StarCatalog.FLAG_VARIABLE) != 0;
			case DOUBLES -> (c.flags[i] & StarCatalog.FLAG_MULTIPLE) != 0;
			default -> true;
		};
	}

	List<Tile> gallery(Category category) {
		List<Tile> out = new ArrayList<>();
		switch (category) {
			case CONSTELLATIONS -> {
				if (figures != null) {
					List<String> ids = new ArrayList<>();
					for (String a : figures.abbreviation) {
						ids.add(SkyIds.constellation(a));
					}
					addSorted(out, ids);
				}
			}
			case STARS -> {
				if (stars != null && names != null) {
					List<String> ids = new ArrayList<>();
					Set<Integer> seen = new HashSet<>();
					for (int i = 0; i < stars.nakedEyeCount; i++) {
						StarNames.Entry entry = names.get(stars.hip[i]);
						if (entry != null && !entry.proper().isEmpty() && seen.add(stars.hip[i])) {
							ids.add(SkyIds.star(stars.hip[i]));
						}
					}
					addSorted(out, ids);
				}
			}
			case PLANETS -> out.addAll(gallery(category, Filter.PLANETS_AND_MOONS));
			case DEEP_SKY -> {
				if (deepSky != null) {
					List<String> ids = new ArrayList<>();
					for (DeepSkyCatalog.Entry e : deepSky.entries) {
						ids.add(SkyIds.deepSky(e.id()));
					}
					addSorted(out, ids);
				}
			}
		}
		return out;
	}

	private void addSorted(List<Tile> out, List<String> ids) {
		List<String> found = new ArrayList<>(), missing = new ArrayList<>();
		for (String id : ids) {
			(canRead(id) ? found : missing).add(id);
		}
		found.sort(Comparator.comparing(id -> displayName(id).getString().toLowerCase(Locale.ROOT)));
		for (String id : found) {
			out.add(tile(id, true));
		}
		for (String id : missing) {
			out.add(tile(id, false));
		}
	}

	boolean canRead(String id) {
		return revealAll || progress.has(id);
	}

	int foundCount(Category category) {
		return switch (category) {
			case CONSTELLATIONS -> progress.count(SkyIds.Kind.CONSTELLATION);
			case STARS -> (int) progress.found(SkyIds.Kind.STAR).stream().filter(this::named).count();
			case PLANETS -> foundCount(category, Filter.PLANETS_AND_MOONS) + foundCount(category, Filter.SMALL_BODIES)
				+ foundCount(category, Filter.SPACECRAFT);
			case DEEP_SKY -> progress.count(SkyIds.Kind.DEEP_SKY);
		};
	}

	int total(Category category) {
		return switch (category) {
			case CONSTELLATIONS -> figures == null ? 88 : figures.count();
			case STARS -> namedStarTotal();
			case PLANETS -> total(category, Filter.PLANETS_AND_MOONS) + SmallBody.values().length;
			case DEEP_SKY -> deepSky == null ? 0 : deepSky.entries.size();
		};
	}

	private boolean named(String starId) {
		StarNames.Entry entry = names == null ? null : names.get(SkyIds.hip(starId));
		return entry != null && !entry.proper().isEmpty();
	}

	private int namedStarTotal() {
		if (stars == null || names == null) {
			return 0;
		}
		Set<Integer> hips = new HashSet<>();
		for (int i = 0; i < stars.count; i++) {
			StarNames.Entry entry = names.get(stars.hip[i]);
			if (entry != null && !entry.proper().isEmpty()) {
				hips.add(stars.hip[i]);
			}
		}
		return hips.size();
	}

	/** A tile: thumbnails for constellations and planets/moons, the object icon for stars and deep sky. */
	Tile tile(String id, boolean found) {
		SkyIds.Kind kind = SkyIds.kind(id);
		Component name = found ? displayName(id) : unknown();
		if (kind == SkyIds.Kind.CONSTELLATION && figures != null) {
			return new Tile(id, found, name, constellationThumb(figures.indexOf(SkyIds.key(id)), 22, found), null);
		}
		if (kind == SkyIds.Kind.PLANET || kind == SkyIds.Kind.MOON) {
			String key = SkyIds.key(id);
			return new Tile(id, found, name, PlanetPlate.paint(key, key.equals("saturn") ? 5 : 9, 0.3), null);
		}
		if (kind == SkyIds.Kind.STAR && stars != null) {
			Integer index = starIndexByHip.get(SkyIds.hip(id));
			String icon = index == null ? "star_white" : StarDescriber.describe(stars, index, names, java.time.Year.now().getValue()).icon();
			return new Tile(id, found, name, null, icon);
		}
		if (kind == SkyIds.Kind.DEEP_SKY && deepSky != null) {
			DeepSkyCatalog.Entry e = deepSky.byId(SkyIds.key(id));
			return new Tile(id, found, name, null, e == null ? "galaxy" : e.kind().icon);
		}
		if (kind == SkyIds.Kind.ASTEROID || kind == SkyIds.Kind.COMET || kind == SkyIds.Kind.CRAFT) {
			SmallBody body = SmallBody.byId(SkyIds.key(id));
			if (body != null) {
				return new Tile(id, found, name, null, body.icon);
			}
		}
		return new Tile(id, found, name, null, "constellation");
	}

	/** A constellation's stick figure, small: the sky's line color and star squares (dim when not found). */
	Sketch constellationThumb(int c, int size, boolean found) {
		Sketch s = new Sketch(size, size);
		if (c < 0 || figures == null) {
			return s;
		}
		List<int[]> segments = new ArrayList<>();
		List<Sketch.FigureStar> figure = AtlasPlates.figureStars(figures, c, segments);
		double[][] p = Sketch.project(figure, size, size, 2);
		int line = found ? 0xFF6F86B4 : 0xFF3A4064;
		for (int[] seg : segments) {
			s.line(p[seg[0]][0], p[seg[0]][1], p[seg[1]][0], p[seg[1]][1], line, 1.5);
		}
		for (int i = 0; i < figure.size(); i++) {
			int x = (int) Math.round(p[i][0]), y = (int) Math.round(p[i][1]);
			int color = found ? (figure.get(i).magnitude() < 1.5 ? 0xFFFFFFFF : 0xFFDFE6FF) : 0xFF555B7C;
			s.set(x, y, color);
			if (figure.get(i).magnitude() < 1.5) {
				s.set(x + 1, y, color);
				s.set(x, y + 1, color);
				s.set(x + 1, y + 1, color);
			}
		}
		return s;
	}

	// ---------------------------------------------------------------- object pages

	Detail detail(String id) {
		SkyIds.Kind kind = SkyIds.kind(id);
		String key = SkyIds.key(id);
		List<Component[]> rows = new ArrayList<>();
		Progress.Sighting first = progress.firstSighting(id);
		if (first != null) {
			rows.add(row("realnightsky.journal.row_found", Component.translatable("realnightsky.journal.night", first.night() + 1)));
		}
		int nights = progress.nights(id);
		rows.add(row("realnightsky.journal.row_seen", Component.translatable(nights == 1 ? "realnightsky.journal.one_night" : "realnightsky.journal.n_nights", nights)));
		List<Tile> still = new ArrayList<>();
		Sketch plate;
		Component title = displayName(id);
		Component subtitle = null;
		Component story = null;
		String aboutKey = null;
		boolean hasMoons = kind == SkyIds.Kind.PLANET && java.util.Arrays.stream(SolarSystem.Moon.values())
			.anyMatch(moon -> moon.planet.id.equals(key));
		int w = kind == SkyIds.Kind.CONSTELLATION || hasMoons ? 94 : 118;
		int h = w;
		switch (kind) {
			case CONSTELLATION -> {
				int c = figures == null ? -1 : figures.indexOf(key);
				List<DeepSkyCatalog.Entry> inside = new ArrayList<>();
				if (deepSky != null) {
					for (DeepSkyCatalog.Entry e : deepSky.entries) {
						if (key.equalsIgnoreCase(e.constellation())) {
							inside.add(e);
							if (still.size() < 6 && (revealAll || !progress.has(SkyIds.deepSky(e.id())))) {
								still.add(tile(SkyIds.deepSky(e.id()), revealAll));
							}
						}
					}
				}
				plate = c < 0 || stars == null ? AtlasPlates.background(w, h, 1)
					: AtlasPlates.constellation(figures, c, w, h, stars, starIndexByHip, foundHips, properNames(c), inside,
						e -> canRead(SkyIds.deepSky(e.id())), 0, -1);
				String nicknameKey = "realnightsky.lore." + key + ".nickname";
				subtitle = Language.getInstance().has(nicknameKey) ? Component.translatable(nicknameKey) : null;
				if (c >= 0) {
					List<int[]> segments = new ArrayList<>();
					List<Sketch.FigureStar> figure = AtlasPlates.figureStars(figures, c, segments);
					long foundStars = figure.stream().filter(s -> foundHips.contains(s.hip())).count();
					rows.add(row("realnightsky.journal.row_stars", Component.translatable("realnightsky.journal.n_of_m", foundStars, figure.size())));
				}
				ConstellationFacts table = ConstellationCard.table();
				if (table != null && stars != null) {
					rows.add(row("realnightsky.journal.row_best", bestText(table.facts(key, stars, io.github.elixf7.realnightsky.SkyModel.latitudeDegrees()))));
				}
				aboutKey = "realnightsky.about.con." + key;
				List<String> texts = new ArrayList<>(Nightly.keys("realnightsky.lore." + key + ".story"));
				texts.addAll(Nightly.keys("realnightsky.lore." + key + ".fact"));
				story = Nightly.all(texts);
			}
			case STAR -> {
				Integer index = starIndexByHip.get(SkyIds.hip(id));
				if (stars == null || index == null) {
					plate = AtlasPlates.background(w, h, 2);
					break;
				}
				StarDescriber.Card card = StarDescriber.describe(stars, index, names, java.time.Year.now().getValue(), Nightly.night());
				subtitle = CardDrawing.component(card.type());
				String code = stars.constellationCode(index);
				int c = figures == null || code == null ? -1 : figures.indexOf(code);
				if (c >= 0) {
					List<int[]> segments = new ArrayList<>();
					int hip = SkyIds.hip(id);
					boolean inFigure = AtlasPlates.figureStars(figures, c, segments).stream().anyMatch(s -> s.hip() == hip);
					plate = AtlasPlates.constellation(figures, c, w, h, stars, starIndexByHip, foundHips, Map.of(hip, title.getString()), List.of(),
						e -> false, hip, inFigure ? -1 : index);
					rows.add(row("realnightsky.journal.row_in", Component.translatable("realnightsky.constellation." + code)));
				} else {
					plate = AtlasPlates.background(w, h, 3);
				}
				rows.add(row("realnightsky.journal.row_brightness", Component.literal(String.format(Locale.ROOT, "%.1f", stars.mag[index]))));
				aboutKey = "realnightsky.about.star." + SkyIds.hip(id);
				List<String> hand = card.handFactKey() == null ? List.of() : Nightly.keys(card.handFactKey());
				// Facts: the hand-written ones, then everything the catalog numbers say about it.
				MutableComponent all = (MutableComponent) Nightly.all(hand);
				boolean alpha = StarDescriber.bayerAlpha(names, SkyIds.hip(id));
				for (StarDescriber.Text t : StarFacts.all(stars, index, java.time.Year.now().getValue(), alpha)) {
					all = all == null ? CardDrawing.component(t).copy() : all.append("\n\n").append(CardDrawing.component(t));
				}
				story = all;
			}
			case PLANET, MOON -> {
				Object what = SkyFinder.whatForId(id);
				String night = first == null ? "" : Component.translatable("realnightsky.journal.night", first.night() + 1).getString();
				if (what instanceof SolarSystem.Planet planet) {
					plate = AtlasPlates.planet(planet, first == null ? Double.NaN : first.julianDay(), SkyData.planets(), w, h, night);
					subtitle = Component.translatable("realnightsky.planet.kind." + planet.kind);
					int moons = 0, moonsFound = 0;
					for (SolarSystem.Moon m : SolarSystem.Moon.values()) {
						if (m.planet == planet) {
							moons++;
							boolean got = progress.has(SkyIds.moon(m.id));
							moonsFound += got ? 1 : 0;
							String moonId = SkyIds.moon(m.id);
							boolean readable = canRead(moonId);
							still.add(new Tile(moonId, readable, readable ? displayName(moonId) : unknown(), null, "moon_" + m.id));
						}
					}
					if (moons > 0) {
						rows.add(row("realnightsky.journal.row_moons", Component.translatable("realnightsky.journal.n_of_m", moonsFound, moons)));
					}
					aboutKey = "realnightsky.about.planet." + planet.id;
					story = Nightly.all(Nightly.keys("realnightsky.planet." + planet.id + ".hold"));
				} else if (what instanceof SolarSystem.Moon moon) {
					plate = AtlasPlates.moon(moon, w, h,
						Component.translatable("realnightsky.journal.hint_moon", Component.translatable("realnightsky.planet." + moon.planet.id)).getString());
					String kindKey = "realnightsky.moon." + moon.id + ".kind";
					subtitle = Language.getInstance().has(kindKey) ? Component.translatable(kindKey) : null;
					rows.add(row("realnightsky.journal.row_circles", Component.translatable("realnightsky.planet." + moon.planet.id)));
					aboutKey = "realnightsky.about.moon." + moon.id;
					story = Nightly.all(Nightly.keys("realnightsky.moon." + moon.id + ".fact"));
				} else {
					plate = AtlasPlates.background(w, h, 4);
				}
			}
			case ASTEROID, COMET, CRAFT -> {
				SmallBody body = SmallBody.byId(key);
				plate = body == null ? AtlasPlates.background(w, h, 6) : AtlasPlates.visitor(body, w, h);
				if (body != null && body.launch != null) {
					rows.add(row("realnightsky.journal.row_launch", Component.literal(body.launch.toString())));
				}
				var visitor = body == null ? null : Planetarium.visitor(body);
				if (visitor != null) {
					rows.add(row("realnightsky.journal.row_earth", Component.literal(VisitorCards.distance(visitor.distanceAu()))));
					rows.add(row(body.kind == SmallBody.Kind.CRAFT ? "realnightsky.journal.row_signal" : "realnightsky.journal.row_light", Component.literal(VisitorCards.lightTime(visitor.lightDays()))));
					if (visitor.visible()) {
						rows.add(row("realnightsky.journal.row_mag", Component.literal(String.format(Locale.ROOT, "%.1f", visitor.magnitude()))));
					}
				}
				subtitle = Component.translatable("realnightsky.card.visitor." + kind.name().toLowerCase(Locale.ROOT));
				aboutKey = "realnightsky.about.body." + key;
				story = Nightly.all(Nightly.keys("realnightsky.body." + key + ".fact"));
			}
			default -> {
				DeepSkyCatalog.Entry e = deepSky == null ? null : deepSky.byId(key);
				if (e == null || stars == null) {
					plate = AtlasPlates.background(w, h, 5);
					break;
				}
				plate = AtlasPlates.deepSky(e, w, h, stars);
				subtitle = e.caldwell() > 0 && e.messier() == 0
					? Component.translatable("realnightsky.dso.caldwell", Integer.toString(e.caldwell())).append(e.designation().isEmpty() ? "" : " · " + e.designation())
					: Component.literal(e.designation());
				rows.add(row("realnightsky.journal.row_type", Component.translatable("realnightsky.dso.kind." + e.kind().name().toLowerCase(Locale.ROOT))));
				rows.add(row("realnightsky.journal.row_in", Component.translatable("realnightsky.constellation." + constellationCode(e.constellation()))));
				aboutKey = "realnightsky.about.dso." + e.id();
				// Naked-eye objects keep their facts in "hold" and "zoom" sets (Phase 9); the rest in "fact".
				List<String> keys = new ArrayList<>(Nightly.keys("realnightsky.dso." + e.id() + ".fact"));
				keys.addAll(Nightly.keys("realnightsky.dso." + e.id() + ".hold"));
				keys.addAll(Nightly.keys("realnightsky.dso." + e.id() + ".zoom"));
				story = Nightly.all(keys);
				// Phase 16: the facts worked out from the catalog, after the hand-written ones.
				for (Component fact : DeepSkyCards.computedFacts(e)) {
					story = story == null ? fact.copy() : story.copy().append("\n\n").append(fact);
				}
			}
		}
		rows.add(new Component[] {whenLabel(when(id)), whenText(when(id))});
		Component about = aboutKey != null && Language.getInstance().has(aboutKey) ? Component.translatable(aboutKey) : null;
		return new Detail(id, plate, title, subtitle, progress.familiarity(id), rows, when(id), still, story, about);
	}

	private static Component[] row(String key, Component value) {
		return new Component[] {Component.translatable(key), value};
	}

	private Component bestText(ConstellationFacts.Facts info) {
		return switch (info.visibility()) {
			case ALWAYS_UP -> Component.translatable("realnightsky.journal.best_always");
			case NEVER_RISES -> Component.translatable("realnightsky.journal.best_never");
			default -> Component.translatable("realnightsky.journal.best_month", Component.translatable("realnightsky.month." + info.bestMonth()));
		};
	}

	// ---------------------------------------------------------------- log

	List<LogNight> log() {
		List<LogNight> out = new ArrayList<>();
		String world = Journal.worldName(minecraft);
		for (Progress.LogNight night : progress.log()) {
			Component header = Component.translatable("realnightsky.journal.night", night.night() + 1).copy().append(" · Y " + night.y());
			Component right = Component.literal(night.world().equals(world) ? shortDate(night.julianDay()) : night.world());
			List<Tile> finds = new ArrayList<>();
			for (Progress.Sighting s : night.sightings()) {
				finds.add(tile(s.id(), true));
			}
			out.add(new LogNight(header, right, finds));
		}
		return out;
	}

	static String shortDate(double julianDay) {
		LocalDate date = LocalDate.ofEpochDay((long) Math.floor(julianDay - 2440587.5));
		String month = Component.translatable("realnightsky.month." + date.getMonthValue()).getString();
		return (month.length() > 3 ? month.substring(0, 3) : month) + " " + date.getDayOfMonth();
	}

	/** Night number and date right now, for the header. */
	@Nullable Component tonightLabel() {
		Journal.Night night = Journal.night(minecraft);
		return night == null ? null : Component.translatable("realnightsky.journal.night", night.index() + 1).copy().append(" · " + shortDate(night.julianDay()));
	}

	// ---------------------------------------------------------------- names and hints

	Component displayName(String id) {
		SkyIds.Kind kind = SkyIds.kind(id);
		String key = SkyIds.key(id);
		if (kind == null) {
			return Component.literal(id);
		}
		return switch (kind) {
			case CONSTELLATION -> Component.translatable("realnightsky.constellation." + key);
			case PLANET -> Component.translatable("realnightsky.planet." + key);
			case MOON -> Component.translatable("realnightsky.moon." + key);
			case DEEP_SKY -> Component.translatable("realnightsky.dso." + key);
			case ASTEROID, COMET, CRAFT -> Component.translatable("realnightsky.body." + key);
			case STAR -> {
				StarNames.Entry entry = names == null ? null : names.get(SkyIds.hip(id));
				if (entry != null && !entry.proper().isEmpty()) {
					yield Component.literal(entry.proper());
				}
				Integer index = starIndexByHip.get(SkyIds.hip(id));
				if (stars != null && index != null) {
					yield CardDrawing.component(StarDescriber.describe(stars, index, names, java.time.Year.now().getValue()).name());
				}
				yield Component.literal("HIP " + SkyIds.hip(id));
			}
		};
	}

	private Map<Integer, String> properNames(int c) {
		Map<Integer, String> out = new HashMap<>();
		if (names != null && figures != null && c >= 0) {
			List<int[]> segments = new ArrayList<>();
			for (Sketch.FigureStar s : AtlasPlates.figureStars(figures, c, segments)) {
				StarNames.Entry entry = names.get(s.hip());
				if (entry != null && !entry.proper().isEmpty()) {
					out.put(s.hip(), entry.proper());
				}
			}
		}
		return out;
	}

	private String constellationCode(@Nullable String code) {
		if (code == null) {
			return "";
		}
		if (figures != null) {
			for (String a : figures.abbreviation) {
				if (a.equalsIgnoreCase(code)) {
					return a;
				}
			}
		}
		return code;
	}

	/** "near Cassiopeia" (the nearest constellation you've found), or "high in the SE". */
	private Component neighborHint(int c) {
		Object me = SkyFinder.whatForId(SkyIds.constellation(figures.abbreviation[c]));
		double[] here = me == null ? null : SkyFinder.catalogDirection(me);
		String best = null;
		double bestCos = -2;
		for (String id : progress.found(SkyIds.Kind.CONSTELLATION)) {
			Object what = SkyFinder.whatForId(id);
			double[] d = what == null ? null : SkyFinder.catalogDirection(what);
			if (d == null || here == null) {
				continue;
			}
			double cos = d[0] * here[0] + d[1] * here[1] + d[2] * here[2];
			if (cos > bestCos) {
				bestCos = cos;
				best = id;
			}
		}
		if (best != null && bestCos > Math.cos(Math.toRadians(40))) {
			return Component.translatable("realnightsky.journal.hint_near", displayName(best));
		}
		When w = when(SkyIds.constellation(figures.abbreviation[c]));
		return Component.translatable("realnightsky.device.hint_part", compassShort(w.azimuth()));
	}
}
