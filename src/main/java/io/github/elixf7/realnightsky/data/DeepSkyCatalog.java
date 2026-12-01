package io.github.elixf7.realnightsky.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The deep-sky objects: all 110 Messier objects and 7 famous naked-eye extras (Phase 9), plus all 109 Caldwell objects,
 * everything in OpenNGC to magnitude 10.5 and a few famous nebulae (Phase 16), from
 * {@code deep_sky.tsv} (built by tools/build_deep_sky.py from OpenNGC, CC BY-SA 4.0). No Minecraft imports.
 *
 * Plain idea: one row per object with where it is, how bright and big it is, how far away, which way it's tilted,
 * whether you can see it without the spyglass, and which picture to paint for it.
 */
public final class DeepSkyCatalog {
	public static final String RESOURCE = "/assets/realnightsky/data/deep_sky.tsv";

	/** The broad kind, which picks the card icon and subtitle. */
	public enum Kind {
		GALAXY("galaxy"), NEBULA("nebula"), PLANETARY_NEBULA("planetary_nebula"), OPEN_CLUSTER("open_cluster"),
		GLOBULAR_CLUSTER("globular_cluster"), STARS("open_cluster"), DARK_NEBULA("nebula");

		/** Icon sprite name (textures/gui/sprites/object/). */
		public final String icon;

		Kind(String icon) {
			this.icon = icon;
		}

		static Kind of(String type) {
			if (type.endsWith("galaxy") || type.endsWith("galaxies") || type.equals("barred_spiral") || type.startsWith("dwarf_")) {
				return GALAXY;
			}
			return switch (type) {
				case "planetary_nebula" -> PLANETARY_NEBULA;
				case "open_cluster" -> OPEN_CLUSTER;
				case "globular_cluster" -> GLOBULAR_CLUSTER;
				case "double_star", "asterism", "star_cloud" -> STARS;
				case "dark_nebula" -> DARK_NEBULA;
				default -> NEBULA;
			};
		}
	}

	/**
	 * One object.
	 *
	 * @param id          stable id ("m31", "omega_centauri"); lang key {@code realnightsky.dso.<id>}
	 * @param messier     Messier number, or 0
	 * @param source      catalog designation in OpenNGC ("NGC0224", "C014")
	 * @param type        specific type key ("spiral_galaxy", "star_forming"...)
	 * @param direction   unit vector, equatorial J2000
	 * @param major       major axis, arcminutes
	 * @param minor       minor axis, arcminutes
	 * @param positionAngle major axis angle, degrees from north through east
	 * @param distanceLy  rough distance, light-years
	 * @param constellation IAU code ("And")
	 * @param nakedEye    visible without the spyglass (behaves like a planet)
	 * @param painter     which picture painter to use ("m31", "galaxy:...", "part" for card-only, "dark", "none"...)
	 * @param caldwell    Caldwell number, or 0
	 * @param designation catalog name for the card ("NGC 224", "Barnard 33"), or "" when there's none
	 * @param alsoKnownAs other catalog names of parts drawn as this object ("NGC 6995")
	 * @param cardMagnitude magnitude for the card, NaN to hide it (a cloud's catalog value is often its lighting star's);
	 *                    {@code magnitude} is the one brightness uses
	 * @param redGlow     shines mostly in deep-red hydrogen light, which the eye barely sees (Phase 16 nebulae)
	 */
	public record Entry(String id, int messier, String source, String type, Kind kind, double raDeg, double decDeg,
		double[] direction, float magnitude, float major, float minor, float positionAngle, long distanceLy,
		String constellation, boolean nakedEye, String painter, int caldwell, String designation, List<String> alsoKnownAs,
		float cardMagnitude, boolean redGlow) {

		/** Drawn as part of another object's picture: a card and a click target, no picture of its own. */
		public boolean partOnly() {
			return "part".equals(painter);
		}
	}

	public final List<Entry> entries;
	private final Map<String, Entry> byId = new HashMap<>();

	private DeepSkyCatalog(List<Entry> entries) {
		this.entries = Collections.unmodifiableList(entries);
		for (Entry e : entries) {
			byId.put(e.id(), e);
		}
	}

	public @Nullable Entry byId(String id) {
		return byId.get(id.toLowerCase(Locale.ROOT));
	}

	public @Nullable Entry messier(int number) {
		return byId.get("m" + number);
	}

	public @Nullable Entry caldwell(int number) {
		for (Entry e : entries) {
			if (e.caldwell() == number) {
				return e;
			}
		}
		return null;
	}

	public static DeepSkyCatalog read(Reader reader) throws IOException {
		List<Entry> list = new ArrayList<>();
		BufferedReader in = new BufferedReader(reader);
		String line;
		while ((line = in.readLine()) != null) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] f = line.split("\t");
			if (f.length < 14) {
				throw new IOException("Bad deep-sky row: " + line);
			}
			double ra = Double.parseDouble(f[4]);
			double dec = Double.parseDouble(f[5]);
			double a = Math.toRadians(ra);
			double d = Math.toRadians(dec);
			double[] dir = {Math.cos(d) * Math.cos(a), Math.cos(d) * Math.sin(a), Math.sin(d)};
			float magnitude = Float.parseFloat(f[6]);
			int caldwell = f.length > 14 ? Integer.parseInt(f[14]) : 0;
			String designation = f.length > 15 && !"-".equals(f[15]) ? f[15] : "";
			List<String> aka = f.length > 16 && !"-".equals(f[16]) ? List.of(f[16].split(",")) : List.of();
			float cardMagnitude = magnitude;
			boolean red = false;
			for (String flag : f.length > 17 ? f[17].split(",") : new String[0]) {
				red |= flag.equals("red");
				if (flag.equals("magest") || flag.equals("nomag")) {
					cardMagnitude = Float.NaN;
				} else if (flag.startsWith("cardmag=")) {
					cardMagnitude = Float.parseFloat(flag.substring(8));
				}
			}
			list.add(new Entry(f[0], Integer.parseInt(f[1]), f[2], f[3], Kind.of(f[3]), ra, dec, dir, magnitude,
				Float.parseFloat(f[7]), Float.parseFloat(f[8]), Float.parseFloat(f[9]), Long.parseLong(f[10]), f[11],
				"1".equals(f[12]), f[13], caldwell, designation, aka, cardMagnitude, red));
		}
		return new DeepSkyCatalog(list);
	}

	public static DeepSkyCatalog loadBundled() throws IOException {
		try (InputStream in = DeepSkyCatalog.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}
