package io.github.elixf7.realnightsky.data;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The asteroid, comet and spacecraft paths from JPL Horizons (Phase 17), as built by {@code tools/build_small_bodies.py}.
 *
 * Plain idea: for each body, a list of snapshots of where it is around the Sun and how fast it's moving, every 10 or
 * 30 days (every day near Encke's perihelia), from 2025 to 2045. {@link io.github.elixf7.realnightsky.astro.SmallBodies}
 * draws a smooth curve between neighboring snapshots. No Minecraft imports.
 *
 * Times here are TT days since J2000 (TDB in the file; the two differ by under 2 ms).
 */
public final class SmallBodyTable {
	public static final String RESOURCE = "/assets/realnightsky/data/small_bodies.bin";
	private static final int VERSION = 1;
	private static final double J2000 = 2451545.0;

	/**
	 * Rows at a constant step.
	 *
	 * @param start first row's time (TT days since J2000)
	 * @param step  days between rows
	 * @param data  6 floats per row: x, y, z (AU) and vx, vy, vz (AU/day), Sun-centered, equatorial J2000
	 */
	public record Segment(double start, double step, int rows, float[] data) {
		public double end() {
			return start + step * (rows - 1);
		}
	}

	/**
	 * One body's path.
	 *
	 * @param perihelia closest approaches to the Sun inside the table (TT days since J2000; comets only)
	 */
	public record Track(String id, double[] perihelia, Segment[] segments) {
		public double first() {
			return segments[0].start();
		}

		public double last() {
			return segments[segments.length - 1].end();
		}

		/** The segment holding {@code tt}, or null outside the table. */
		public @Nullable Segment segment(double tt) {
			if (tt < first() || tt > last()) {
				return null;
			}
			// A handful of segments at most (Encke has 13): a linear scan is fastest.
			for (Segment s : segments) {
				if (tt <= s.end()) {
					return s;
				}
			}
			return segments[segments.length - 1];
		}
	}

	private final Map<String, Track> tracks;
	public final int bytes;

	private SmallBodyTable(Map<String, Track> tracks, int bytes) {
		this.tracks = tracks;
		this.bytes = bytes;
	}

	/** The body's track, or null if the file has none for it. */
	public @Nullable Track track(String id) {
		return tracks.get(id);
	}

	public int size() {
		return tracks.size();
	}

	public static SmallBodyTable read(InputStream in) throws IOException {
		byte[] bytes = in.readAllBytes();
		ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
		byte[] magic = new byte[4];
		b.get(magic);
		if (!"SKSB".equals(new String(magic, StandardCharsets.US_ASCII))) {
			throw new IOException("Not a small-body table");
		}
		int version = b.getInt();
		if (version != VERSION) {
			throw new IOException("Unsupported small-body table version " + version);
		}
		int count = b.getInt();
		Map<String, Track> tracks = new HashMap<>();
		for (int i = 0; i < count; i++) {
			byte[] name = new byte[b.get() & 0xFF];
			b.get(name);
			double[] perihelia = new double[b.getInt()];
			for (int k = 0; k < perihelia.length; k++) {
				perihelia[k] = b.getDouble() - J2000;
			}
			Segment[] segments = new Segment[b.getInt()];
			for (int k = 0; k < segments.length; k++) {
				double start = b.getDouble() - J2000;
				double step = b.getFloat();
				int rows = b.getInt();
				float[] data = new float[rows * 6];
				b.asFloatBuffer().get(data);
				b.position(b.position() + data.length * 4);
				segments[k] = new Segment(start, step, rows, data);
			}
			String id = new String(name, StandardCharsets.US_ASCII);
			tracks.put(id, new Track(id, perihelia, segments));
		}
		return new SmallBodyTable(tracks, bytes.length);
	}

	public static SmallBodyTable loadBundled() throws IOException {
		try (InputStream in = SmallBodyTable.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing resource " + RESOURCE);
			}
			return read(in);
		}
	}
}
