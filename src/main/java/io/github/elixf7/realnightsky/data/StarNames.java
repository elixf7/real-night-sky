package io.github.elixf7.realnightsky.data;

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
 * Star names by Hipparcos number, from {@code assets/realnightsky/data/star_names.tsv} (HYG v4.1: proper names and
 * Bayer/Flamsteed designations; written by tools/build_star_catalog.py). No Minecraft imports.
 */
public final class StarNames {
	public static final String RESOURCE = "/assets/realnightsky/data/star_names.tsv";

	/** @param bayerFlamsteed HYG's packed designation, e.g. "58Alp Ori", "Alp1Cen", "80    UMa"; may be empty */
	public record Entry(String proper, String bayerFlamsteed) {}

	private final Map<Integer, Entry> byHip;

	private StarNames(Map<Integer, Entry> byHip) {
		this.byHip = byHip;
	}

	public static StarNames read(Reader reader) throws IOException {
		Map<Integer, Entry> map = new HashMap<>();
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
			String[] cells = line.split("\t", -1);
			if (cells.length < 3) {
				throw new IOException("Bad star name row: " + line);
			}
			map.put(Integer.parseInt(cells[0]), new Entry(cells[1], cells[2]));
		}
		return new StarNames(map);
	}

	public static StarNames loadBundled() throws IOException {
		try (InputStream in = StarNames.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	/** Names for a Hipparcos number, or null. */
	public @Nullable Entry get(int hip) {
		return hip == 0 ? null : byHip.get(hip);
	}

	public int size() {
		return byHip.size();
	}
}
