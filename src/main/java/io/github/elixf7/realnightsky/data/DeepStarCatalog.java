package io.github.elixf7.realnightsky.data;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * The deeper spyglass stars (Phase 13, D-023): about 500,000 stars from AT-HYG v4.0 (Tycho-2 based) that
 * {@link StarCatalog} doesn't have. They fill HYG's gaps between magnitude 6.5 and 9, and add a new layer from 9 to
 * 10.5 that shows only at high zoom. Loaded from {@code assets/realnightsky/data/deep_stars.bin}, written by
 * tools/build_deep_stars.py (see that script for the format).
 *
 * Plain idea: the same parallel arrays as {@link StarCatalog}, but only what the renderer and a short card need:
 * position, magnitude, color, distance and the Tycho-2 number. Sorted brightest first, so a magnitude limit is a
 * prefix. No Minecraft imports.
 */
public final class DeepStarCatalog {
	public static final String RESOURCE = "/assets/realnightsky/data/deep_stars.bin";
	private static final byte[] MAGIC = {'S', 'K', 'Y', 'D'};
	private static final int VERSION = 1;
	static final int RECORD_BYTES = 15;

	public final int count;
	/** Unit vectors in the equatorial J2000 frame, like {@link StarCatalog}. */
	public final float[] x;
	public final float[] y;
	public final float[] z;
	/** Johnson V magnitude (converted from Tycho VT by the build tool). */
	public final float[] mag;
	/** B-V color index; NaN when unknown. */
	public final float[] bv;
	/** Distance in light-years (Gaia DR3 for nearly all); NaN when unknown. */
	public final float[] distanceLy;
	/** Tycho-2 number packed as tyc1 << 18 | tyc2 << 2 | tyc3; 0 when the star has none. */
	public final int[] tycho;
	/** Index into {@link #constellations}, or -1. */
	public final byte[] constellation;
	/** Constellation abbreviations ("And", "Ori", ...), as in AT-HYG. */
	public final String[] constellations;

	private DeepStarCatalog(int count, String[] constellations) {
		this.count = count;
		this.constellations = constellations;
		constellation = new byte[count];
		x = new float[count];
		y = new float[count];
		z = new float[count];
		mag = new float[count];
		bv = new float[count];
		distanceLy = new float[count];
		tycho = new int[count];
	}

	/** A deeper star as a selection or a Find target (distinct from a HYG star's Integer index). */
	public record Ref(int index) {}

	/** The star with this Tycho-2 designation ("TYC 4669-731-1", "tyc 4669-731-1" or "4669-731-1"), or -1. */
	public int findTycho(String text) {
		String t = text.trim().toLowerCase(java.util.Locale.ROOT);
		if (t.startsWith("tyc")) {
			t = t.substring(3).trim();
		}
		String[] parts = t.split("-");
		if (parts.length != 3) {
			return -1;
		}
		int code;
		try {
			code = Integer.parseInt(parts[0]) << 18 | Integer.parseInt(parts[1]) << 2 | Integer.parseInt(parts[2]);
		} catch (NumberFormatException e) {
			return -1;
		}
		for (int i = 0; i < count; i++) {
			if (tycho[i] == code) {
				return i;
			}
		}
		return -1;
	}

	public static DeepStarCatalog read(InputStream in) throws IOException {
		DataInputStream data = new DataInputStream(in);
		byte[] magic = new byte[4];
		data.readFully(magic);
		if (!Arrays.equals(magic, MAGIC)) {
			throw new IOException("Not a Real Night Sky deep-star file (bad magic)");
		}
		ByteBuffer header = ByteBuffer.wrap(data.readNBytes(9)).order(ByteOrder.LITTLE_ENDIAN);
		if (header.remaining() < 9) {
			throw new IOException("Deep-star file header truncated");
		}
		int version = header.getInt();
		int count = header.getInt();
		int constellationCount = header.get() & 0xFF;
		if (version != VERSION) {
			throw new IOException("Unsupported deep-star file version " + version);
		}
		if (count < 0) {
			throw new IOException("Bad deep-star count " + count);
		}
		byte[] codes = data.readNBytes(constellationCount * 3);
		if (codes.length != constellationCount * 3) {
			throw new IOException("Deep-star file constellation table truncated");
		}
		String[] constellations = new String[constellationCount];
		for (int k = 0; k < constellationCount; k++) {
			constellations[k] = new String(codes, k * 3, 3, java.nio.charset.StandardCharsets.US_ASCII);
		}
		byte[] bytes = data.readNBytes(count * RECORD_BYTES);
		if (bytes.length != count * RECORD_BYTES) {
			throw new IOException("Deep-star file truncated");
		}
		ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
		DeepStarCatalog c = new DeepStarCatalog(count, constellations);
		for (int i = 0; i < count; i++) {
			int o = i * RECORD_BYTES;
			int raCode = (bytes[o] & 0xFF) | (bytes[o + 1] & 0xFF) << 8 | (bytes[o + 2] & 0xFF) << 16;
			int decCode = (bytes[o + 3] & 0xFF) | (bytes[o + 4] & 0xFF) << 8 | (bytes[o + 5] & 0xFF) << 16;
			double ra = raCode / 16777216.0 * 2.0 * Math.PI;
			double dec = decCode / 16777215.0 * Math.PI - Math.PI / 2.0;
			double cosDec = Math.cos(dec);
			c.x[i] = (float) (cosDec * Math.cos(ra));
			c.y[i] = (float) (cosDec * Math.sin(ra));
			c.z[i] = (float) Math.sin(dec);
			c.mag[i] = 6.0F + (bytes[o + 6] & 0xFF) / 50.0F;
			int bvCode = bytes[o + 7] & 0xFF;
			c.bv[i] = bvCode == 255 ? Float.NaN : bvCode / 80.0F - 0.5F;
			int distCode = b.getShort(o + 8) & 0xFFFF;
			c.distanceLy[i] = distCode == 65535 ? Float.NaN : (float) Math.pow(10.0, distCode / 8000.0);
			c.tycho[i] = b.getInt(o + 10);
			int con = bytes[o + 14] & 0xFF;
			c.constellation[i] = con == 255 || con >= constellationCount ? -1 : (byte) con;
		}
		return c;
	}

	public static DeepStarCatalog loadBundled() throws IOException {
		try (InputStream in = DeepStarCatalog.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(in);
		}
	}

	/** Index of the first star fainter than {@code magnitude} (the catalog is sorted, so [0, result) is the prefix). */
	public int countBrighterThan(float magnitude) {
		int lo = 0, hi = count;
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (mag[mid] <= magnitude) {
				lo = mid + 1;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	/** Star i's constellation abbreviation ("Ori"), or null. */
	public String constellationCode(int i) {
		int c = constellation[i];
		return c < 0 ? null : constellations[c];
	}

	/** Star i's Tycho-2 designation ("TYC 4669-731-1"), or null when it has none. */
	public String tychoName(int i) {
		int t = tycho[i];
		if (t == 0) {
			return null;
		}
		return "TYC " + (t >>> 18) + "-" + ((t >>> 2) & 0xFFFF) + "-" + (t & 3);
	}
}
