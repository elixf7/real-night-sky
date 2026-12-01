package io.github.elixf7.realnightsky.render;

import java.util.ArrayList;
import java.util.List;

/**
 * Paints the spyglass pictures of nebulae, star clusters and galaxies (Phase 9) as clean pixel art. No Minecraft
 * imports, so it's unit-tested and runs on a helper thread.
 *
 * Plain idea (playtest, 2026-11-25: "clean and satisfying ... but still accurate", look B at 3 px): each object is described
 * by a few smooth "density" layers (a galaxy's warm core and its bluer disk, a nebula's pink wings and teal heart).
 * For every texel we add the layers up and sort the total into a handful of brightness bands; each band is one flat
 * color from a hand-picked ramp. Lone stray texels are cleaned away and a one-texel checkerboard softens each step
 * between bands. Stars inside the object ("sparkles": a globular cluster's stars, a galaxy's pink star-forming spots)
 * aren't painted in: {@link #sparkles} lists them and the renderer draws them as real star squares, so they grow with
 * the zoom like every other star (playtest, 2026-11-25: painted ones shrank while zooming). Shapes keep the object's real
 * size, tilt and layout; only the colors and the crispness are artistic.
 *
 * Coordinates: shapes are written in arcminutes on a north-up sky, x to the right (west) and y down (south), the way
 * you'd see a photo of the object. The picture itself is upright on screen; a 2×2 matrix says where north and east
 * point on screen right now, so the sky's turning is honored.
 */
public final class DeepSkyPainter {
	/** Pictures never get bigger than this many texels across (the texel grows instead). */
	public static final int MAX_SIZE = 1024;

	/** Density layers at a point (arcminutes, x west/right, y south/down), written into {@code out}. */
	interface Field {
		void eval(float x, float y, float[] out);
	}

	/**
	 * How to paint one object.
	 *
	 * @param ramps    color ramp per layer, dark to bright (RGB)
	 * @param priority weight per layer when choosing which layer's color a texel takes
	 * @param bands    density thresholds for each band
	 * @param extent   radius (arcminutes, before boost) the picture must cover
	 * @param boost    drawn this many times its real size (tiny objects)
	 * @param sparkles pixel stars: x, y (arcminutes), big (0/1), rgb, alpha (0..1), five floats each
	 */
	record Design(Field field, int[][] ramps, float[] priority, float[] bands, float extent, float boost, float[] sparkles) {
		int layers() {
			return ramps.length;
		}
	}

	/**
	 * One painting job.
	 *
	 * @param arcminPerTexel picture scale
	 * @param eastX, eastY   unit direction of east on screen (x right, y up)
	 * @param northX, northY unit direction of north on screen
	 * @param gain           density multiplier (naked-eye smudges use less, so only the brightest bands show)
	 * @param sqrt           square-root the colors (shader packs that square them)
	 * @param windowSize     0 to paint the whole object; else paint only a square this many texels wide (Phase 13:
	 *                       objects bigger than the screen at high zoom, so texels stay 3 px instead of growing)
	 * @param offsetX, offsetY where the window's center is, in texels from the object's center (screen x right, y up)
	 */
	public record Request(String painter, float major, float minor, float positionAngle, float arcminPerTexel,
		float eastX, float eastY, float northX, float northY, float gain, boolean sqrt, int windowSize, int offsetX, int offsetY) {

		/** The whole object. */
		public Request(String painter, float major, float minor, float positionAngle, float arcminPerTexel,
				float eastX, float eastY, float northX, float northY, float gain, boolean sqrt) {
			this(painter, major, minor, positionAngle, arcminPerTexel, eastX, eastY, northX, northY, gain, sqrt, 0, 0, 0);
		}

		boolean windowed() {
			return windowSize > 0;
		}
	}

	/** A painted picture: {@code size × size} ARGB, row 0 at the bottom (v grows upward on the quad). */
	public record Picture(int size, int[] pixels) {}

	private DeepSkyPainter() {}

	// ---------------------------------------------------------------- public API

	/** Designs are built once per object and detail tier (some generate hundreds of sparkles); painting threads share them. */
	private static final java.util.Map<String, Design> DESIGNS = new java.util.concurrent.ConcurrentHashMap<>();

	private static Design cached(String painter, float major, float minor, float pa, int tier) {
		return DESIGNS.computeIfAbsent(painter + "|" + major + "|" + minor + "|" + pa + "|" + tier, k -> design(painter, major, minor, pa, tier));
	}

	/** The design's size and boost don't depend on the tier, so any tier will do for them. */
	private static Design base(String painter, float major, float minor, float pa) {
		return cached(painter, major, minor, pa, T2);
	}

	// ---------------------------------------------------------------- detail tiers (Phase 14)

	/** Detail tiers by how many texels the object spans: blob, main shape, structure, fine structure, huge. */
	public static final int T0 = 0, T1 = 1, T2 = 2, T3 = 3, T4 = 4;
	/**
	 * Small objects are drawn at least this many texels across (up to their design's boost) and grow into their true
	 * size as you zoom in, so the highest zoom is honest (Phase 14; before, a fixed "drawn 3× bigger").
	 */
	static final float MIN_TEXELS = 24.0F;
	/** Sparkles (stars inside the picture) shown at each tier; a design lists its most important ones first. */
	static final int[] SPARKLES_BY_TIER = {0, 12, 80, 400, Integer.MAX_VALUE};

	/** The tier for an object drawn this many texels across. */
	public static int tier(float texelsAcross) {
		return texelsAcross < 6 ? T0 : texelsAcross < 20 ? T1 : texelsAcross < 60 ? T2 : texelsAcross < 150 ? T3 : T4;
	}

	/** How many times its real size the object is drawn at this scale: enough to reach {@link #MIN_TEXELS}, within the design's boost. */
	static float boost(Design d, float arcminPerTexel) {
		if (d.boost() <= 1.0F) {
			return 1.0F;
		}
		float trueTexels = 2.0F * d.extent() / arcminPerTexel;
		return Math.max(1.0F, Math.min(d.boost(), MIN_TEXELS / Math.max(1e-3F, trueTexels)));
	}

	/** The tier this object is painted at, at this scale. */
	public static int tierAt(String painter, float major, float minor, float positionAngle, float arcminPerTexel) {
		Design d = base(painter, major, minor, positionAngle);
		return tier(2.0F * d.extent() * boost(d, arcminPerTexel) / arcminPerTexel);
	}

	// ---------------------------------------------------------------- public API

	/**
	 * The object's stars at this scale, to be drawn as star squares: x, y (arcminutes as drawn, boost included;
	 * x west/right, y south/down on a north-up picture), big (0/1), rgb, alpha (0..1), five floats each. Only as many as
	 * the detail tier shows ({@link #SPARKLES_BY_TIER}). Don't modify.
	 */
	public static float[] sparkles(String painter, float major, float minor, float positionAngle, float arcminPerTexel) {
		int tier = tierAt(painter, major, minor, positionAngle, arcminPerTexel);
		Design d = cached(painter, major, minor, positionAngle, tier);
		float boost = boost(d, arcminPerTexel);
		float[] all = d.sparkles();
		int count = Math.min(all.length / 5, SPARKLES_BY_TIER[tier]);
		if (boost == 1.0F && count * 5 == all.length) {
			return all;
		}
		float[] s = java.util.Arrays.copyOf(all, count * 5);
		for (int k = 0; k + 4 < s.length; k += 5) {
			s[k] *= boost;
			s[k + 1] *= boost;
		}
		return s;
	}

	/** The most sparkles this object can ever show (for sizing buffers). */
	public static int maxSparkles(String painter, float major, float minor, float positionAngle) {
		return cached(painter, major, minor, positionAngle, T4).sparkles().length / 5;
	}

	/** Whether this painter draws anything (double stars and asterisms are just their catalog stars). */
	public static boolean draws(String painter) {
		return !"none".equals(painter) && !"dark".equals(painter); // dark nebulae are outlines (Phase 16), not pictures
	}

	/** Picture radius in arcminutes as drawn at this scale (extent × boost). */
	public static float drawnRadiusArcmin(String painter, float major, float minor, float positionAngle, float arcminPerTexel) {
		Design d = base(painter, major, minor, positionAngle);
		return d.extent() * boost(d, arcminPerTexel);
	}

	/** The texel scale needed so the picture fits {@link #MAX_SIZE}, given the scale wanted. */
	public static float fitScale(String painter, float major, float minor, float positionAngle, float arcminPerTexel) {
		float diameter = 2.0F * drawnRadiusArcmin(painter, major, minor, positionAngle, arcminPerTexel);
		return Math.max(arcminPerTexel, diameter / (MAX_SIZE - 4));
	}

	public static Picture paint(Request r) {
		int tier = tierAt(r.painter(), r.major(), r.minor(), r.positionAngle(), r.arcminPerTexel());
		Design d = cached(r.painter(), r.major(), r.minor(), r.positionAngle(), tier);
		float boost = boost(d, r.arcminPerTexel());
		float radius = d.extent() * boost;
		int size = r.windowed() ? r.windowSize()
			: Math.max(4, Math.min(MAX_SIZE, (int) Math.ceil(2.0F * radius / r.arcminPerTexel()) + 4));
		// A window is the same picture, shifted: texel (i, j) of the window is texel (i + ox, j + oy) of the whole.
		int ox = r.windowed() ? r.offsetX() : 0, oy = r.windowed() ? r.offsetY() : 0;
		int n = size * size;
		byte[] level = new byte[n];
		byte[] layer = new byte[n];
		float half = size / 2.0F;
		// Texel (screen x right, y up, in texels) → arcminutes east/north: invert the east/north → texel matrix.
		float det = r.eastX() * r.northY() - r.northX() * r.eastY();
		float ex = r.northY() / det, ey = -r.northX() / det;   // east  = ex·tx + ey·ty
		float nx = -r.eastY() / det, ny = r.eastX() / det;     // north = nx·tx + ny·ty
		float scale = r.arcminPerTexel();
		float[] bands = d.bands();
		float extent = d.extent();
		float compress = tier >= T4 ? 0.35F : tier == T3 ? 0.7F : 1.0F;
		// Rows in parallel (Phase 14: one 80× window of M42 took 0.9 s on one thread). Each texel only reads the
		// design, so rows are independent.
		java.util.stream.IntStream.range(0, size).parallel().forEach(j -> {
			float[] values = new float[d.layers()];
			for (int i = 0; i < size; i++) {
				float tx = (i + ox + 0.5F - half);
				float ty = (j + oy + 0.5F - half);
				float east = (ex * tx + ey * ty) * scale / boost;
				float north = (nx * tx + ny * ty) * scale / boost;
				d.field().eval(-east, -north, values);
				float total = 0.0F;
				float best = -1.0F;
				int bestLayer = 0;
				for (int k = 0; k < values.length; k++) {
					total += values[k];
					float weighted = values[k] * d.priority()[k];
					if (weighted > best) {
						best = weighted;
						bestLayer = k;
					}
				}
				// Everything fades out by the design's extent, so nothing is cut off by the picture's square edge
				// (Phase 14: M8's and M17's outer glow showed as straight lines).
				total *= r.gain() * sstep(extent, 0.85F * extent, (float) Math.hypot(east, north));
				// When the object fills the view, compress the bright end so its core keeps several bands instead of
				// one flat patch of the top color (Phase 14: M42's heart, M31's bulge at 80×).
				if (total > KNEE) {
					total = KNEE + (total - KNEE) * compress;
				}
				int l = -1;
				for (float b : bands) {
					if (total >= b) {
						l++;
					}
				}
				level[j * size + i] = (byte) l;
				layer[j * size + i] = (byte) bestLayer;
			}
		});
		cleanUp(level, layer, size);
		int[] out = new int[n];
		for (int j = 0; j < size; j++) {
			for (int i = 0; i < size; i++) {
				int p = j * size + i;
				int l = level[p];
				boolean checker = ((i + ox + j + oy) & 1) == 0; // the whole picture's checkerboard, so windows line up
				int rgb = -1;
				if (l < 0) {
					// Just outside the object: half the edge texels get the darkest color, dimmed (a soft dithered rim).
					int higher = higherNeighbour(level, size, i, j, -1);
					if (checker && higher >= 0) {
						rgb = scale(d.ramps()[layer[higher]][0], 0.7F);
					}
				} else {
					int[] ramp = d.ramps()[layer[p]];
					rgb = ramp[Math.min(l, ramp.length - 1)];
					if (l >= 1 && checker && lowerNeighbour(level, size, i, j, l)) {
						rgb = ramp[Math.min(l - 1, ramp.length - 1)];
					}
				}
				if (rgb >= 0) {
					out[p] = 0xFF000000 | (r.sqrt() ? sqrtRgb(rgb) : rgb);
				}
			}
		}
		return new Picture(size, out);
	}

	// ---------------------------------------------------------------- band helpers

	/** A texel unlike all four neighbours, which agree among themselves, takes their value (two passes). */
	static void cleanUp(byte[] level, byte[] layer, int size) {
		for (int pass = 0; pass < 2; pass++) {
			for (int j = 1; j < size - 1; j++) {
				for (int i = 1; i < size - 1; i++) {
					int p = j * size + i;
					int a = p - 1, b = p + 1, c = p - size, e = p + size;
					if (level[a] == level[b] && level[a] == level[c] && level[a] == level[e]
						&& layer[a] == layer[b] && layer[a] == layer[c] && layer[a] == layer[e]
						&& (level[p] != level[a] || layer[p] != layer[a])) {
						level[p] = level[a];
						layer[p] = layer[a];
					}
				}
			}
		}
	}

	private static boolean lowerNeighbour(byte[] level, int size, int i, int j, int l) {
		return (i > 0 && level[j * size + i - 1] < l) || (i < size - 1 && level[j * size + i + 1] < l)
			|| (j > 0 && level[(j - 1) * size + i] < l) || (j < size - 1 && level[(j + 1) * size + i] < l);
	}

	private static int higherNeighbour(byte[] level, int size, int i, int j, int l) {
		int[][] offsets = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
		for (int[] o : offsets) {
			int x = i + o[0], y = j + o[1];
			if (x >= 0 && y >= 0 && x < size && y < size && level[y * size + x] > l) {
				return y * size + x;
			}
		}
		return -1;
	}

	static int scale(int rgb, float k) {
		int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
		int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
		int b = Math.min(255, Math.round((rgb & 0xFF) * k));
		return (r << 16) | (g << 8) | b;
	}

	static int sqrtRgb(int rgb) {
		int r = (int) Math.round(Math.sqrt(((rgb >> 16) & 0xFF) / 255.0) * 255.0);
		int g = (int) Math.round(Math.sqrt(((rgb >> 8) & 0xFF) / 255.0) * 255.0);
		int b = (int) Math.round(Math.sqrt((rgb & 0xFF) / 255.0) * 255.0);
		return (r << 16) | (g << 8) | b;
	}

	// ---------------------------------------------------------------- noise and shape helpers

	static float hash(int i, int j, int s) {
		int h = i * 374761393 ^ j * 668265263 ^ s * 1442695041;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h >>> 1) / 2147483648.0F;
	}

	static float vnoise(float x, float y, int s) {
		int i = (int) Math.floor(x), j = (int) Math.floor(y);
		float fx = x - i, fy = y - j;
		float u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy);
		float a = hash(i, j, s), b = hash(i + 1, j, s), c = hash(i, j + 1, s), d = hash(i + 1, j + 1, s);
		return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
	}

	static float fbm(float x, float y, int s, int octaves) {
		float v = 0, amp = 0.5F, f = 1, norm = 0;
		for (int o = 0; o < octaves; o++) {
			v += amp * vnoise(x * f, y * f, s + o * 17);
			norm += amp;
			amp *= 0.5F;
			f *= 2.03F;
		}
		return v / norm;
	}

	static float g2(float x, float y, float cx, float cy, float sx, float sy) {
		float dx = x - cx, dy = y - cy;
		return (float) Math.exp(-(dx * dx / (2 * sx * sx) + dy * dy / (2 * sy * sy)));
	}

	static float g1(float v, float c, float s) {
		float d = v - c;
		return (float) Math.exp(-(d * d) / (2 * s * s));
	}

	static float sstep(float a, float b, float v) {
		float t = Math.max(0.0F, Math.min(1.0F, (v - a) / (b - a)));
		return t * t * (3 - 2 * t);
	}

	/** Distance-based Gaussian tube around a segment. */
	static float seg(float x, float y, float x0, float y0, float x1, float y1, float w) {
		float dx = x1 - x0, dy = y1 - y0;
		float t = Math.max(0.0F, Math.min(1.0F, ((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy)));
		float px = x - x0 - t * dx, py = y - y0 - t * dy;
		return (float) Math.exp(-0.5F * (px * px + py * py) / (w * w));
	}

	/**
	 * Coordinates along an object's axes: u along the major axis (position angle {@code pa}, north through east),
	 * v across it, positive toward the side 90° clockwise from the major axis on a north-up picture.
	 */
	static float[] axes(float x, float y, float pa) {
		double t = Math.toRadians(pa);
		float dx = (float) -Math.sin(t), dy = (float) -Math.cos(t);   // major axis direction in x/y
		return new float[] {x * dx + y * dy, -x * dy + y * dx};
	}

	// ---------------------------------------------------------------- colors

	private static int[] ramp(int... rgb) {
		return rgb;
	}

	static final int[] PINK = ramp(0x3B1631, 0x6C2349, 0xA3355F, 0xDC5C7E, 0xFF9FB2, 0xFFD8DF);
	static final int[] TEAL = ramp(0x1C4647, 0x2C766E, 0x47AC98, 0x8CE2C6, 0xD8FFF0, 0xFFFFFF);
	static final int[] BLUE = ramp(0x121A3A, 0x1D2F63, 0x2E4C96, 0x5378CC, 0x9AB8FF, 0xD8E4FF);
	static final int[] WARM = ramp(0x2E2519, 0x5C4A2F, 0x9C8052, 0xDCC28A, 0xFFF0CC, 0xFFFAF0);
	static final int[] GRAY = ramp(0x1A1D2C, 0x2B3249, 0x454F72, 0x6C7AA6, 0xA6B4DD, 0xDFE6FF);
	static final int[] RED = ramp(0x3C1418, 0x76252A, 0xB8433A, 0xEC7A5C, 0xFFB898, 0xFFE2D4);
	static final int[] GREEN = ramp(0x143A2A, 0x25664A, 0x3FA077, 0x84DCA8, 0xD4FFE2, 0xFFFFFF);
	static final int[] DEEP = ramp(0x141A32, 0x1F2B55, 0x2F4380);
	/** Old stars (globular clusters): pale cream, not gold (Phase 14 audit). */
	static final int[] OLD = ramp(0x2E281E, 0x5A4E38, 0x9A8B66, 0xD8CCA4, 0xF6EED6, 0xFFFDF4);
	/** The faint grey-green of dim planetary nebulae (the Owl): the TEAL hue, held low. */
	static final int[] SAGE = ramp(0x1A2A2A, 0x2B4441, 0x46695F, 0x6F9486, 0xA7C4B6, 0xDDEDE4);

	static final float[] BANDS = {0.07F, 0.17F, 0.34F, 0.58F, 0.95F};
	/** Above this density, big objects close up (T3, T4) are compressed so their bright cores keep their bands. */
	static final float KNEE = 0.5F;
	static final float[] CLUSTER_BANDS = {0.11F, 0.2F, 0.36F, 0.62F, 1.0F};
	static final float[] FAINT_BANDS = {0.06F, 0.13F, 0.24F, 0.42F, 0.65F};
	private static final int[] STAR_COLORS = {0xFFF4D8, 0xFFE2B0, 0xFFCF8F, 0xD8E4FF};

	// ---------------------------------------------------------------- designs

	/** The design for a painter key and catalog shape. Hand-designed showpieces first, then the catalog painters. */
	static Design design(String painter, float major, float minor, float pa, int tier) {
		float q = Math.max(0.08F, Math.min(1.0F, minor / Math.max(0.01F, major)));
		Design family = DeepSkyFamilies.design(painter, major, minor, pa, tier);
		if (family != null) {
			return family;
		}
		return switch (painter) {
			case "m42" -> orion(tier);
			case "m43" -> new Design((x, y, o) -> {
				float wx = x + 1.2F * (vnoise(x / 3, y / 3, 43) - 0.5F) * 2, wy = y + 1.2F * (vnoise(x / 3 + 4, y / 3, 44) - 0.5F) * 2;
				o[0] = 0.85F * g2(wx, wy, 0, 0, 1.8F, 2.2F) + 0.22F * g2(wx, wy, 0.8F, -0.5F, 3.5F, 4.5F)
					* (1 - 0.9F * seg(wx, wy, -1.5F, 1.2F, -4, 3.5F, 0.8F));
			},
				new int[][] {PINK}, new float[] {1}, BANDS, 9, 1, new float[0]);
			case "m45" -> pleiades();
			case "m31" -> andromeda(pa);
			case "m57" -> new Design((x, y, o) -> {
				float[] a = axes(x, y, pa);
				float e = (float) Math.hypot(a[0] / 0.7F, a[1] / 0.52F);
				o[0] = 1.0F * g1(e, 0.93F, 0.085F) + 0.22F * g1(e, 1.16F, 0.16F);
				o[1] = 1.05F * g1(e, 0.7F, 0.11F);
				o[2] = 0.32F * (float) Math.exp(-Math.pow(e / 0.56F, 4));
			}, new int[][] {RED, TEAL, DEEP}, new float[] {1, 1.1F, 0.6F}, BANDS, 1.0F, 3.0F, new float[0]);
			case "m27" -> dumbbell(pa);
			case "m97" -> new Design((x, y, o) -> {
				float r = (float) Math.hypot(x, y);
				float eyes = 1 - 0.9F * (g2(x, y, -0.55F, 0.1F, 0.32F, 0.38F) + g2(x, y, 0.5F, -0.15F, 0.32F, 0.38F));
				o[0] = (0.85F * sstep(1.75F, 1.45F, r) * (0.85F + 0.3F * g2(x, y, 0, 0, 1, 1))) * eyes;
			}, new int[][] {TEAL}, new float[] {1}, BANDS, 1.9F, 1.5F, new float[0]);
			case "globular" -> globular(Math.max(4, major), (int) (major * 1000), Math.max(70, Math.min(300, (int) (major * 18))), q);
			case "m51" -> whirlpool();
			case "m104" -> sombrero();
			case "spiral" -> spiral(major, minor, pa, 1.0F); // fallback; Messier spirals use the "galaxy:" family
			case "edge" -> edgeOn(major, minor, pa, false);
			case "m64" -> blackEye(major, minor, pa);
			case "m87" -> elliptical(major * 1.4F, minor * 1.4F, pa, 1.15F);
			case "elliptical" -> elliptical(major, minor, pa, 1.0F);
			case "m17" -> omega(tier);
			case "m24" -> starCloud(major, minor);
			case "m11" -> wildDuck();
			case "reflection" -> new Design((x, y, o) -> {
				float[] a = axes(x, y, pa);
				o[0] = 0.75F * g2(a[0], a[1], 0, 0, major / 4, minor / 4) * (0.8F + 0.4F * fbm(x / 2 + 3, y / 2, 78, 2));
			}, new int[][] {BLUE}, new float[] {1}, BANDS, major * 0.6F, 1, new float[0]);
			case "double_cluster" -> doubleCluster();
			case "lmc" -> lmc();
			case "smc" -> smc();
			case "carina" -> carina(tier);
			case "open" -> openCluster(major, (int) (major * 100));
			default -> new Design((x, y, o) -> o[0] = 0, new int[][] {GRAY}, new float[] {1}, BANDS, 1, 1, new float[0]);
		};
	}

	static float[] sparkles(List<float[]> list) {
		float[] out = new float[list.size() * 5];
		for (int i = 0; i < list.size(); i++) {
			System.arraycopy(list.get(i), 0, out, i * 5, 5);
		}
		return out;
	}

	/** A small deterministic random sequence. */
	static final class Rng {
		private long s;

		Rng(long seed) {
			s = seed * 6364136223846793005L + 1442695040888963407L;
		}

		float next() {
			s = s * 6364136223846793005L + 1442695040888963407L;
			return ((s >>> 40) & 0xFFFFFF) / 16777216.0F;
		}
	}

	private static Design orion(int tier) {
		Field f = (x, y, o) -> {
			float wx = x + 1.8F * (vnoise(x / 6, y / 6, 5) - 0.5F) * 2;
			float wy = y + 1.8F * (vnoise(x / 6 + 11, y / 6 + 5, 6) - 0.5F) * 2;
			float heart = 1.5F * g2(wx, wy, 1.2F, 1.8F, 4.6F, 4.2F) + 0.45F * g2(wx, wy, 4, 5, 6, 4);
			float wl = 0, wr = 0;
			for (int i = 0; i <= 18; i++) {
				float t = i / 18.0F;
				float s = 1.9F + 2.2F * t;
				wl += g2(wx, wy, -3 - 24 * t, 1 + t + 22 * t * t - 6 * t * t * t * t, s, s) * (1 - 0.45F * t);
				wr += g2(wx, wy, 4 + 22 * t, 2 + t + 17 * t * t, s, s) * (1 - 0.55F * t);
			}
			float fill = 0.3F * g2(wx, wy, 1.5F, 4, 6, 4) + 0.15F * g2(wx, wy, 0, 10, 18, 10);
			// The Fish's Mouth: a dark bay biting into the heart from the north-east, toward M43.
			float dark = 1 - 0.97F * seg(wx, wy, -11, -7, -0.6F, 0.6F, 1.7F);
			// Close up, the wings break into the streaky ridges photos show, and the heart into clumps (Phase 14).
			float streaks = tier >= T3 ? 0.7F + 0.55F * (1 - Math.abs(2 * fbm(wx / 1.4F + 3, wy / 3.2F, 7, 2) - 1)) : 1;
			float detail = DeepSkyFamilies.detail(wx, wy, 5, tier);
			o[0] = (wl * 0.24F + wr * 0.2F + fill) * dark * streaks * detail;
			o[1] = heart * dark * detail;
			o[2] = 0.3F * g2(wx, wy, 2, -31, 6, 4); // the Running Man, to the north
		};
		return new Design(f, new int[][] {PINK, TEAL, BLUE}, new float[] {1, 1.25F, 1}, BANDS, 40, 1, new float[0]);
	}

	/** Alcyone-relative offsets (arcmin, x west, y south) and magnitudes of the brightest Pleiades. */
	private static final float[][] PLEIADES = {{0, 0, 2.9F}, {-23, 3.1F, 3.6F}, {-23.3F, -1.9F, 5.1F}, {35.7F, -0.5F, 3.7F},
		{22.7F, -15.8F, 3.9F}, {15.8F, 9.4F, 4.2F}, {31.2F, -21.7F, 4.3F}, {36.7F, -11.1F, 5.4F}, {21.6F, -27, 5.8F}};

	private static Design pleiades() {
		Field f = (x, y, o) -> {
			double t = Math.toRadians(-28);
			float u = (float) (x * Math.cos(t) + y * Math.sin(t)), v = (float) (-x * Math.sin(t) + y * Math.cos(t));
			float s = 0;
			for (float[] p : PLEIADES) {
				s += (float) Math.pow(10, -0.4 * (p[2] - 3)) * g2(x, y, p[0], p[1], 7.5F, 7.5F);
			}
			s += 0.75F * g2(x, y, 17.5F, 14.5F, 4.5F, 8) + 0.12F * g2(x, y, 14, -6, 28, 20); // Merope's nebula
			float streak = fbm(u / 5 + 5, v / 22 + 2, 3, 2);
			o[0] = s * 0.33F * (0.5F + 0.9F * sstep(0.25F, 0.8F, streak));
		};
		return new Design(f, new int[][] {BLUE}, new float[] {1}, FAINT_BANDS, 60, 1, new float[0]);
	}

	private static Design andromeda(float pa) {
		Field f = (x, y, o) -> {
			float[] a = axes(x, y, pa);
			float u = a[0], v0 = a[1], v = v0 / 0.3F;
			float r = (float) Math.hypot(u, v);
			float bulge = 1.4F * (float) Math.exp(-r / 3.2F) + 0.45F * (float) Math.exp(-r / 9);
			float disk = 0.46F * (float) Math.exp(-r / 28) * (1 + 0.4F * g1(r, 52, 6) + 0.3F * g1(r, 32, 5)) * sstep(100, 84, r);
			float lanes = Math.min(1, g1(r, 23, 1.7F) + 0.9F * g1(r, 39, 2.1F) + 0.75F * g1(r, 56, 2.4F));
			boolean near = v0 > 0; // the north-west side, where the dust lanes show
			o[0] = bulge * (1 - (near ? 0.3F : 0) * lanes);
			o[1] = disk * (1 - (near ? 0.92F : 0.4F) * lanes);
		};
		List<float[]> spots = new ArrayList<>();
		Rng rng = new Rng(31);
		double t = Math.toRadians(pa);
		for (int i = 0; i < 18; i++) {
			double ang = rng.next() * Math.PI * 2;
			float rr = 46 + rng.next() * 14;
			float u = (float) (rr * Math.cos(ang)), v = (float) (rr * Math.sin(ang) * 0.3);
			// back from (u, v) to x, y: x = u·dx − v·dy, y = u·dy + v·dx (dx, dy = major axis direction)
			float dx = (float) -Math.sin(t), dy = (float) -Math.cos(t);
			spots.add(new float[] {u * dx - v * dy, u * dy + v * dx, 0, 0xFF8FB8, 0.9F});
		}
		return new Design(f, new int[][] {WARM, GRAY}, new float[] {1.25F, 1}, BANDS, 100, 1, sparkles(spots));
	}

	private static Design dumbbell(float pa) {
		Field f = (x, y, o) -> {
			float wx = x + 0.25F * (vnoise(x / 1.2F, y / 1.2F, 8) - 0.5F) * 2;
			float wy = y + 0.25F * (vnoise(x / 1.2F + 11, y / 1.2F + 5, 9) - 0.5F) * 2;
			float[] a = axes(wx, wy, pa);
			float u = a[1], v = a[0]; // the bright "apple core" runs along the minor axis
			float ov = (float) Math.hypot(v / 4, u / 2.9F);
			float edge = 1 - sstep(0.84F, 1.04F, ov);
			float hw = 0.7F + 2.5F * (float) Math.pow(Math.abs(u) / 2.9F, 1.4F);
			float core = sstep(-0.5F, 0.5F, hw - Math.abs(v)) * edge * (0.75F + 0.55F * (float) Math.exp(-(u * u + v * v) / 5));
			o[0] = core;
			o[1] = 0.4F * edge * (1 - core) + 0.12F * g1(ov, 1.0F, 0.06F);
		};
		return new Design(f, new int[][] {GREEN, RED}, new float[] {1.2F, 1}, BANDS, 4.8F, 1, new float[] {0, 0, 0, 0xDFE6FF, 0.8F});
	}

	private static Design globular(float size, int seed, int count, float roundness) {
		float rc = size / 14;
		Field f = (x, y, o) -> {
			float r = (float) Math.hypot(x, y / roundness);
			o[0] = (float) (1.1 * Math.exp(-r * r / (2 * rc * rc * 1.2 * 1.2)) + 0.45 * Math.exp(-r / (rc * 1.9)) + 0.09 * Math.exp(-r / (rc * 4)));
		};
		List<float[]> stars = new ArrayList<>();
		Rng rng = new Rng(seed);
		for (int i = 0; i < count; i++) {
			float u = rng.next();
			float rr = Math.min(size * 0.55F, rc * 0.8F * (float) Math.sqrt(u / (1 - u + 0.02F)));
			if (rr < rc && rng.next() < 0.7F) {
				continue;
			}
			double ang = rng.next() * Math.PI * 2;
			stars.add(new float[] {rr * (float) Math.cos(ang), rr * (float) Math.sin(ang) * roundness, rng.next() < 0.1F ? 1 : 0,
				STAR_COLORS[(int) (rng.next() * 4)], 0.5F + 0.5F * rng.next()});
		}
		return new Design(f, new int[][] {WARM}, new float[] {1}, CLUSTER_BANDS, size * 0.58F, 1, sparkles(stars));
	}

	private static Design whirlpool() {
		Field f = (x, y, o) -> {
			double t = Math.toRadians(10);
			float yy = y - 1.2F;
			float u = (float) (x * Math.cos(t) + yy * Math.sin(t)), v0 = (float) (-x * Math.sin(t) + yy * Math.cos(t));
			float v = v0 / 0.85F;
			float r = (float) Math.hypot(u, v) + 1e-6F;
			float th = (float) Math.atan2(v, u);
			float ph = th - (float) (Math.log(r / 0.4) / Math.tan(Math.toRadians(17)));
			float arm = (float) Math.pow(0.5 + 0.5 * Math.cos(2 * ph), 4);
			float disk = (float) Math.exp(-r / 2.1F) * sstep(6.3F, 4.6F, r);
			float core = 1.5F * (float) Math.exp(-r * r / (2 * 0.35F * 0.35F)) + 0.45F * (float) Math.exp(-r / 0.6F);
			float comp = 0.95F * g2(x, y, 0.5F, -4.6F, 0.5F, 0.45F) + 0.3F * g2(x, y, 0.5F, -4.6F, 1.1F, 1.0F);
			float bridge = 0.3F * g2(x, y, 0.6F, -3.3F, 0.45F, 0.9F);
			o[0] = disk * (0.1F + 1.5F * arm) + 0.16F * (float) Math.exp(-r / 2.6F) * sstep(6.5F, 4.8F, r) + bridge;
			o[1] = core + comp;
		};
		List<float[]> knots = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			double r = 1.2 + i * 0.28;
			double th = Math.log(r / 0.4) / Math.tan(Math.toRadians(17)) + (i % 2 == 1 ? Math.PI : 0) + 0.25 * Math.sin(i * 2.3);
			float u = (float) (r * Math.cos(th)), v = (float) (r * Math.sin(th) * 0.85);
			double t = Math.toRadians(-10);
			knots.add(new float[] {(float) (u * Math.cos(t) + v * Math.sin(t)), (float) (-u * Math.sin(t) + v * Math.cos(t)) + 1.2F, 0, 0xFF8FC0, 0.95F});
		}
		return new Design(f, new int[][] {BLUE, WARM}, new float[] {1, 1.25F}, BANDS, 7, 1, sparkles(knots));
	}

	private static Design sombrero() {
		Field f = (x, y, o) -> {
			double t = Math.toRadians(-6);
			float u = (float) (x * Math.cos(t) + y * Math.sin(t)), v = (float) (-x * Math.sin(t) + y * Math.cos(t));
			float bulge = 1.3F * (float) Math.exp(-1.6 * Math.hypot(u / 1.3, v / 1.0)) + 0.5F * (float) Math.exp(-1.2 * Math.hypot(u / 2.6, v / 1.7));
			float disk = 0.6F * (float) Math.exp(-Math.abs(u) / 2.2F) * (float) Math.exp(-Math.pow(v / 0.36F, 2)) * sstep(4.9F, 4.0F, Math.abs(u));
			float laneY = 0.25F * (float) Math.sqrt(Math.max(0, 1 - Math.pow(u / 4.3F, 2)));
			float lane = 1 - 0.97F * (float) Math.exp(-Math.pow((v - laneY) / 0.17F, 2)) * sstep(4.7F, 3.9F, Math.abs(u));
			o[0] = (bulge + disk) * lane;
		};
		return new Design(f, new int[][] {WARM}, new float[] {1}, BANDS, 5.2F, 1, new float[0]);
	}

	/** A tilted spiral from its catalog size: warm core, grey-blue disk with two soft arms. */
	private static Design spiral(float major, float minor, float pa, float brightness) {
		float q = Math.max(0.15F, minor / major);
		float a = major / 2;
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0], v = ax[1] / q;
			float r = (float) Math.hypot(u, v) / a + 1e-6F;
			float th = (float) Math.atan2(v, u);
			float arm = (float) Math.pow(0.5 + 0.5 * Math.cos(2 * (th - Math.log(r / 0.1) / Math.tan(Math.toRadians(15)))), 3);
			o[0] = brightness * (1.3F * (float) Math.exp(-r / 0.06F) + 0.45F * (float) Math.exp(-r / 0.17F));
			o[1] = brightness * 0.42F * (float) Math.exp(-r / 0.3F) * (0.45F + 0.9F * arm) * sstep(1.05F, 0.8F, r);
		};
		return new Design(f, new int[][] {WARM, GRAY}, new float[] {1.2F, 1}, BANDS, a * 1.05F, 1, new float[0]);
	}


	/** Edge-on: a thin bright spindle with a dark lane; the Cigar Galaxy adds red plumes blowing out of its middle. */
	private static Design edgeOn(float major, float minor, float pa, boolean plumes) {
		float a = major / 2, b = Math.max(minor / 2, major * 0.08F);
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0] / a, v = ax[1] / b;
			float body = (float) Math.exp(-Math.abs(u) / 0.45F) * (float) Math.exp(-Math.pow(v / 0.75F, 2)) * sstep(1.1F, 0.85F, Math.abs(u));
			float lane = 1 - 0.85F * (float) Math.exp(-Math.pow((v + 0.1F) / 0.16F, 2)) * sstep(0.85F, 0.5F, Math.abs(u))
				* (plumes ? 0.6F + 0.4F * (float) Math.cos(u * 9) : 1);
			o[0] = 0.95F * body * lane;
			o[1] = plumes ? 0.3F * (float) Math.exp(-Math.pow(Math.abs(v) / 2.4F, 2) - Math.pow(u / 0.14F, 2)) * sstep(0.6F, 1.4F, Math.abs(v))
				* (0.6F + 0.8F * fbm(u * 6, v, 82, 2)) : 0;
		};
		return new Design(f, new int[][] {plumes ? GRAY : WARM, RED}, new float[] {1, 0.9F}, BANDS, a * 1.1F, 1, new float[0]);
	}

	/** The Black Eye Galaxy: a smooth spiral with a dark dust band beside its core. */
	private static Design blackEye(float major, float minor, float pa) {
		float q = minor / major, a = major / 2;
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0], v = ax[1] / q;
			float r = (float) Math.hypot(u, v) / a;
			float eye = 1 - 0.92F * g2(u / a, v / a, 0, 0.22F, 0.3F, 0.09F);
			o[0] = (1.3F * (float) Math.exp(-r / 0.08F) + 0.5F * (float) Math.exp(-r / 0.22F)) * eye;
			o[1] = 0.35F * (float) Math.exp(-r / 0.35F) * sstep(1.05F, 0.8F, r) * eye;
		};
		return new Design(f, new int[][] {WARM, GRAY}, new float[] {1.2F, 1}, BANDS, a * 1.05F, 1, new float[0]);
	}

	private static Design elliptical(float major, float minor, float pa, float brightness) {
		float q = Math.max(0.3F, minor / major), a = major / 2;
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float r = (float) Math.hypot(ax[0], ax[1] / q) / a;
			o[0] = brightness * (1.2F * (float) Math.exp(-r / 0.07F) + 0.5F * (float) Math.exp(-r / 0.2F) + 0.12F * (float) Math.exp(-r / 0.45F));
		};
		return new Design(f, new int[][] {WARM}, new float[] {1}, BANDS, a * 1.1F, 1, new float[0]);
	}




	private static Design omega(int tier) {
		Field f = (x, y, o) -> {
			float bar = seg(x, y, -6, 1, 4, -1.5F, 1.3F);
			float hook = 0;
			for (int i = 0; i <= 10; i++) {
				double t = i / 10.0 * Math.PI * 1.1;
				hook += g2(x, y, 4.5F + 3.2F * (float) Math.sin(t), -4.2F + 3.2F * (float) Math.cos(t), 1.2F, 1.2F) * 0.22F;
			}
			float detail = DeepSkyFamilies.detail(x, y, 17, tier);
			o[0] = (0.5F * bar + hook + 0.2F * g2(x, y, 0, -2, 12, 8)) * detail;
			o[1] = 0.9F * bar * g2(x, y, -2, 0, 4, 3) * detail;
		};
		return new Design(f, new int[][] {PINK, WARM}, new float[] {1, 1.3F}, BANDS, 13, 1, new float[0]);
	}


	/** A star cloud (M24): a warm haze thick with tiny stars. */
	private static Design starCloud(float major, float minor) {
		Field f = (x, y, o) -> o[0] = 0.17F * g2(x, y, 0, 0, major / 3.5F, minor / 3.5F) * (0.7F + 0.6F * fbm(x / 6, y / 6, 24, 3));
		List<float[]> stars = new ArrayList<>();
		Rng rng = new Rng(24);
		for (int i = 0; i < 700; i++) {
			float x = (rng.next() - 0.5F) * major, y = (rng.next() - 0.5F) * minor;
			if (rng.next() > g2(x, y, 0, 0, major / 3, minor / 3)) {
				continue;
			}
			stars.add(new float[] {x, y, 0, STAR_COLORS[(int) (rng.next() * 4)], 0.12F + 0.16F * rng.next()}); // unresolved: dimmer than catalog stars
		}
		return new Design(f, new int[][] {WARM}, new float[] {1}, FAINT_BANDS, major * 0.55F, 1, sparkles(stars));
	}

	private static Design wildDuck() {
		// Its brighter members are real catalog stars; what's painted is the haze of the ~2,900 fainter ones (11th–16th
		// magnitude), as dim specks thickening to the middle. Kept dimmer than any catalog star (Phase 14 audit: the
		// made-up "V" of bright sparkles hid the real pattern).
		Field f = (x, y, o) -> o[0] = 0.1F * g2(x, y, 0, 0, 2.2F, 1.9F);
		List<float[]> stars = new ArrayList<>();
		Rng rng = new Rng(11);
		for (int i = 0; i < 260; i++) {
			float rr = 5.5F * (float) Math.pow(rng.next(), 0.8);
			double ang = rng.next() * Math.PI * 2;
			stars.add(new float[] {rr * (float) Math.cos(ang), rr * (float) Math.sin(ang), 0, STAR_COLORS[(int) (rng.next() * 4)], 0.12F + 0.14F * rng.next()});
		}
		return new Design(f, new int[][] {WARM}, new float[] {1}, FAINT_BANDS, 8, 1, sparkles(stars));
	}

	/** The Double Cluster: two rich clusters of real catalog stars; no glow (there's no nebula there; Phase 14 audit). */
	private static Design doubleCluster() {
		return new Design((x, y, o) -> o[0] = 0, new int[][] {BLUE}, new float[] {1}, FAINT_BANDS, 22, 1, new float[0]);
	}

	/** The Large Magellanic Cloud: a bright bar, a lumpy disk, and the pink Tarantula Nebula. */
	private static Design lmc() {
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, 120);
			float bar = 0.8F * g2(ax[0], ax[1], 0, 0, 75, 22);
			float disk = 0.3F * g2(x, y, 0, 0, 160, 140) * (0.6F + 0.8F * fbm(x / 40 + 3, y / 40, 50, 3));
			o[0] = bar + disk;
			o[1] = 1.2F * g2(x, y, -70, -60, 12, 12) + 0.3F * g2(x, y, -70, -60, 30, 25); // 30 Doradus, north-east of the bar
		};
		return new Design(f, new int[][] {GRAY, PINK}, new float[] {1, 1.4F}, FAINT_BANDS, 330, 1, new float[] {-70, -60, 1, 0xFFC0D4, 1});
	}

	private static Design smc() {
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, 45);
			o[0] = 0.85F * g2(ax[0], ax[1], 0, 0, 70, 30) * (0.7F + 0.5F * fbm(x / 30, y / 30, 51, 3)) + 0.2F * g2(x, y, -60, 20, 40, 30);
		};
		return new Design(f, new int[][] {GRAY}, new float[] {1}, FAINT_BANDS, 170, 1, new float[0]);
	}

	private static Design carina(int tier) {
		Field f = (x, y, o) -> {
			float wx = x + 4 * (vnoise(x / 12, y / 12, 33) - 0.5F) * 2, wy = y + 4 * (vnoise(x / 12 + 5, y / 12, 34) - 0.5F) * 2;
			float body = 0.7F * g2(wx, wy, 0, 0, 30, 24) + 0.6F * g2(wx, wy, 5, 3, 10, 9);
			// The dark V-shaped lane that splits the nebula, with the Keyhole near Eta Carinae.
			float lane = Math.max(seg(wx, wy, -2, 2, -30, -12, 2.5F), seg(wx, wy, -2, 2, -12, 28, 2.5F));
			float keyhole = g2(wx, wy, 1.5F, 1, 1.6F, 2.2F);
			float detail = DeepSkyFamilies.detail(wx, wy, 33, tier);
			o[0] = body * (1 - 0.9F * lane) * (1 - 0.9F * keyhole) * detail;
			o[1] = 0.8F * g2(wx, wy, 4, 2, 5, 4) * (1 - 0.9F * keyhole) * detail;
		};
		return new Design(f, new int[][] {PINK, WARM}, new float[] {1, 1.3F}, BANDS, 62, 1, new float[0]); // Eta Carinae is a catalog star
	}

	/**
	 * An open cluster: nothing painted. Its stars are real catalog stars (to magnitude 10.5 since Phase 13), so made-up
	 * sparkles would only blur its true pattern (Phase 14 audit: M6's butterfly, M7's shape). Rich clusters whose faint
	 * members merge into a haze get their own design ({@link #wildDuck}).
	 */
	private static Design openCluster(float major, int seed) {
		float r0 = Math.max(2, major / 2);
		return new Design((x, y, o) -> o[0] = 0, new int[][] {BLUE}, new float[] {1}, FAINT_BANDS, r0 * 1.1F, 1, new float[0]);
	}
}
