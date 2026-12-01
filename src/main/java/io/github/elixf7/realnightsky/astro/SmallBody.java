package io.github.elixf7.realnightsky.astro;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * The asteroids, comets and spacecraft Real Night Sky shows (Phase 17, D-029). No Minecraft imports.
 *
 * Plain idea: a fixed list, like {@link SolarSystem.Moon}. Each entry knows what kind of thing it is, which row of
 * {@code small_bodies.bin} holds its path, and how bright it gets (asteroids and comets) or when it launched
 * (spacecraft). Sources: H and G from Horizons' object data; comet laws from Seiichi Yoshida's comet pages;
 * launch dates from NASA mission pages.
 */
public enum SmallBody {
	CERES("ceres", Kind.ASTEROID, "1", 3.34, 0.12, null, null, 469.7, "asteroid"),
	VESTA("vesta", Kind.ASTEROID, "4", 3.25, 0.32, null, null, 261.4, "asteroid"),
	PALLAS("pallas", Kind.ASTEROID, "2", 4.12, 0.11, null, null, 256.5, "asteroid"),
	JUNO("juno", Kind.ASTEROID, "3", 5.19, 0.32, null, null, 123.3, "asteroid"),
	ENCKE("encke", Kind.COMET, "2P", Double.NaN, Double.NaN, CometLaw.ENCKE, null, Double.NaN, "comet"),
	TEMPEL_TUTTLE("tempel_tuttle", Kind.COMET, "55P", Double.NaN, Double.NaN, CometLaw.TEMPEL_TUTTLE, null, Double.NaN, "comet"),
	HALLEY("halley", Kind.COMET, "1P", Double.NaN, Double.NaN, CometLaw.HALLEY, null, Double.NaN, "comet"),
	VOYAGER1("voyager1", Kind.CRAFT, "-31", Double.NaN, Double.NaN, null, LocalDate.of(1977, 9, 5), Double.NaN, "craft_voyager"),
	VOYAGER2("voyager2", Kind.CRAFT, "-32", Double.NaN, Double.NaN, null, LocalDate.of(1977, 8, 20), Double.NaN, "craft_voyager"),
	PIONEER10("pioneer10", Kind.CRAFT, "-23", Double.NaN, Double.NaN, null, LocalDate.of(1972, 3, 3), Double.NaN, "craft_pioneer"),
	PIONEER11("pioneer11", Kind.CRAFT, "-24", Double.NaN, Double.NaN, null, LocalDate.of(1973, 4, 6), Double.NaN, "craft_pioneer"),
	NEW_HORIZONS("new_horizons", Kind.CRAFT, "-98", Double.NaN, Double.NaN, null, LocalDate.of(2006, 1, 19), Double.NaN, "craft_new_horizons"),
	/** Not in the table: its position is an estimate (playtest, 2026-11-27), see {@link SmallBodies#jwstDirection}. */
	JWST("jwst", Kind.CRAFT, "-170", Double.NaN, Double.NaN, null, LocalDate.of(2021, 12, 25), Double.NaN, "craft_jwst");

	public enum Kind {
		ASTEROID, COMET, CRAFT
	}

	/** Id in sky ids, lang keys and the table (e.g. {@code asteroid:vesta}, {@code realnightsky.body.vesta}). */
	public final String id;
	public final Kind kind;
	/** Horizons' command for it (for the tools and the docs). */
	public final String horizons;
	/** Asteroids: IAU H-G absolute magnitude and slope; NaN otherwise. */
	public final double h, g;
	/** Comets: brightness law; null otherwise. */
	public final @Nullable CometLaw cometLaw;
	/** Spacecraft: launch date (UTC); null otherwise. */
	public final @Nullable LocalDate launch;
	/** Mean radius in km (asteroids, from Horizons); NaN where unknown. */
	public final double radiusKm;
	/** The 16×16 icon (textures/gui/sprites/object/&lt;icon&gt;.png). */
	public final String icon;

	SmallBody(String id, Kind kind, String horizons, double h, double g, @Nullable CometLaw cometLaw, @Nullable LocalDate launch,
		double radiusKm, String icon) {
		this.id = id;
		this.kind = kind;
		this.horizons = horizons;
		this.h = h;
		this.g = g;
		this.cometLaw = cometLaw;
		this.launch = launch;
		this.radiusKm = radiusKm;
		this.icon = icon;
	}

	/** True for JWST, whose position is an estimate with no table behind it. */
	public boolean estimated() {
		return this == JWST;
	}

	/** {@code asteroid:vesta}, {@code comet:encke}, {@code craft:voyager1}. */
	public String skyId() {
		return switch (kind) {
			case ASTEROID -> "asteroid:" + id;
			case COMET -> "comet:" + id;
			case CRAFT -> "craft:" + id;
		};
	}

	public static @Nullable SmallBody byId(String id) {
		for (SmallBody b : values()) {
			if (b.id.equals(id)) {
				return b;
			}
		}
		return null;
	}

	/**
	 * A comet's total brightness, m = M1 + 5 log Δ + K log r, in pieces by days from the nearest perihelion
	 * (Yoshida's per-return fits). Outside the pieces an inactive comet looks like an asteroid (H, G), or the first or
	 * last piece goes on.
	 *
	 * @param pieces {from day, to day, M1, K}, in order and touching
	 */
	public record CometLaw(double[][] pieces, double asteroidH, double asteroidG, double nextPerihelionJd) {
		static final double OPEN = 1e9;
		/** aerith.net/comet/catalog/0002P/2027.html (updated 2026-11-27); inactive: H 14.2, G 0.15. */
		static final CometLaw ENCKE = new CometLaw(new double[][] {
			{-105, -45, 9.8, 25.0}, {-45, 20, 10.3, 7.0}, {20, 110, 12.3, 15.7}}, 14.2, 0.15, Double.NaN);
		/** aerith.net/comet/catalog/0055P/2031.html (updated 2026-04-12), same pieces as the 1998 return. */
		static final CometLaw TEMPEL_TUTTLE = new CometLaw(new double[][] {
			{-OPEN, -100, 15.0, 7.0}, {-100, -40, 7.5, 35.0}, {-40, OPEN, 8.5, 20.0}}, Double.NaN, Double.NaN, Double.NaN);
		/**
		 * Horizons (M1 5.5, k1 8; the MPC's slope 3.2 × 2.5 agrees). Halley's 2061 perihelion is past our table:
		 * 2061-07-30.89 TT from the MPC's CometEls.txt (fetched 2026-11-27).
		 */
		static final CometLaw HALLEY = new CometLaw(new double[][] {{-OPEN, OPEN, 5.5, 8.0}}, Double.NaN, Double.NaN, 2474036.3872);
	}
}
