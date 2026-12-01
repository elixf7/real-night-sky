package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Computed fun facts for any star (Phase 7, playtest: "compile way more facts so more stars have unique fun facts").
 * No Minecraft imports.
 *
 * Plain idea: from the catalog numbers we can say a lot about every star: how it ranks in brightness (in the whole
 * sky and in its constellation), how big and hot it really is, how fast it moves toward or away from us and across
 * the sky, when the light you see left it, how long an elytra flight there would take. Each star gets two facts:
 * anything remarkable first (a record, a giant, a fast mover), then a pick that varies from star to star, so
 * neighbors read differently.
 */
public final class StarFacts {
	/** The Sun's surface temperature (K), for size from luminosity and temperature. */
	static final double SUN_KELVIN = 5772.0;
	/** Seconds in a light-year's flight at rocket-boosted elytra speed (~33.5 m/s): 9.4607e15 m / 33.5 m/s. */
	private static final double ELYTRA_YEARS_PER_LIGHT_YEAR = 9.4607e15 / 33.5 / 3.15576e7;
	/** A Minecraft world is 60 million blocks (= 60,000 km) from border to border. */
	private static final double WORLD_WIDTH_KM = 60_000.0;
	/** The full Moon is about 1,800 arcseconds across. */
	private static final double MOON_MAS = 1_800_000.0;
	/** Temperatures (K) along each class at subclass 0 and 5, O to M (main-sequence values). */
	private static final double[][] CLASS_KELVIN = {
		{50_000, 42_000}, {30_000, 15_400}, {9_790, 8_180}, {7_300, 6_650}, {5_940, 5_560}, {5_150, 4_350}, {3_850, 3_050}};

	private static @Nullable StarCatalog rankedCatalog;
	private static int[] constellationRank = new int[0];

	private StarFacts() {}

	/**
	 * Up to two facts for star i.
	 *
	 * @param bayerAlpha the star's Bayer letter is Alpha
	 */
	public static List<Text> facts(StarCatalog catalog, int i, int currentYear, boolean bayerAlpha) {
		return facts(catalog, i, currentYear, bayerAlpha, 0L);
	}

	/**
	 * Up to two facts for star i on a given in-game night: the remarkable ones first, then a pick from the rest that
	 * changes every night (playtest, 2026-11-26: rotating lists, even for ordinary stars). At most one Minecraft comparison
	 * per night, so the science leads.
	 */
	public static List<Text> facts(StarCatalog catalog, int i, int currentYear, boolean bayerAlpha, long night) {
		Gathered g = gather(catalog, i, currentYear, bayerAlpha);
		List<Text> notable = g.notable(), pool = g.pool(), minecraft = g.minecraft();
		List<Text> chosen = new ArrayList<>(notable.subList(0, Math.min(2, notable.size())));
		// One Minecraft comparison in the mix about every fourth night (never more than one), the science otherwise.
		long turn = mix(i) + night;
		if (!minecraft.isEmpty() && chosen.size() < 2 && Math.floorMod(turn, 4L) == 0) {
			chosen.add(minecraft.get((int) Math.floorMod(turn / 4, (long) minecraft.size())));
		}
		// Fill up from the pool, starting at a place that depends on the star and the night, so neighbors and nights differ.
		int start = pool.isEmpty() ? 0 : (int) Math.floorMod(turn, (long) pool.size());
		for (int k = 0; k < pool.size() && chosen.size() < 2; k++) {
			chosen.add(pool.get((start + k) % pool.size()));
		}
		if (chosen.size() < 2 && !minecraft.isEmpty() && chosen.stream().noneMatch(minecraft::contains)) {
			chosen.add(minecraft.get((int) Math.floorMod(turn, (long) minecraft.size())));
		}
		return chosen;
	}

	/**
	 * Every computed fact for star i, for the device's Facts page: the remarkable ones, then the rest, then the
	 * Minecraft comparisons last.
	 */
	public static List<Text> all(StarCatalog catalog, int i, int currentYear, boolean bayerAlpha) {
		Gathered g = gather(catalog, i, currentYear, bayerAlpha);
		List<Text> out = new ArrayList<>(g.notable());
		out.addAll(g.pool());
		out.addAll(g.minecraft());
		return out;
	}

	private record Gathered(List<Text> notable, List<Text> pool, List<Text> minecraft) {}

	private static Gathered gather(StarCatalog catalog, int i, int currentYear, boolean bayerAlpha) {
		List<Text> notable = new ArrayList<>();
		List<Text> pool = new ArrayList<>();
		List<Text> minecraft = new ArrayList<>();
		// The catalog is sorted brightest first, so the index is the sky rank. A one-star catalog for a deeper star
		// (Phase 13) has no ranking: rank it past every limit so no rank fact appears.
		int skyRank = catalog.ranked ? i + 1 : Integer.MAX_VALUE;
		int conRank = catalog.ranked ? constellationRank(catalog, i) : Integer.MAX_VALUE;
		String con = catalog.constellationCode(i);
		Text conName = con == null ? null : Text.tr("realnightsky.constellation." + con);

		if (skyRank == 1) {
			notable.add(Text.tr("realnightsky.fact.sky_brightest"));
		} else if (skyRank <= 100) {
			notable.add(Text.tr("realnightsky.fact.sky_rank", ordinal(skyRank)));
		} else if (conName != null && conRank == 1) {
			notable.add(Text.tr("realnightsky.fact.con_brightest", conName));
		} else if (conName != null && conRank <= 5) {
			pool.add(Text.tr("realnightsky.fact.con_rank", ordinal(conRank), conName));
		}
		if (bayerAlpha && conRank > 1 && conName != null) {
			notable.add(Text.tr("realnightsky.fact.alpha_not_brightest", conName));
		}
		if (catalog.hasFlag(i, StarCatalog.FLAG_STRONG_VARIABLE)) {
			notable.add(Text.tr("realnightsky.fact.strong_variable"));
		} else if (catalog.hasFlag(i, StarCatalog.FLAG_VARIABLE)) {
			pool.add(Text.tr("realnightsky.fact.variable"));
		}

		double kelvin = kelvin(catalog, i);
		double radius = radiusSuns(catalog.luminosity[i], kelvin);
		if (!Double.isNaN(radius)) {
			Text size = radius >= 1.5 ? Text.tr("realnightsky.fact.wider_than_sun", times(radius))
				: radius <= 0.67 ? Text.tr("realnightsky.fact.narrower_than_sun", Integer.toString((int) Math.max(1, Math.round(radius * 100))))
				: Text.tr("realnightsky.fact.sun_sized");
			(radius >= 50.0 ? notable : pool).add(size);
			if (radius >= 1.5) {
				minecraft.add(Text.tr("realnightsky.fact.worlds_wide", big(radius * 2.0 * SUN_RADIUS_KM / WORLD_WIDTH_KM)));
			}
			String orbit = orbitReached(radius);
			if (orbit != null) {
				notable.add(Text.tr("realnightsky.fact.reach_orbit", Text.tr("realnightsky.fact.orbit." + orbit)));
			}
		}
		Text life = lifespan(catalog, i, radius);
		if (life != null) {
			pool.add(life);
		}
		if (!Double.isNaN(kelvin)) {
			long celsius = Math.round((kelvin - 273.0) / 100.0) * 100;
			String key = kelvin > SUN_KELVIN * 1.08 ? "realnightsky.fact.hotter_than_sun" : kelvin < SUN_KELVIN * 0.92
				? "realnightsky.fact.cooler_than_sun" : "realnightsky.fact.as_hot_as_sun";
			pool.add(Text.tr(key, String.format(Locale.ROOT, "%,d", celsius)));
		}
		float rv = catalog.radialVelocity[i];
		if (!Float.isNaN(rv) && Math.abs(rv) >= 3.0F) {
			String speed = Integer.toString(Math.round(Math.abs(rv)));
			Text crossing = duration(WORLD_WIDTH_KM / Math.abs(rv));
			minecraft.add(Text.tr(rv < 0 ? "realnightsky.fact.coming_closer" : "realnightsky.fact.moving_away", speed, crossing));
		}
		float pm = catalog.properMotion[i];
		if (!Float.isNaN(pm) && pm > 0.5F) {
			Text drift = Text.tr("realnightsky.fact.drift", years(MOON_MAS / pm));
			(pm >= 1000.0F ? notable : pool).add(drift);
		}
		float ly = catalog.distanceLy[i];
		if (!Float.isNaN(ly)) {
			pool.add(lightLeft(ly, currentYear));
			Text before = lightBefore(ly, currentYear);
			if (before != null) {
				pool.add(before);
			}
			pool.add(Text.tr("realnightsky.fact.sunlight", years(ly)));
			minecraft.add(Text.tr("realnightsky.fact.elytra", years(ly * ELYTRA_YEARS_PER_LIGHT_YEAR)));
			minecraft.add(Text.tr("realnightsky.fact.world_light", years(ly)));
			minecraft.add(Text.tr("realnightsky.fact.worlds_away", big(ly * KM_PER_LIGHT_YEAR / WORLD_WIDTH_KM)));
		}
		float lum = catalog.luminosity[i];
		if (!Float.isNaN(lum)) {
			pool.add(lum >= 1.5F ? Text.tr("realnightsky.fact.brighter_than_sun", StarDescriber.formatTimes(lum))
				: lum <= 0.67F ? Text.tr("realnightsky.fact.dimmer_than_sun", Integer.toString(Math.max(1, Math.round(lum * 100))))
				: Text.tr("realnightsky.fact.like_sun"));
		}
		if (catalog.hasFlag(i, StarCatalog.FLAG_MULTIPLE)) {
			pool.add(Text.tr("realnightsky.fact.multiple"));
		}
		if (catalog.mag[i] > StarCatalog.NAKED_EYE_LIMIT) {
			pool.add(Text.tr("realnightsky.fact.spyglass_only"));
		}
		if (!Float.isNaN(ly) && ly > 0.0F) {
			pool.add(sunFromHere(ly));
			// Parallax: only where Hipparcos measured it well (within ~1,000 ly).
			if (ly <= 1_000.0F) {
				pool.add(Text.tr("realnightsky.fact.parallax_coin", big(coinDistanceKm(ly))));
			}
		}
		if (!Float.isNaN(lum) && lum > 0.0F && (lum >= 1.5F || lum <= 0.67F)) {
			double au = Math.sqrt(lum);
			pool.add(au >= 1.5 ? Text.tr("realnightsky.fact.warm_orbit_far", times(au))
				: Text.tr("realnightsky.fact.warm_orbit_near", Integer.toString((int) Math.max(1, Math.round(au * 100)))));
		}
		return new Gathered(notable, pool, minecraft);
	}

	/** Our Sun's absolute magnitude (V). */
	static final double SUN_ABSOLUTE_MAG = 4.83;

	/** How bright our Sun would look from a star {@code ly} light-years away (apparent V magnitude). */
	static double sunMagnitudeFrom(double ly) {
		return SUN_ABSOLUTE_MAG + 5.0 * Math.log10(ly / 3.26156) - 5.0;
	}

	static Text sunFromHere(double ly) {
		double m = sunMagnitudeFrom(ly);
		String mag = String.format(Locale.ROOT, "%.1f", m);
		return Text.tr(m < 2.0 ? "realnightsky.fact.sun_from_here.bright" : m <= 6.0 ? "realnightsky.fact.sun_from_here.faint"
			: m <= 9.0 ? "realnightsky.fact.sun_from_here.spyglass" : "realnightsky.fact.sun_from_here.lost", mag);
	}

	/**
	 * The star's yearly parallax shift (1 AU baseline) as the width of a coin (2.4 cm) seen from this many km away:
	 * parallax p (radians) = 1 AU / distance, and a coin of width w subtends p at w / p.
	 */
	static double coinDistanceKm(double ly) {
		double parallaxRad = 1.0 / (ly * 63_241.077); // 1 ly = 63,241 AU
		return 0.024 / parallaxRad / 1000.0;
	}

	/** One kilometre per block: a light-year in km, and the Sun's radius. */
	private static final double KM_PER_LIGHT_YEAR = 9.4607e12;
	static final double SUN_RADIUS_KM = 695_700.0;

	/** Planet orbits in Sun radii (1 AU = 215 R☉): a giant this big, put in the Sun's place, would reach past them. */
	private static final String[] ORBITS = {"mercury", "venus", "earth", "mars", "jupiter"};
	private static final double[] ORBIT_RADII = {83.2, 155.5, 215.0, 327.6, 1118.0};

	static @Nullable String orbitReached(double radiusSuns) {
		String reached = null;
		for (int k = 0; k < ORBITS.length; k++) {
			if (radiusSuns > ORBIT_RADII[k]) {
				reached = ORBITS[k];
			}
		}
		return reached;
	}

	/** Events the light set out before (year; negative = BC), oldest first. Dates are well established. */
	private static final String[] EVENTS = {"ice_age", "stonehenge", "pyramid", "rome", "vesuvius", "printing", "telescope", "flight", "moon"};
	private static final int[] EVENT_YEARS = {-9700, -3000, -2560, -753, 79, 1440, 1609, 1903, 1969};

	/** "Its light set out before the first powered flight", the nearest such event after the light left. */
	static @Nullable Text lightBefore(float ly, int currentYear) {
		double left = currentYear - ly;
		for (int k = 0; k < EVENTS.length; k++) {
			if (left < EVENT_YEARS[k]) {
				return k == 0 && left < -40_000 ? null : Text.tr("realnightsky.fact.light_before", Text.tr("realnightsky.fact.event." + EVENTS[k]));
			}
		}
		return null;
	}

	/** How long stars like this one live, by type (main-sequence lifetimes), or the giant's story. */
	static @Nullable Text lifespan(StarCatalog catalog, int i, double radius) {
		char letter = catalog.spectralLetter(i);
		int k = "OBAFGKM".indexOf(letter);
		if (k < 0) {
			return null;
		}
		if (!Double.isNaN(radius) && radius >= 8.0 && k >= 3) {
			return Text.tr("realnightsky.fact.life.giant"); // a swollen, aging star
		}
		if (!Double.isNaN(radius) && radius >= 20.0) {
			return Text.tr("realnightsky.fact.life.supergiant");
		}
		return Text.tr("realnightsky.fact.life." + Character.toLowerCase(letter));
	}

	/** Big counts in words: "230", "18,000", "2.4 million", "1.3 billion", "4.7 trillion". */
	static Text big(double n) {
		if (n >= 1e12) {
			return Text.tr("realnightsky.fact.trillion", String.format(Locale.ROOT, n >= 1e14 ? "%.0f" : "%.1f", n / 1e12));
		}
		if (n >= 1e9) {
			return Text.tr("realnightsky.fact.billion", String.format(Locale.ROOT, n >= 1e11 ? "%.0f" : "%.1f", n / 1e9));
		}
		if (n >= 1e6) {
			return Text.tr("realnightsky.fact.million", String.format(Locale.ROOT, n >= 1e8 ? "%.0f" : "%.1f", n / 1e6));
		}
		long rounded = n < 100 ? Math.round(n) : n < 1000 ? Math.round(n / 10.0) * 10 : Math.round(n / 1000.0) * 1000;
		return Text.lit(String.format(Locale.ROOT, "%,d", Math.max(1, rounded)));
	}

	/** The light-left sentence (exact year when close, rounded when far). */
	static Text lightLeft(float ly, int currentYear) {
		int year = currentYear - Math.round(ly);
		int step = ly >= 1000.0F ? 100 : ly >= 100.0F ? 10 : 1;
		if (ly < 30.0F) {
			return Text.tr("realnightsky.fact.light_in", Integer.toString(year));
		}
		if (year > 0) {
			return Text.tr("realnightsky.fact.light_around", Integer.toString(round(year, step)));
		}
		return Text.tr("realnightsky.fact.light_bc", Integer.toString(Math.max(1, round(1 - year, step))));
	}

	/** Surface temperature (K): from the spectral class when known (more reliable for hot stars), else from B-V. */
	static double kelvin(StarCatalog catalog, int i) {
		char letter = catalog.spectralLetter(i);
		int k = "OBAFGKM".indexOf(letter);
		if (k >= 0) {
			float sub = catalog.spectralSubclass(i);
			double t = Float.isNaN(sub) ? 0.25 : sub / 10.0; // unknown subclass: early-middle of the class
			double[] row = CLASS_KELVIN[k];
			double next = k + 1 < CLASS_KELVIN.length ? CLASS_KELVIN[k + 1][0] : 2_400.0;
			return t <= 0.5 ? row[0] + (row[1] - row[0]) * (t / 0.5) : row[1] + (next - row[1]) * ((t - 0.5) / 0.5);
		}
		float bv = catalog.bv[i];
		if (Float.isNaN(bv)) {
			return Double.NaN;
		}
		double b = Math.max(-0.4, Math.min(2.0, bv));
		return 4600.0 * (1.0 / (0.92 * b + 1.7) + 1.0 / (0.92 * b + 0.62));
	}

	/**
	 * Radius in Suns from visual luminosity and temperature: the visual luminosity is turned into total luminosity
	 * with a bolometric correction (Flower 1996, coefficients as corrected by Torres 2010), then
	 * R = √L · (T☉ / T)².
	 */
	static double radiusSuns(float visualLuminosity, double kelvin) {
		if (Float.isNaN(visualLuminosity) || Double.isNaN(kelvin) || visualLuminosity <= 0.0F) {
			return Double.NaN;
		}
		double bolometric = visualLuminosity * Math.pow(10.0, -0.4 * (bolometricCorrection(kelvin) - bolometricCorrection(SUN_KELVIN)));
		return Math.sqrt(bolometric) * Math.pow(SUN_KELVIN / kelvin, 2.0);
	}

	static double bolometricCorrection(double kelvin) {
		double lt = Math.log10(kelvin);
		if (lt < 3.70) {
			return -0.190537291496456e5 + lt * (0.155144866764412e5 + lt * (-0.421278819301717e4 + lt * 0.381476328422343e3));
		}
		if (lt < 3.90) {
			return -0.370510203809015e5 + lt * (0.385672629965804e5 + lt * (-0.150651486316025e5
				+ lt * (0.261724637119416e4 + lt * -0.170623810323864e3)));
		}
		return -0.118115450538963e6 + lt * (0.137145973583929e6 + lt * (-0.636233812100225e5 + lt * (0.147412923562646e5
			+ lt * (-0.170587278406872e4 + lt * 0.788731721804990e2))));
	}

	/** Brightness rank of star i inside its constellation (1 = brightest), computed once per catalog. */
	static synchronized int constellationRank(StarCatalog catalog, int i) {
		if (rankedCatalog != catalog) {
			int[] ranks = new int[catalog.count];
			int[] seen = new int[catalog.constellations.length];
			for (int s = 0; s < catalog.count; s++) {
				int c = catalog.constellation[s];
				ranks[s] = c < 0 ? 0 : ++seen[c];
			}
			constellationRank = ranks;
			rankedCatalog = catalog;
		}
		return constellationRank[i];
	}

	/** "1st", "22nd", "103rd". */
	static String ordinal(int n) {
		int lastTwo = n % 100;
		String suffix = lastTwo >= 11 && lastTwo <= 13 ? "th" : switch (n % 10) {
			case 1 -> "st";
			case 2 -> "nd";
			case 3 -> "rd";
			default -> "th";
		};
		return String.format(Locale.ROOT, "%,d", n) + suffix;
	}

	/** "1.8", "34", "760", "1,200". */
	static String times(double x) {
		if (x < 10.0) {
			return String.format(Locale.ROOT, "%.1f", x);
		}
		if (x < 1000.0) {
			return Long.toString(Math.round(x / (x < 100.0 ? 1.0 : 10.0)) * (x < 100.0 ? 1 : 10));
		}
		return String.format(Locale.ROOT, "%,d", Math.round(x / 100.0) * 100);
	}

	/** Years in words: "340", "18,000", "2.4 million", "1.3 billion". */
	static Text years(double years) {
		if (years >= 1e9) {
			return Text.tr("realnightsky.fact.billion", String.format(Locale.ROOT, "%.1f", years / 1e9));
		}
		if (years >= 1e6) {
			return Text.tr("realnightsky.fact.million", String.format(Locale.ROOT, years >= 1e8 ? "%.0f" : "%.1f", years / 1e6));
		}
		long rounded = years < 1000.0 ? Math.round(years / 10.0) * 10 : Math.round(years / 1000.0) * 1000;
		return Text.lit(String.format(Locale.ROOT, "%,d", Math.max(10, rounded)));
	}

	/** Seconds in words: "about 45 minutes", "3 hours". */
	static Text duration(double seconds) {
		double minutes = seconds / 60.0;
		if (minutes < 90.0) {
			return Text.tr("realnightsky.fact.minutes", Long.toString(Math.max(1, Math.round(minutes))));
		}
		return Text.tr("realnightsky.fact.hours", String.format(Locale.ROOT, "%.1f", minutes / 60.0));
	}

	private static int round(int value, int step) {
		return Math.round(value / (float) step) * step;
	}

	private static int mix(int i) {
		int h = i * 0x9E3779B1;
		return h ^ (h >>> 16);
	}
}
