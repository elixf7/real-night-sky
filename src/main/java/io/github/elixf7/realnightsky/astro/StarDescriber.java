package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Turns a catalog star into what its info card says (Phase 7): name, type in plain words, brightness, distance and a
 * fact. No Minecraft imports: text comes out as {@link Text} (a translation key with arguments, or a literal), which
 * the HUD turns into Minecraft text, so everything stays translatable and testable.
 */
public final class StarDescriber {
	/** A piece of card text: a translation key with arguments, or (key null) a literal string. */
	public record Text(@Nullable String key, String literal, Object... args) {
		public static Text tr(String key, Object... args) {
			return new Text(key, "", args);
		}

		public static Text lit(String literal) {
			return new Text(null, literal);
		}
	}

	/** How the name is colored, like item rarity: named stars stand out. */
	public enum Fame { NAMED, CATALOG }

	/**
	 * Everything on a star's card.
	 *
	 * @param icon         sprite name under {@code textures/gui/sprites/object/}
	 * @param subtitle     second line under the name, or null
	 * @param constellation constellation abbreviation ("Ori"), or null
	 * @param distance     null when unknown
	 * @param handFactKey  the hand-written fact's key, if this star might have one (the HUD checks it exists)
	 * @param computedFact sentences used when there's no hand-written fact
	 * @param named        has a proper name (the chime plays)
	 * @param colorRgb     the star's drawn color (chime pitch)
	 */
	public record Card(String icon, Fame fame, Text name, @Nullable Text subtitle, @Nullable String constellation, Text type,
		Text magnitude, @Nullable Text magnitudeHint, @Nullable Text distance, @Nullable String handFactKey,
		List<Text> computedFact, boolean named, float bv) {}

	private static final String[] GREEK = {"Alp", "Alpha", "Bet", "Beta", "Gam", "Gamma", "Del", "Delta", "Eps", "Epsilon",
		"Zet", "Zeta", "Eta", "Eta", "The", "Theta", "Iot", "Iota", "Kap", "Kappa", "Lam", "Lambda", "Mu", "Mu", "Nu", "Nu",
		"Xi", "Xi", "Omi", "Omicron", "Pi", "Pi", "Rho", "Rho", "Sig", "Sigma", "Tau", "Tau", "Ups", "Upsilon", "Phi", "Phi",
		"Chi", "Chi", "Psi", "Psi", "Ome", "Omega"};

	/** Latin genitive of each constellation, for Bayer and Flamsteed names ("Alpha Orionis"). */
	public static final Map<String, String> GENITIVE = Map.ofEntries(
		Map.entry("And", "Andromedae"), Map.entry("Ant", "Antliae"), Map.entry("Aps", "Apodis"), Map.entry("Aqr", "Aquarii"),
		Map.entry("Aql", "Aquilae"), Map.entry("Ara", "Arae"), Map.entry("Ari", "Arietis"), Map.entry("Aur", "Aurigae"),
		Map.entry("Boo", "Boötis"), Map.entry("Cae", "Caeli"), Map.entry("Cam", "Camelopardalis"), Map.entry("Cnc", "Cancri"),
		Map.entry("CVn", "Canum Venaticorum"), Map.entry("CMa", "Canis Majoris"), Map.entry("CMi", "Canis Minoris"),
		Map.entry("Cap", "Capricorni"), Map.entry("Car", "Carinae"), Map.entry("Cas", "Cassiopeiae"), Map.entry("Cen", "Centauri"),
		Map.entry("Cep", "Cephei"), Map.entry("Cet", "Ceti"), Map.entry("Cha", "Chamaeleontis"), Map.entry("Cir", "Circini"),
		Map.entry("Col", "Columbae"), Map.entry("Com", "Comae Berenices"), Map.entry("CrA", "Coronae Australis"),
		Map.entry("CrB", "Coronae Borealis"), Map.entry("Crv", "Corvi"), Map.entry("Crt", "Crateris"), Map.entry("Cru", "Crucis"),
		Map.entry("Cyg", "Cygni"), Map.entry("Del", "Delphini"), Map.entry("Dor", "Doradus"), Map.entry("Dra", "Draconis"),
		Map.entry("Equ", "Equulei"), Map.entry("Eri", "Eridani"), Map.entry("For", "Fornacis"), Map.entry("Gem", "Geminorum"),
		Map.entry("Gru", "Gruis"), Map.entry("Her", "Herculis"), Map.entry("Hor", "Horologii"), Map.entry("Hya", "Hydrae"),
		Map.entry("Hyi", "Hydri"), Map.entry("Ind", "Indi"), Map.entry("Lac", "Lacertae"), Map.entry("Leo", "Leonis"),
		Map.entry("LMi", "Leonis Minoris"), Map.entry("Lep", "Leporis"), Map.entry("Lib", "Librae"), Map.entry("Lup", "Lupi"),
		Map.entry("Lyn", "Lyncis"), Map.entry("Lyr", "Lyrae"), Map.entry("Men", "Mensae"), Map.entry("Mic", "Microscopii"),
		Map.entry("Mon", "Monocerotis"), Map.entry("Mus", "Muscae"), Map.entry("Nor", "Normae"), Map.entry("Oct", "Octantis"),
		Map.entry("Oph", "Ophiuchi"), Map.entry("Ori", "Orionis"), Map.entry("Pav", "Pavonis"), Map.entry("Peg", "Pegasi"),
		Map.entry("Per", "Persei"), Map.entry("Phe", "Phoenicis"), Map.entry("Pic", "Pictoris"), Map.entry("Psc", "Piscium"),
		Map.entry("PsA", "Piscis Austrini"), Map.entry("Pup", "Puppis"), Map.entry("Pyx", "Pyxidis"), Map.entry("Ret", "Reticuli"),
		Map.entry("Sge", "Sagittae"), Map.entry("Sgr", "Sagittarii"), Map.entry("Sco", "Scorpii"), Map.entry("Scl", "Sculptoris"),
		Map.entry("Sct", "Scuti"), Map.entry("Ser", "Serpentis"), Map.entry("Sex", "Sextantis"), Map.entry("Tau", "Tauri"),
		Map.entry("Tel", "Telescopii"), Map.entry("Tri", "Trianguli"), Map.entry("TrA", "Trianguli Australis"),
		Map.entry("Tuc", "Tucanae"), Map.entry("UMa", "Ursae Majoris"), Map.entry("UMi", "Ursae Minoris"),
		Map.entry("Vel", "Velorum"), Map.entry("Vir", "Virginis"), Map.entry("Vol", "Volantis"), Map.entry("Vul", "Vulpeculae"));

	/** Typical main-sequence luminosity (Suns) per class O, B, A, F, G, K, M: to guess giants when HYG has no class. */
	private static final float[] MAIN_SEQUENCE_LUMINOSITY = {50_000F, 500F, 20F, 3F, 1F, 0.3F, 0.03F};

	private StarDescriber() {}

	/**
	 * Builds the card for catalog star i.
	 *
	 * @param currentYear the real-world year, for "the light you see left it in …"
	 */
	public static Card describe(StarCatalog catalog, int i, @Nullable StarNames names, int currentYear) {
		return describe(catalog, i, names, currentYear, 0L);
	}

	/** As above, with tonight's facts (they rotate each in-game night). */
	public static Card describe(StarCatalog catalog, int i, @Nullable StarNames names, int currentYear, long night) {
		StarNames.Entry entry = names == null ? null : names.get(catalog.hip[i]);
		String proper = entry == null ? "" : entry.proper();
		String designation = entry == null ? null : designation(entry.bayerFlamsteed());
		String catalogName = catalog.hip[i] != 0 ? "HIP " + catalog.hip[i] : catalog.hd[i] != 0 ? "HD " + catalog.hd[i] : null;

		Text name;
		Text subtitle;
		if (!proper.isEmpty()) {
			name = Text.lit(proper);
			subtitle = designation != null ? Text.lit(designation) : catalogName != null ? Text.lit(catalogName) : null;
		} else if (designation != null) {
			name = Text.lit(designation);
			subtitle = catalogName != null ? Text.lit(catalogName) : null;
		} else if (catalogName != null) {
			name = Text.lit(catalogName);
			subtitle = catalog.hip[i] != 0 && catalog.hd[i] != 0 ? Text.lit("HD " + catalog.hd[i]) : null;
		} else {
			name = Text.tr("realnightsky.card.unnamed_star");
			subtitle = null;
		}

		char letter = catalog.spectralLetter(i);
		int sizeClass = sizeClass(catalog, i, letter);
		String color = colorWord(letter, catalog.bv[i]);
		Text type = type(letter, color, sizeClass);

		float mag = catalog.mag[i];
		Text magnitude = Text.tr("realnightsky.card.magnitude", String.format(Locale.ROOT, "%.1f", mag));
		Text hint = Text.tr("realnightsky.card.magnitude_hint." + brightnessWord(mag));
		float ly = catalog.distanceLy[i];
		Text distance = Float.isNaN(ly) ? null : Text.tr("realnightsky.card.distance", formatDistance(ly));

		boolean alpha = entry != null && entry.bayerFlamsteed().replaceAll("^[0-9]+", "").startsWith("Alp");
		List<Text> fact = StarFacts.facts(catalog, i, currentYear, alpha, night);
		String handFact = catalog.hip[i] != 0 ? "realnightsky.fact.star." + catalog.hip[i] : null;
		String icon = icon(letter, color, sizeClass, catalog.hasFlag(i, StarCatalog.FLAG_STRONG_VARIABLE));
		return new Card(icon, proper.isEmpty() ? Fame.CATALOG : Fame.NAMED, name, subtitle, catalog.constellationCode(i), type,
			magnitude, hint, distance, handFact, fact, !proper.isEmpty(), catalog.bv[i]);
	}

	/**
	 * A deeper star's card (Phase 13): the same type, magnitude, distance and computed facts as any star, named by
	 * its Tycho-2 number. No hand-written fact and no chime (these stars have no names).
	 */
	public static Card describeDeep(DeepStarCatalog deep, int i, int currentYear, long night) {
		Card c = describe(StarCatalog.single(deep, i), 0, null, currentYear, night);
		String tycho = deep.tychoName(i);
		Text name = tycho != null ? Text.lit(tycho) : Text.tr("realnightsky.card.unnamed_star");
		return new Card(c.icon(), Fame.CATALOG, name, Text.tr("realnightsky.card.deep_star"), c.constellation(), c.type(), c.magnitude(),
			c.magnitudeHint(), c.distance(), null, c.computedFact(), false, c.bv());
	}

	/** True if the star's Bayer letter is Alpha (for "labeled Alpha, yet not the brightest"). */
	public static boolean bayerAlpha(@Nullable StarNames names, int hip) {
		StarNames.Entry entry = names == null || hip == 0 ? null : names.get(hip);
		return entry != null && entry.bayerFlamsteed().replaceAll("^[0-9]+", "").startsWith("Alp");
	}

	/**
	 * HYG's packed Bayer/Flamsteed designation in words: "58Alp Ori" → "Alpha Orionis", "Alp1Cen" → "Alpha¹ Centauri",
	 * "80    UMa" → "80 Ursae Majoris". Null if there's none or it can't be read.
	 */
	public static @Nullable String designation(@Nullable String packed) {
		if (packed == null || packed.length() < 4) {
			return null;
		}
		String con = packed.substring(packed.length() - 3);
		String genitive = GENITIVE.get(con);
		if (genitive == null) {
			return null;
		}
		String prefix = packed.substring(0, packed.length() - 3);
		int digits = 0;
		while (digits < prefix.length() && Character.isDigit(prefix.charAt(digits))) {
			digits++;
		}
		String flamsteed = prefix.substring(0, digits);
		String rest = prefix.substring(digits);
		String bayer = rest.length() >= 3 ? rest.substring(0, 3).trim() : rest.trim();
		String superscript = rest.length() >= 4 ? rest.substring(3, 4).trim() : "";
		if (!bayer.isEmpty()) {
			String greek = greek(bayer);
			if (greek == null) {
				return null;
			}
			return greek + superscript(superscript) + " " + genitive;
		}
		return flamsteed.isEmpty() ? null : flamsteed + " " + genitive;
	}

	private static @Nullable String greek(String abbreviation) {
		for (int k = 0; k < GREEK.length; k += 2) {
			if (GREEK[k].equals(abbreviation)) {
				return GREEK[k + 1];
			}
		}
		return null;
	}

	private static String superscript(String digit) {
		return switch (digit) {
			case "1" -> "¹";
			case "2" -> "²";
			case "3" -> "³";
			case "" -> "";
			default -> digit;
		};
	}

	/**
	 * Size class code as in {@link StarCatalog#luminosityClass}; when the catalog has none, guessed from how bright
	 * the star really is compared with a normal star of its color (much brighter = a giant).
	 */
	static int sizeClass(StarCatalog catalog, int i, char letter) {
		int code = catalog.luminosityClass[i];
		if (code != 0) {
			return code;
		}
		int k = "OBAFGKM".indexOf(letter);
		float lum = catalog.luminosity[i];
		if (k < 0 || Float.isNaN(lum)) {
			return letter == 'D' ? 8 : 0;
		}
		float ratio = lum / MAIN_SEQUENCE_LUMINOSITY[k];
		if (ratio > 1000.0F && lum > 5000.0F) {
			return 2;
		}
		return ratio > 15.0F ? 4 : 6;
	}

	/** Color word key part: blue, blue_white, white, yellow_white, yellow, orange, red; from the class, else B-V. */
	static String colorWord(char letter, float bv) {
		switch (letter) {
			case 'O', 'W': return "blue";
			case 'B': return "blue_white";
			case 'A': return "white";
			case 'F': return "yellow_white";
			case 'G': return "yellow";
			case 'K': return "orange";
			case 'M', 'C', 'S', 'N': return "red";
			case 'D': return "white";
			default:
				if (Float.isNaN(bv)) {
					return "white";
				}
				return bv < -0.25F ? "blue" : bv < 0.0F ? "blue_white" : bv < 0.3F ? "white" : bv < 0.58F ? "yellow_white"
					: bv < 0.81F ? "yellow" : bv < 1.4F ? "orange" : "red";
		}
	}

	private static Text type(char letter, String color, int sizeClass) {
		switch (letter) {
			case 'D': return Text.tr("realnightsky.star.kind.white_dwarf");
			case 'W': return Text.tr("realnightsky.star.kind.wolf_rayet");
			case 'C', 'N', 'S': return Text.tr("realnightsky.star.kind.carbon");
			case 'L', 'T', 'Y': return Text.tr("realnightsky.star.kind.brown_dwarf");
			default: break;
		}
		String size = switch (sizeClass) {
			case 1 -> "hypergiant";
			case 2 -> "supergiant";
			case 3 -> "bright_giant";
			case 4 -> "giant";
			case 5 -> "subgiant";
			case 7 -> "subdwarf";
			case 8 -> "white_dwarf";
			case 6 -> letter == 'G' || letter == 'K' || letter == 'M' ? "dwarf" : "star";
			default -> "star";
		};
		if (sizeClass == 8) {
			return Text.tr("realnightsky.star.kind.white_dwarf");
		}
		return Text.tr("realnightsky.card.type", Text.tr("realnightsky.star.color." + color), Text.tr("realnightsky.star.size." + size));
	}

	/**
	 * Icon sprite name, e.g. "star_red_supergiant": the star's color, drawn bigger for giants and supergiants;
	 * strongly variable stars (except supergiants) get a wavy line under them instead of the giant size.
	 */
	static String icon(char letter, String color, int sizeClass, boolean variable) {
		if (letter == 'D' || sizeClass == 8) {
			return "star_white_dwarf";
		}
		if (sizeClass == 1 || sizeClass == 2 || letter == 'W') {
			return "star_" + color + "_supergiant"; // Wolf-Rayet stars are the stripped cores of supergiants
		}
		if (variable) {
			return "star_" + color + "_variable"; // a big swing in brightness says more than "giant" (Mira)
		}
		if (sizeClass == 3 || sizeClass == 4) {
			return "star_" + color + "_giant";
		}
		return "star_" + color;
	}

	/** brightest, bright, easy, faint, spyglass. */
	public static String brightnessWord(float mag) {
		return mag < 1.0F ? "brightest" : mag < 2.5F ? "bright" : mag < 4.5F ? "easy" : mag <= 6.5F ? "faint" : "spyglass";
	}

	/** "4.4", "25", "498", "1,344", "12,400" light-years. */
	static String formatDistance(float ly) {
		if (ly < 20.0F) {
			return String.format(Locale.ROOT, "%.1f", ly);
		}
		long rounded = ly < 10_000.0F ? Math.round(ly) : Math.round(ly / 100.0) * 100;
		return String.format(Locale.ROOT, "%,d", rounded);
	}

	/** "1.8", "34", "120", "13,000". */
	static String formatTimes(float lum) {
		if (lum < 10.0F) {
			return String.format(Locale.ROOT, "%.1f", lum);
		}
		if (lum < 1000.0F) {
			return Integer.toString(Math.round(lum));
		}
		double magnitude = Math.pow(10, Math.floor(Math.log10(lum)) - 1);
		return String.format(Locale.ROOT, "%,d", Math.round(Math.round(lum / magnitude) * magnitude));
	}
}
