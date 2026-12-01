package io.github.elixf7.realnightsky.data;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The bundled star catalog (HYG v4.1, mag <= 9.0), loaded from {@code assets/realnightsky/data/stars.bin}.
 * Written by tools/build_star_catalog.py; see that script for the file format (v3).
 *
 * Plain idea: one row per star, but stored as parallel arrays (all x's together, all magnitudes together...),
 * which is fast to load and fast to loop over when building the sky. Stars are sorted brightest first, so the
 * naked-eye sky (mag <= 6.5) is the first {@link #nakedEyeCount} stars and the rest only show through the spyglass.
 * Positions are unit vectors in the equatorial J2000 frame: +X toward RA 0h, +Y toward RA 6h, +Z toward the
 * north celestial pole. Besides what the renderer needs, each star carries the facts its info card shows
 * (Phase 7): constellation, distance, luminosity, spectral type, variable/multiple flags. No Minecraft imports.
 */
public final class StarCatalog {
	public static final String RESOURCE = "/assets/realnightsky/data/stars.bin";
	private static final byte[] MAGIC = {'S', 'K', 'Y', 'W'};
	private static final int VERSION = 3;
	private static final int RECORD_BYTES = 52;
	/** Faintest star of the naked-eye sky; fainter stars are the spyglass tier. */
	public static final float NAKED_EYE_LIMIT = 6.5F;
	/** Spectral classes in file order (code 1 = 'O'). */
	public static final String SPECTRAL_CLASSES = "OBAFGKMWCSNLTYD";

	public static final byte FLAG_VARIABLE = 1;
	public static final byte FLAG_MULTIPLE = 2;
	/** Brightness swings of 0.5 magnitude or more (Mira, Algol, Betelgeuse...). */
	public static final byte FLAG_STRONG_VARIABLE = 4;

	public final int count;
	/** Stars with mag <= {@link #NAKED_EYE_LIMIT} (a prefix of the arrays). */
	public final int nakedEyeCount;
	public final float[] x;
	public final float[] y;
	public final float[] z;
	public final float[] mag;
	/** B-V color index; NaN when unknown. */
	public final float[] bv;
	/** Hipparcos number; 0 when the star has none. */
	public final int[] hip;
	/** Henry Draper number; 0 when the star has none. */
	public final int[] hd;
	/** Distance in light-years; NaN when unknown or unreliable. */
	public final float[] distanceLy;
	/** Visual luminosity in Suns; NaN when unknown. */
	public final float[] luminosity;
	/** Index into {@link #constellations}, or -1. */
	public final byte[] constellation;
	/** Spectral class code: 0 unknown, else 1 + index into {@link #SPECTRAL_CLASSES}. */
	public final byte[] spectralClass;
	/** Spectral subclass × 10 (0..254), or 255 (as an unsigned byte) when unknown. */
	public final byte[] spectralSubclass;
	/** Luminosity class code: 0 unknown, 1 hypergiant, 2 supergiant, 3 bright giant, 4 giant, 5 subgiant, 6 dwarf, 7 subdwarf, 8 white dwarf. */
	public final byte[] luminosityClass;
	/** {@link #FLAG_VARIABLE}, {@link #FLAG_MULTIPLE}, {@link #FLAG_STRONG_VARIABLE}. */
	public final byte[] flags;
	/** Radial velocity in km/s (+ = moving away); NaN when unknown. */
	public final float[] radialVelocity;
	/** Proper motion across the sky, milliarcseconds per year; NaN when unknown. */
	public final float[] properMotion;
	/** Constellation abbreviations ("And", "Ori", ...), as in HYG. */
	public final String[] constellations;
	/**
	 * Whether index order is the sky's brightness ranking (the bundled catalog). False for a one-star catalog made for
	 * a deeper star's card (Phase 13), whose "rank 1" means nothing.
	 */
	public final boolean ranked;

	private StarCatalog(int count, String[] constellations) {
		this.count = count;
		this.constellations = constellations;
		this.x = new float[count];
		this.y = new float[count];
		this.z = new float[count];
		this.mag = new float[count];
		this.bv = new float[count];
		this.hip = new int[count];
		this.hd = new int[count];
		this.distanceLy = new float[count];
		this.luminosity = new float[count];
		this.constellation = new byte[count];
		this.spectralClass = new byte[count];
		this.spectralSubclass = new byte[count];
		this.luminosityClass = new byte[count];
		this.flags = new byte[count];
		this.radialVelocity = new float[count];
		this.properMotion = new float[count];
		this.nakedEyeCount = 0; // known only after reading; read() copies into the final catalog
		this.ranked = true;
	}

	private StarCatalog(StarCatalog loaded, int nakedEyeCount) {
		this.count = loaded.count;
		this.nakedEyeCount = nakedEyeCount;
		this.constellations = loaded.constellations;
		this.x = loaded.x;
		this.y = loaded.y;
		this.z = loaded.z;
		this.mag = loaded.mag;
		this.bv = loaded.bv;
		this.hip = loaded.hip;
		this.hd = loaded.hd;
		this.distanceLy = loaded.distanceLy;
		this.luminosity = loaded.luminosity;
		this.constellation = loaded.constellation;
		this.spectralClass = loaded.spectralClass;
		this.spectralSubclass = loaded.spectralSubclass;
		this.luminosityClass = loaded.luminosityClass;
		this.flags = loaded.flags;
		this.radialVelocity = loaded.radialVelocity;
		this.properMotion = loaded.properMotion;
		this.ranked = loaded.ranked;
	}

	private StarCatalog(String[] constellations, boolean ranked) {
		this.count = 1;
		this.nakedEyeCount = 0;
		this.constellations = constellations;
		this.ranked = ranked;
		this.x = new float[1];
		this.y = new float[1];
		this.z = new float[1];
		this.mag = new float[1];
		this.bv = new float[1];
		this.hip = new int[1];
		this.hd = new int[1];
		this.distanceLy = new float[1];
		this.luminosity = new float[1];
		this.constellation = new byte[1];
		this.spectralClass = new byte[1];
		this.spectralSubclass = new byte[1];
		this.luminosityClass = new byte[1];
		this.flags = new byte[1];
		this.radialVelocity = new float[] {Float.NaN};
		this.properMotion = new float[] {Float.NaN};
	}

	/**
	 * A catalog of one star from the deeper list (Phase 13), so its card and facts come from the same code as every
	 * other star. Unranked; no spectral type (the color stands in), no HIP/HD number. Visual luminosity is worked out
	 * from the magnitude and distance, as HYG does.
	 */
	public static StarCatalog single(DeepStarCatalog deep, int i) {
		StarCatalog c = new StarCatalog(deep.constellations, false);
		c.x[0] = deep.x[i];
		c.y[0] = deep.y[i];
		c.z[0] = deep.z[i];
		c.mag[0] = deep.mag[i];
		c.bv[0] = deep.bv[i];
		c.distanceLy[0] = deep.distanceLy[i];
		float ly = deep.distanceLy[i];
		c.luminosity[0] = Float.isNaN(ly) || ly <= 0.0F ? Float.NaN
			: (float) Math.pow(10.0, (4.85 - (deep.mag[i] - 5.0 * Math.log10(ly / 3.26156 / 10.0))) / 2.5);
		c.constellation[0] = deep.constellation[i];
		c.spectralSubclass[0] = (byte) 255;
		return c;
	}

	public static StarCatalog read(InputStream in) throws IOException {
		DataInputStream data = new DataInputStream(in);
		byte[] magic = new byte[4];
		data.readFully(magic);
		if (!Arrays.equals(magic, MAGIC)) {
			throw new IOException("Not a Real Night Sky star file (bad magic)");
		}
		ByteBuffer header = ByteBuffer.wrap(data.readNBytes(9)).order(ByteOrder.LITTLE_ENDIAN);
		if (header.remaining() < 9) {
			throw new IOException("Star file header truncated");
		}
		int version = header.getInt();
		int count = header.getInt();
		int constellationCount = header.get() & 0xFF;
		if (version != VERSION) {
			throw new IOException("Unsupported star file version " + version);
		}
		if (count < 0) {
			throw new IOException("Bad star count " + count);
		}
		byte[] codes = data.readNBytes(constellationCount * 3);
		if (codes.length != constellationCount * 3) {
			throw new IOException("Star file constellation table truncated");
		}
		String[] constellations = new String[constellationCount];
		for (int c = 0; c < constellationCount; c++) {
			constellations[c] = new String(codes, c * 3, 3, StandardCharsets.US_ASCII);
		}
		byte[] body = data.readNBytes(count * RECORD_BYTES);
		if (body.length != count * RECORD_BYTES) {
			throw new IOException("Star file truncated: expected " + count + " records");
		}
		ByteBuffer records = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
		StarCatalog catalog = new StarCatalog(count, constellations);
		int nakedEye = 0;
		for (int i = 0; i < count; i++) {
			catalog.x[i] = records.getFloat();
			catalog.y[i] = records.getFloat();
			catalog.z[i] = records.getFloat();
			catalog.mag[i] = records.getFloat();
			catalog.bv[i] = records.getFloat();
			catalog.hip[i] = records.getInt();
			catalog.hd[i] = records.getInt();
			catalog.distanceLy[i] = records.getFloat();
			catalog.luminosity[i] = records.getFloat();
			int con = records.get() & 0xFF;
			catalog.constellation[i] = (byte) (con < constellationCount ? con : -1);
			catalog.spectralClass[i] = records.get();
			catalog.spectralSubclass[i] = records.get();
			catalog.luminosityClass[i] = records.get();
			catalog.flags[i] = records.get();
			records.position(records.position() + 3);
			catalog.radialVelocity[i] = records.getFloat();
			catalog.properMotion[i] = records.getFloat();
			if (catalog.mag[i] <= NAKED_EYE_LIMIT) {
				nakedEye = i + 1;
			}
		}
		return new StarCatalog(catalog, nakedEye);
	}

	/** Loads the bundled catalog from the mod's resources. */
	public static StarCatalog loadBundled() throws IOException {
		try (InputStream in = StarCatalog.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(in);
		}
	}

	/** Star i's constellation abbreviation ("Ori"), or null. */
	public String constellationCode(int i) {
		int c = constellation[i];
		return c < 0 ? null : constellations[c];
	}

	/** Star i's spectral class letter ('O', 'B', ...), or 0 when unknown. */
	public char spectralLetter(int i) {
		int code = spectralClass[i] & 0xFF;
		return code == 0 || code > SPECTRAL_CLASSES.length() ? 0 : SPECTRAL_CLASSES.charAt(code - 1);
	}

	/** Star i's spectral subclass (e.g. 2.5), or NaN when unknown. */
	public float spectralSubclass(int i) {
		int sub = spectralSubclass[i] & 0xFF;
		return sub == 255 ? Float.NaN : sub / 10.0F;
	}

	public boolean hasFlag(int i, byte flag) {
		return (flags[i] & flag) != 0;
	}
}
