package io.github.elixf7.realnightsky.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Dark nebula outlines (Phase 16), from {@code dark_nebulae.tsv}: traced by tools/build_dark_nebulae.py from our own
 * Milky Way map, so each outline follows the dark gap the player sees. No Minecraft imports.
 *
 * Plain idea: a dark nebula isn't drawn (pictures can only add light); it's the hole in the Milky Way's glow. We keep
 * its outline so the spyglass can tell when you're looking into it, show a faint dotted edge, and open its card.
 */
public final class DarkNebulaCatalog {
	public static final String RESOURCE = "/assets/realnightsky/data/dark_nebulae.tsv";

	/**
	 * One cloud's outline.
	 *
	 * @param id     the deep_sky.tsv id ("c99", "pipe", "great_rift")
	 * @param points unit vectors (equatorial J2000) around the edge, in order
	 * @param center unit vector at the outline's middle (the tangent point for the containment test)
	 * @param flat   the outline on the tangent plane at {@code center}: x east, y north, two floats per point
	 */
	public record Outline(String id, double[][] points, double[] center, double[] flat) {
		/** Whether a direction (unit vector, catalog frame) is inside this outline. */
		public boolean contains(double[] d) {
			double[][] basis = basis(center);
			double z = dot(d, center);
			if (z <= 0) {
				return false;
			}
			double x = dot(d, basis[0]) / z, y = dot(d, basis[1]) / z;
			boolean inside = false;
			int n = flat.length / 2;
			for (int i = 0, j = n - 1; i < n; j = i++) {
				double xi = flat[2 * i], yi = flat[2 * i + 1], xj = flat[2 * j], yj = flat[2 * j + 1];
				if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
					inside = !inside;
				}
			}
			return inside;
		}
	}

	public final List<Outline> outlines;

	private DarkNebulaCatalog(List<Outline> outlines) {
		this.outlines = Collections.unmodifiableList(outlines);
	}

	public @Nullable Outline byId(String id) {
		for (Outline o : outlines) {
			if (o.id().equals(id)) {
				return o;
			}
		}
		return null;
	}

	/** The cloud containing a direction (catalog frame), smallest first when they overlap (the Pipe inside the Rift's area). */
	public @Nullable Outline containing(double[] direction) {
		Outline best = null;
		double bestSize = Double.MAX_VALUE;
		for (Outline o : outlines) {
			if (o.contains(direction)) {
				double size = area(o);
				if (size < bestSize) {
					bestSize = size;
					best = o;
				}
			}
		}
		return best;
	}

	private static double area(Outline o) {
		double a = 0;
		int n = o.flat().length / 2;
		for (int i = 0, j = n - 1; i < n; j = i++) {
			a += o.flat()[2 * j] * o.flat()[2 * i + 1] - o.flat()[2 * i] * o.flat()[2 * j + 1];
		}
		return Math.abs(a) / 2;
	}

	public static DarkNebulaCatalog read(Reader reader) throws IOException {
		List<Outline> list = new ArrayList<>();
		BufferedReader in = new BufferedReader(reader);
		String line;
		while ((line = in.readLine()) != null) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] f = line.split("\t");
			String[] pts = f[1].split(";");
			double[][] points = new double[pts.length][];
			double[] sum = new double[3];
			for (int i = 0; i < pts.length; i++) {
				String[] rd = pts[i].split(",");
				double ra = Math.toRadians(Double.parseDouble(rd[0])), dec = Math.toRadians(Double.parseDouble(rd[1]));
				points[i] = new double[] {Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
				for (int k = 0; k < 3; k++) {
					sum[k] += points[i][k];
				}
			}
			double len = Math.sqrt(dot(sum, sum));
			double[] center = {sum[0] / len, sum[1] / len, sum[2] / len};
			double[][] basis = basis(center);
			double[] flat = new double[points.length * 2];
			for (int i = 0; i < points.length; i++) {
				double z = dot(points[i], center);
				flat[2 * i] = dot(points[i], basis[0]) / z;
				flat[2 * i + 1] = dot(points[i], basis[1]) / z;
			}
			list.add(new Outline(f[0], points, center, flat));
		}
		return new DarkNebulaCatalog(list);
	}

	public static DarkNebulaCatalog loadBundled() throws IOException {
		try (InputStream in = DarkNebulaCatalog.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("Missing " + RESOURCE);
			}
			return read(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}

	/** East and north unit vectors on the tangent plane at {@code c}. */
	static double[][] basis(double[] c) {
		double[] east = {-c[1], c[0], 0};
		double len = Math.hypot(east[0], east[1]);
		if (len < 1e-9) {
			east = new double[] {0, 1, 0};
		} else {
			east[0] /= len;
			east[1] /= len;
		}
		double[] north = {c[1] * east[2] - c[2] * east[1], c[2] * east[0] - c[0] * east[2], c[0] * east[1] - c[1] * east[0]};
		return new double[][] {east, north};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}
}
