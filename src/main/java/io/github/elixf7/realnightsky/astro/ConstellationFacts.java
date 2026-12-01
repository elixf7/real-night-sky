package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The "In the sky" facts on a constellation card (Phase 7). No Minecraft imports.
 *
 * Plain idea: the size rank and who first drew it come from a small table ({@code constellation_facts.tsv}, IAU
 * areas). Everything else is worked out from the star catalog: its brightest star, where it sits on the sky, and so
 * which month it's best seen in the evening, or whether it never sets or never rises at your latitude.
 */
public final class ConstellationFacts {
	public static final String RESOURCE = "/assets/realnightsky/data/constellation_facts.tsv";

	public enum Visibility { SEASONAL, ALWAYS_UP, NEVER_RISES }

	/** One table row. */
	public record Row(double areaSquareDegrees, int rank, String origin) {}

	/**
	 * @param brightestStar catalog index of its brightest star, or -1
	 * @param bestMonth     1-12: the month its middle is due south (north, below the equator) around 9 pm
	 */
	public record Facts(@Nullable Row row, int brightestStar, int bestMonth, Visibility visibility) {}

	/** Local sidereal time at 9 pm on January 1 (hours); it gains 2 hours a month. */
	private static final double LST_9PM_JANUARY = 3.7;

	private final Map<String, Row> rows;

	private ConstellationFacts(Map<String, Row> rows) {
		this.rows = rows;
	}

	public static ConstellationFacts read(Reader reader) throws IOException {
		Map<String, Row> map = new HashMap<>();
		BufferedReader in = new BufferedReader(reader);
		String line;
		boolean header = true;
		while ((line = in.readLine()) != null) {
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			if (header) {
				header = false;
				continue;
			}
			String[] cells = line.split("\t");
			if (cells.length < 4) {
				throw new IOException("Bad constellation facts row: " + line);
			}
			map.put(cells[0], new Row(Double.parseDouble(cells[1]), Integer.parseInt(cells[2]), cells[3]));
		}
		return new ConstellationFacts(map);
	}

	public static ConstellationFacts loadBundled() throws IOException {
		try (InputStream in = ConstellationFacts.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	public int size() {
		return rows.size();
	}

	public @Nullable Row row(String code) {
		return rows.get(code);
	}

	/** The card facts for constellation {@code code} ("Ori"), seen from {@code latitudeDegrees}. */
	public Facts facts(String code, StarCatalog catalog, double latitudeDegrees) {
		int brightest = -1;
		double sx = 0.0, sy = 0.0, sz = 0.0;
		int members = 0;
		for (int i = 0; i < catalog.count; i++) {
			if (!code.equals(catalog.constellationCode(i))) {
				continue;
			}
			if (brightest < 0) {
				brightest = i; // sorted brightest first
			}
			if (catalog.mag[i] <= 5.0F) {
				sx += catalog.x[i];
				sy += catalog.y[i];
				sz += catalog.z[i];
				members++;
			}
		}
		if (members == 0 && brightest >= 0) {
			sx = catalog.x[brightest];
			sy = catalog.y[brightest];
			sz = catalog.z[brightest];
		}
		double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (length == 0.0) {
			return new Facts(rows.get(code), brightest, 1, Visibility.SEASONAL);
		}
		double raHours = (Math.toDegrees(Math.atan2(sy, sx)) / 15.0 + 24.0) % 24.0;
		double decDegrees = Math.toDegrees(Math.asin(sz / length));
		return new Facts(rows.get(code), brightest, bestMonth(raHours), visibility(decDegrees, latitudeDegrees));
	}

	/** 1-12: the month whose evenings (9 pm) have this right ascension due south. */
	public static int bestMonth(double raHours) {
		double months = (raHours - LST_9PM_JANUARY) / 2.0;
		int month = (int) Math.floorMod(Math.round(months), 12L);
		return month + 1;
	}

	/** Whether a point at this declination never sets, never rises, or rises and sets at this latitude. */
	static Visibility visibility(double decDegrees, double latitudeDegrees) {
		if (latitudeDegrees >= 0.0) {
			if (decDegrees > 90.0 - latitudeDegrees) {
				return Visibility.ALWAYS_UP;
			}
			if (decDegrees < latitudeDegrees - 90.0) {
				return Visibility.NEVER_RISES;
			}
		} else {
			if (decDegrees < -90.0 - latitudeDegrees) {
				return Visibility.ALWAYS_UP;
			}
			if (decDegrees > 90.0 + latitudeDegrees) {
				return Visibility.NEVER_RISES;
			}
		}
		return Visibility.SEASONAL;
	}

	/** English ordinal: 1st, 2nd, 3rd, 11th, 22nd, 26th. */
	public static String ordinal(int n) {
		int lastTwo = n % 100;
		String suffix = lastTwo >= 11 && lastTwo <= 13 ? "th" : switch (n % 10) {
			case 1 -> "st";
			case 2 -> "nd";
			case 3 -> "rd";
			default -> "th";
		};
		return n + suffix;
	}
}
