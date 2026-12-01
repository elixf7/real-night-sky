package io.github.elixf7.realnightsky.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Which constellations have art, their texture names, and where each picture sits on the sky: three anchors, each
 * a point in the picture and the star under it. Loaded from {@code assets/realnightsky/data/constellation_art.tsv},
 * written by {@code tools/build_constellations.py --art}. Illustrations: Stellarium "modern" sky culture (Free Art
 * License), shrunk to pixel art. No Minecraft imports.
 */
public final class ConstellationArt {
	public static final String RESOURCE = "/assets/realnightsky/data/constellation_art.tsv";

	/** One illustration. {@code u, v}: anchor points in the picture (0..1, v down); {@code stars}: the stars under them. */
	public record Entry(String abbreviation, String texture, double[] u, double[] v, double[][] stars) {}

	public final List<Entry> entries;

	private ConstellationArt(List<Entry> entries) {
		this.entries = List.copyOf(entries);
	}

	public static ConstellationArt read(Reader in) throws IOException {
		List<Entry> entries = new ArrayList<>();
		BufferedReader reader = new BufferedReader(in);
		String line;
		int lineNumber = 0;
		while ((line = reader.readLine()) != null) {
			lineNumber++;
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] f = line.split("\t");
			if (f.length != 17) {
				throw new IOException("constellation_art.tsv line " + lineNumber + ": expected 17 fields, got " + f.length);
			}
			double[] u = new double[3];
			double[] v = new double[3];
			double[][] stars = new double[3][3];
			try {
				for (int a = 0; a < 3; a++) {
					int base = 2 + 5 * a;
					u[a] = Double.parseDouble(f[base]);
					v[a] = Double.parseDouble(f[base + 1]);
					for (int i = 0; i < 3; i++) {
						stars[a][i] = Double.parseDouble(f[base + 2 + i]);
					}
				}
			} catch (NumberFormatException e) {
				throw new IOException("constellation_art.tsv line " + lineNumber + ": bad number", e);
			}
			entries.add(new Entry(f[0], f[1], u, v, stars));
		}
		return new ConstellationArt(entries);
	}

	public static ConstellationArt loadBundled() throws IOException {
		try (InputStream in = ConstellationArt.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}
