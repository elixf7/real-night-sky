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
 * The 88 constellation stick figures (Stellarium "modern" sky culture), loaded from
 * {@code assets/realnightsky/data/constellations.tsv}. Written by tools/build_constellations.py; see that script for the
 * file format.
 *
 * Plain idea: a figure is a list of straight lines between pairs of stars. Every line end carries its own star
 * position and magnitude, so this doesn't depend on the star catalog. All lines of one constellation sit next to
 * each other: constellation c owns segments {@code first[c]} up to (not including) {@code first[c + 1]}.
 * Positions are unit vectors in the equatorial J2000 frame, like {@link StarCatalog}. No Minecraft imports.
 */
public final class ConstellationCatalog {
	public static final String RESOURCE = "/assets/realnightsky/data/constellations.tsv";

	/** IAU abbreviation per constellation, e.g. "Ori". Names live in the lang file: realnightsky.constellation.Ori. */
	public final String[] abbreviation;
	/** Segment range per constellation; length = constellations + 1. */
	public final int[] first;
	public final int segments;
	/** Segment ends A and B: Hipparcos numbers (the same star has the same number), unit vectors, magnitudes. */
	public final int[] ahip, bhip;
	public final float[] ax, ay, az, amag;
	public final float[] bx, by, bz, bmag;

	private ConstellationCatalog(List<String> abbreviations, List<Integer> firsts, List<float[]> rows) {
		abbreviation = abbreviations.toArray(new String[0]);
		first = new int[firsts.size() + 1];
		for (int c = 0; c < firsts.size(); c++) {
			first[c] = firsts.get(c);
		}
		segments = rows.size();
		first[firsts.size()] = segments;
		ahip = new int[segments];
		bhip = new int[segments];
		ax = new float[segments];
		ay = new float[segments];
		az = new float[segments];
		amag = new float[segments];
		bx = new float[segments];
		by = new float[segments];
		bz = new float[segments];
		bmag = new float[segments];
		for (int s = 0; s < segments; s++) {
			float[] r = rows.get(s);
			ahip[s] = (int) r[0];
			ax[s] = r[1];
			ay[s] = r[2];
			az[s] = r[3];
			amag[s] = r[4];
			bhip[s] = (int) r[5];
			bx[s] = r[6];
			by[s] = r[7];
			bz[s] = r[8];
			bmag[s] = r[9];
		}
	}

	public int count() {
		return abbreviation.length;
	}

	/** Index of a constellation by its IAU abbreviation, or -1. */
	public int indexOf(String abbr) {
		for (int c = 0; c < abbreviation.length; c++) {
			if (abbreviation[c].equals(abbr)) {
				return c;
			}
		}
		return -1;
	}

	public static ConstellationCatalog read(Reader in) throws IOException {
		List<String> abbreviations = new ArrayList<>();
		List<Integer> firsts = new ArrayList<>();
		List<float[]> rows = new ArrayList<>();
		BufferedReader reader = new BufferedReader(in);
		String line;
		int lineNumber = 0;
		while ((line = reader.readLine()) != null) {
			lineNumber++;
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] fields = line.split("\t");
			if (fields.length != 11) {
				throw new IOException("constellations.tsv line " + lineNumber + ": expected 11 fields, got " + fields.length);
			}
			String abbr = fields[0];
			if (abbreviations.isEmpty() || !abbreviations.getLast().equals(abbr)) {
				if (abbreviations.contains(abbr)) {
					throw new IOException("constellations.tsv line " + lineNumber + ": " + abbr + " is split up");
				}
				abbreviations.add(abbr);
				firsts.add(rows.size());
			}
			float[] row = new float[10];
			try {
				for (int i = 0; i < 10; i++) {
					// HIP numbers (fields 1 and 6) fit a float exactly: all are below 2^24.
					row[i] = i % 5 == 0 ? Integer.parseInt(fields[i + 1]) : Float.parseFloat(fields[i + 1]);
				}
			} catch (NumberFormatException e) {
				throw new IOException("constellations.tsv line " + lineNumber + ": bad number", e);
			}
			rows.add(row);
		}
		return new ConstellationCatalog(abbreviations, firsts, rows);
	}

	/** Loads the bundled figures from the mod's resources. */
	public static ConstellationCatalog loadBundled() throws IOException {
		try (InputStream in = ConstellationCatalog.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}
