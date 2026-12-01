package io.github.elixf7.realnightsky.learn;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The journal's ink sketches (Phase 10): small pixel drawings made from the real data, so every entry gets one
 * without hand-drawn art. No Minecraft imports; the journal screen draws the pixels 1:1 in GUI pixels, so they
 * match the book's own pixel size (playtest, 2026-11-25: single vanilla-size page, the artwork "looks good").
 *
 * Style: dark ink stars sized by brightness, brown ink lines that stop
 * short of the stars, pale pencil for anything not found yet.
 */
public final class Sketch {
	public static final int INK = 0xFF2E241A;
	public static final int INK_LINE = 0xFF6B5A44;
	public static final int PENCIL = 0xFFB7A481;
	public static final int SHADE = 0xFFA08A68;
	/** Star names on the sketch (navy ink). */
	public static final int NAME = 0xFF26407E;

	/**
	 * A text label. {@code beside}: (x, y) is a star and the screen puts the name to whichever side fits the page,
	 * using the real font; otherwise (x, y) is the text's top-center.
	 */
	public record Label(String text, int x, int y, int color, boolean beside) {}

	public final int width;
	public final int height;
	/** ARGB, 0 = transparent; row-major. */
	public final int[] pixels;
	public final List<Label> labels = new ArrayList<>();

	public Sketch(int width, int height) {
		this.width = width;
		this.height = height;
		this.pixels = new int[width * height];
	}

	public void set(int x, int y, int argb) {
		if (x >= 0 && y >= 0 && x < width && y < height) {
			pixels[y * width + x] = argb;
		}
	}

	public int get(int x, int y) {
		return x >= 0 && y >= 0 && x < width && y < height ? pixels[y * width + x] : 0;
	}

	/** A 1-pixel line that leaves {@code gap} pixels free at each end (so it doesn't touch the stars). */
	public void line(double x0, double y0, double x1, double y1, int argb, double gap) {
		double dx = x1 - x0, dy = y1 - y0, length = Math.hypot(dx, dy);
		int n = (int) Math.ceil(length);
		for (int i = 0; i <= n; i++) {
			double t = n == 0 ? 0 : (double) i / n, d = t * length;
			if (d < gap || d > length - gap) {
				continue;
			}
			set((int) Math.round(x0 + dx * t), (int) Math.round(y0 + dy * t), argb);
		}
	}

	/** An ink star: a big cross for the brightest, a small plus for bright ones, a 2×2 dot for faint ones. */
	public void star(int x, int y, double magnitude, int argb) {
		if (magnitude < 1.0) {
			for (int i = -3; i <= 3; i++) {
				set(x + i, y, argb);
				set(x, y + i, argb);
			}
			set(x - 1, y - 1, argb);
			set(x + 1, y - 1, argb);
			set(x - 1, y + 1, argb);
			set(x + 1, y + 1, argb);
		} else if (magnitude < 3.8) {
			for (int i = -2; i <= 2; i++) {
				set(x + i, y, argb);
				set(x, y + i, argb);
			}
		} else {
			set(x, y, argb);
			set(x + 1, y, argb);
			set(x, y + 1, argb);
			set(x + 1, y + 1, argb);
		}
	}

	/** A small dotted pencil ring (something not found yet). */
	public void ring(int x, int y, double radius, int argb) {
		for (int a = 0; a < 360; a += 30) {
			set((int) Math.round(x + radius * Math.cos(Math.toRadians(a))), (int) Math.round(y + radius * Math.sin(Math.toRadians(a))), argb);
		}
	}

	/** Whether anything was drawn in column/row ranges (for tests). */
	public boolean empty() {
		for (int p : pixels) {
			if (p != 0) {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------- constellation

	/** A figure star: its Hipparcos number, direction (equatorial unit vector) and magnitude. */
	public record FigureStar(int hip, double x, double y, double z, double magnitude) {}

	/**
	 * A constellation's stick figure, north up and east to the left (as you see it in the sky), fitted into the box.
	 *
	 * @param segments     pairs of indices into {@code stars}
	 * @param found        Hipparcos numbers you've found (inked); the rest are pencil
	 * @param names        proper names by Hipparcos number (labels for found stars, the brightest few)
	 * @param maxLabels    how many star names to write
	 */
	public static Sketch constellation(int width, int height, List<FigureStar> stars, List<int[]> segments, Set<Integer> found,
			Map<Integer, String> names, int maxLabels) {
		Sketch sketch = new Sketch(width, height);
		if (stars.isEmpty()) {
			return sketch;
		}
		double[][] p = project(stars, width, height, 5);
		for (int[] seg : segments) {
			boolean inked = found.contains(stars.get(seg[0]).hip()) && found.contains(stars.get(seg[1]).hip());
			double[] a = p[seg[0]], b = p[seg[1]];
			sketch.line(a[0], a[1], b[0], b[1], inked ? INK_LINE : PENCIL, 4.0);
		}
		// Faint first, so bright stars draw on top.
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < stars.size(); i++) {
			order.add(i);
		}
		order.sort((i, j) -> Double.compare(stars.get(j).magnitude(), stars.get(i).magnitude()));
		for (int i : order) {
			FigureStar s = stars.get(i);
			int x = (int) Math.round(p[i][0]), y = (int) Math.round(p[i][1]);
			if (found.contains(s.hip())) {
				sketch.star(x, y, s.magnitude(), INK);
			} else {
				sketch.ring(x, y, 2.0, PENCIL);
			}
		}
		// Names for the brightest found, named stars.
		int labeled = 0;
		for (int k = order.size() - 1; k >= 0 && labeled < maxLabels; k--) {
			FigureStar s = stars.get(order.get(k));
			String name = names.get(s.hip());
			if (name != null && found.contains(s.hip())) {
				sketch.labels.add(new Label(name, (int) Math.round(p[order.get(k)][0]), (int) Math.round(p[order.get(k)][1]), NAME, true));
				labeled++;
			}
		}
		return sketch;
	}

	/**
	 * Gnomonic projection around the figure's middle, north up, east left, scaled to fit with a margin.
	 *
	 * @return pixel positions (x, y) per star
	 */
	public static double[][] project(List<FigureStar> stars, int width, int height, int margin) {
		double cx = 0, cy = 0, cz = 0;
		for (FigureStar s : stars) {
			cx += s.x();
			cy += s.y();
			cz += s.z();
		}
		double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
		cx /= len;
		cy /= len;
		cz /= len;
		// North in the tangent plane: the pole minus its part along the center.
		double nx = -cz * cx, ny = -cz * cy, nz = 1 - cz * cz;
		double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (nl < 1e-9) { // centered on a pole: pick any north
			nx = 1;
			ny = 0;
			nz = 0;
			nl = 1;
		}
		nx /= nl;
		ny /= nl;
		nz /= nl;
		// East = north × center.
		double ex = ny * cz - nz * cy, ey = nz * cx - nx * cz, ez = nx * cy - ny * cx;
		double[][] out = new double[stars.size()][2];
		double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY, minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < stars.size(); i++) {
			FigureStar s = stars.get(i);
			double d = Math.max(1e-6, s.x() * cx + s.y() * cy + s.z() * cz);
			double east = (s.x() * ex + s.y() * ey + s.z() * ez) / d;
			double north = (s.x() * nx + s.y() * ny + s.z() * nz) / d;
			out[i][0] = -east;
			out[i][1] = -north;
			minX = Math.min(minX, out[i][0]);
			maxX = Math.max(maxX, out[i][0]);
			minY = Math.min(minY, out[i][1]);
			maxY = Math.max(maxY, out[i][1]);
		}
		double spanX = Math.max(1e-6, maxX - minX), spanY = Math.max(1e-6, maxY - minY);
		double scale = Math.min((width - 2.0 * margin) / spanX, (height - 2.0 * margin) / spanY);
		double offX = (width - spanX * scale) / 2, offY = (height - spanY * scale) / 2;
		for (double[] o : out) {
			o[0] = offX + (o[0] - minX) * scale;
			o[1] = offY + (o[1] - minY) * scale;
		}
		return out;
	}

	/** Unique figure stars and segments from line ends (each end carries its own star). */
	public static List<FigureStar> uniqueStars(int[] ahip, int[] bhip, float[][] a, float[][] b, float[] amag, float[] bmag, List<int[]> segmentsOut) {
		Map<Integer, Integer> index = new LinkedHashMap<>();
		List<FigureStar> stars = new ArrayList<>();
		for (int s = 0; s < ahip.length; s++) {
			int ia = indexOf(index, stars, ahip[s], a[s], amag[s]);
			int ib = indexOf(index, stars, bhip[s], b[s], bmag[s]);
			segmentsOut.add(new int[] {ia, ib});
		}
		return stars;
	}

	private static int indexOf(Map<Integer, Integer> index, List<FigureStar> stars, int hip, float[] v, float mag) {
		Integer i = index.get(hip);
		if (i == null) {
			i = stars.size();
			index.put(hip, i);
			stars.add(new FigureStar(hip, v[0], v[1], v[2], mag));
		}
		return i;
	}

	// ---------------------------------------------------------------- deep sky

	/**
	 * An observer's sketch of a nebula, cluster or galaxy: its true shape and tilt (north up, east left), drawn the way
	 * people sketch at the eyepiece: stippled glow for galaxies and nebulae, a ring for planetary nebulae, ink dots for
	 * clusters. The same object always gets the same dots ({@code seed}).
	 *
	 * @param kind the DeepSkyCatalog.Kind name (GALAXY, NEBULA, PLANETARY_NEBULA, OPEN_CLUSTER, GLOBULAR_CLUSTER, STARS)
	 */
	public static Sketch deepSky(String kind, float majorArcmin, float minorArcmin, float positionAngle, int width, int height, int seed) {
		Sketch sketch = new Sketch(width, height);
		java.util.Random random = new java.util.Random(seed);
		double major = Math.max(1.0, majorArcmin);
		double minor = minorArcmin > 0 ? Math.max(major * 0.12, minorArcmin) : major;
		boolean round = kind.equals("GLOBULAR_CLUSTER") || kind.equals("OPEN_CLUSTER") || kind.equals("STARS");
		if (round) {
			minor = Math.max(minor, major * 0.8);
		}
		double pa = Math.toRadians(Float.isNaN(positionAngle) ? 0.0 : positionAngle);
		// Major axis on screen: north is up (−y), east is left (−x).
		double ux = -Math.sin(pa), uy = -Math.cos(pa);
		double vx = -uy, vy = ux;
		double extentX = Math.abs(ux) * major + Math.abs(vx) * minor;
		double extentY = Math.abs(uy) * major + Math.abs(vy) * minor;
		double scale = Math.min((width - 16) / extentX, (height - 8) / extentY);
		double a = major * scale / 2, b = minor * scale / 2;
		double cx = width / 2.0, cy = height / 2.0;
		switch (kind) {
			case "PLANETARY_NEBULA" -> {
				a = Math.min(a, height * 0.3);
				b = Math.min(b, a);
				for (int t = 0; t < 360; t += 2) {
					double c = Math.cos(Math.toRadians(t)), s = Math.sin(Math.toRadians(t));
					for (double k : new double[] {1.0, 0.82}) {
						double ex = k * (a * c * ux + b * s * vx), ey = k * (a * c * uy + b * s * vy);
						sketch.set((int) Math.round(cx + ex), (int) Math.round(cy + ey), k == 1.0 ? INK : INK_LINE);
					}
				}
				sketch.set((int) cx, (int) cy, PENCIL);
			}
			case "OPEN_CLUSTER", "STARS" -> {
				int n = 26;
				for (int i = 0; i < n; i++) {
					double r = Math.sqrt(random.nextDouble()), t = random.nextDouble() * 2 * Math.PI;
					int x = (int) Math.round(cx + r * (a * Math.cos(t) * ux + b * Math.sin(t) * vx));
					int y = (int) Math.round(cy + r * (a * Math.cos(t) * uy + b * Math.sin(t) * vy));
					sketch.star(x, y, random.nextDouble() < 0.2 ? 3.0 : 5.0, i < 18 ? INK : INK_LINE);
				}
			}
			case "GLOBULAR_CLUSTER" -> {
				for (int i = 0; i < 160; i++) {
					double r = Math.pow(random.nextDouble(), 1.8), t = random.nextDouble() * 2 * Math.PI;
					int x = (int) Math.round(cx + r * a * Math.cos(t)), y = (int) Math.round(cy + r * a * Math.sin(t));
					sketch.set(x, y, r < 0.35 ? INK : r < 0.7 ? INK_LINE : PENCIL);
				}
			}
			default -> { // galaxies and nebulae: stippled glow, densest in the middle
				boolean galaxy = kind.equals("GALAXY");
				int dots = (int) Math.min(900, 2.2 * Math.PI * a * b) + 40;
				for (int i = 0; i < dots; i++) {
					double r = galaxy ? Math.pow(random.nextDouble(), 1.6) : Math.sqrt(random.nextDouble());
					double t = random.nextDouble() * 2 * Math.PI;
					double wobble = galaxy ? 1.0 : 0.75 + 0.5 * Math.abs(Math.sin(3 * t + seed));
					int x = (int) Math.round(cx + r * wobble * (a * Math.cos(t) * ux + b * Math.sin(t) * vx));
					int y = (int) Math.round(cy + r * wobble * (a * Math.cos(t) * uy + b * Math.sin(t) * vy));
					if (sketch.get(x, y) == 0) {
						sketch.set(x, y, r < 0.25 ? INK_LINE : r < 0.6 ? SHADE : PENCIL);
					}
				}
				if (galaxy) {
					sketch.set((int) cx, (int) cy, INK);
					sketch.set((int) cx + 1, (int) cy, INK);
					sketch.set((int) cx, (int) cy + 1, INK);
					sketch.set((int) cx + 1, (int) cy + 1, INK);
				}
			}
		}
		return sketch;
	}

	// ---------------------------------------------------------------- planet

	/**
	 * An observer's sketch of a planet: an ink disc with its bands (Jupiter, Saturn) or a plain disc, with its moons as
	 * dots at their real offsets (scaled), and their initials below.
	 *
	 * @param bands       draw belts across the disc
	 * @param ring        draw a ring (Saturn), with this tilt (0 = edge-on, 1 = wide open)
	 * @param moonOffsets moon positions in disc radii east (negative = left... see below) and north; null = none.
	 *                    x is screen right (west), y is screen down (south)
	 * @param moonLetters one letter per moon
	 * @param hidden      moons behind the planet (pencil)
	 */
	public static Sketch planet(int width, int height, int radius, boolean bands, double ring, double[][] moonOffsets, String[] moonLetters,
			boolean[] hidden, double moonScale) {
		Sketch sketch = new Sketch(width, height);
		int cx = width / 2, cy = height / 2 - 3;
		for (int y = -radius; y <= radius; y++) {
			for (int x = -radius; x <= radius; x++) {
				double d = x * x + y * y;
				if (d > radius * radius + radius * 0.6) {
					continue;
				}
				boolean edge = d > (radius - 1.2) * (radius - 1.2);
				boolean band = bands && ((y >= -radius / 2 && y <= -radius / 4) || (y >= radius / 7 && y <= radius / 3));
				boolean shade = x + y > radius * 0.5 && (x + 2 * y) % 3 == 0;
				int col = 0;
				if (edge) {
					col = INK;
				} else if (band) {
					col = (x + y) % 2 == 0 ? INK_LINE : SHADE;
				} else if (shade) {
					col = PENCIL;
				}
				if (col != 0) {
					sketch.set(cx + x, cy + y, col);
				}
			}
		}
		if (ring > 0.0) {
			double rx = radius * 2.2, ry = Math.max(1.0, radius * 2.2 * ring * 0.45);
			for (int a = 0; a < 360; a += 2) {
				double t = Math.toRadians(a);
				int x = (int) Math.round(cx + rx * Math.cos(t)), y = (int) Math.round(cy + ry * Math.sin(t));
				boolean behind = Math.sin(t) < 0 && Math.abs(x - cx) < radius && Math.abs(y - cy) < radius;
				if (!behind) {
					sketch.set(x, y, INK);
				}
			}
		}
		if (moonOffsets != null) {
			for (int m = 0; m < moonOffsets.length; m++) {
				int x = (int) Math.round(cx + moonOffsets[m][0] * radius * moonScale);
				int y = (int) Math.round(cy + moonOffsets[m][1] * radius * moonScale);
				x = Math.max(2, Math.min(width - 3, x));
				y = Math.max(2, Math.min(height - 12, y));
				int col = hidden[m] ? PENCIL : INK;
				sketch.set(x, y, col);
				sketch.set(x + 1, y, col);
				sketch.set(x, y + 1, col);
				sketch.set(x + 1, y + 1, col);
				// The letter goes under the moon, or above it when that would touch the disc.
				boolean nearDisc = Math.abs(x - cx) < radius + 5 && y >= cy - radius - 2;
				sketch.labels.add(new Label(moonLetters[m], x + 1, nearDisc ? y - 10 : y + 4, hidden[m] ? PENCIL : 0xFF6F6355, false));
			}
		}
		return sketch;
	}
}
