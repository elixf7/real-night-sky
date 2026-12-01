package io.github.elixf7.realnightsky.learn;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * Stable names for everything you can find, used as keys in the saved progress (Phase 10). They never depend on
 * catalog order, so rebuilding the data never scrambles anyone's journal. No Minecraft imports.
 *
 * <ul>
 *   <li>{@code star:hip32349} (Hipparcos number), or {@code star:hd93308} for a star with no HIP number (Eta Carinae,
 *   Phase 17)</li>
 *   <li>{@code con:Lyr} (IAU abbreviation, as in the constellation catalog)</li>
 *   <li>{@code planet:jupiter}, {@code moon:io} (the ids in SolarSystem)</li>
 *   <li>{@code dso:m31} (the ids in deep_sky.tsv)</li>
 *   <li>{@code asteroid:vesta}, {@code comet:encke}, {@code craft:voyager1} (the ids in SmallBody, Phase 17)</li>
 * </ul>
 */
public final class SkyIds {
	public enum Kind {
		CONSTELLATION("con"), STAR("star"), PLANET("planet"), MOON("moon"), DEEP_SKY("dso"),
		ASTEROID("asteroid"), COMET("comet"), CRAFT("craft");

		public final String prefix;

		Kind(String prefix) {
			this.prefix = prefix;
		}
	}

	private SkyIds() {}

	public static String star(int hip) {
		return "star:hip" + hip;
	}

	/** A star with no Hipparcos number, by its Henry Draper number (Phase 17: Eta Carinae). */
	public static String starHd(int hd) {
		return "star:hd" + hd;
	}

	public static String constellation(String abbreviation) {
		return "con:" + abbreviation;
	}

	public static String planet(String id) {
		return "planet:" + id.toLowerCase(Locale.ROOT);
	}

	public static String moon(String id) {
		return "moon:" + id.toLowerCase(Locale.ROOT);
	}

	public static String deepSky(String id) {
		return "dso:" + id;
	}

	/** The kind of an id, or null if it isn't one of ours. */
	public static @Nullable Kind kind(String id) {
		int colon = id.indexOf(':');
		if (colon < 0) {
			return null;
		}
		String prefix = id.substring(0, colon);
		for (Kind kind : Kind.values()) {
			if (kind.prefix.equals(prefix)) {
				return kind;
			}
		}
		return null;
	}

	/** The part after the colon ("hip32349", "Lyr", "jupiter", "m31"). */
	public static String key(String id) {
		return id.substring(id.indexOf(':') + 1);
	}

	/** The Hipparcos number of a star id, or 0 (also 0 for an HD-keyed id). */
	public static int hip(String id) {
		return starNumber(id, "hip");
	}

	/** The Henry Draper number of an HD-keyed star id ({@code star:hd93308}), or 0. */
	public static int hd(String id) {
		return starNumber(id, "hd");
	}

	private static int starNumber(String id, String prefix) {
		if (kind(id) != Kind.STAR || !key(id).startsWith(prefix)) {
			return 0;
		}
		try {
			return Integer.parseInt(key(id).substring(prefix.length()));
		} catch (RuntimeException e) {
			return 0;
		}
	}
}
