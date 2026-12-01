package io.github.elixf7.realnightsky.render;

import static io.github.elixf7.realnightsky.render.DeepSkyPainter.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The Phase 16 painter families: glowing nebulae, supernova filaments, planetary nebula shapes,
 * edge-on galaxies with dust lanes, irregular galaxies, and the Horsehead as a dark cut-out. No Minecraft imports.
 *
 * Plain idea: most of the ~600 new objects are drawn from a few numbers each (size, tilt, and a handful of tags),
 * the same way Phase 14 drew globular clusters and spirals. Every family adds detail by tier (T0 a smudge, T1 the main
 * shape, T2 structure, T3+ fine detail), never paints a feature thinner than 2 texels, and uses only the ramp colors.
 * Shapes are in arcminutes on a north-up picture, x west (right), y south (down), like a sky photo.
 */
final class NebulaFamilies {
	private NebulaFamilies() {}

	/** The design for a Phase 16 family key ("emission", "filament"...), or null if it isn't one. */
	static @Nullable Design design(String family, Map<String, String> p, float major, float minor, float pa, int tier) {
		return switch (family) {
			case "emission" -> emission(p, major, minor, pa, tier);
			case "filament" -> filament(p, major, minor, pa, tier);
			case "edge" -> edgeLane(p, major, minor, pa, tier);
			case "irregular" -> irregular(p, major, minor, pa, tier);
			case "glow" -> glow(p, major, minor, pa, tier);
			default -> null;
		};
	}

	/** Phase 16 showpieces without parameters, or null. */
	static @Nullable Design showpiece(String painter, float major, float minor, float pa, int tier) {
		return switch (painter) {
			case "ic434" -> horsehead(tier);
			case "cena" -> centaurusA(major, tier);
			case "antennae" -> antennae(tier);
			default -> null;
		};
	}

	static float num(Map<String, String> p, String key, float fallback) {
		String v = p.get(key);
		return v == null ? fallback : Float.parseFloat(v);
	}

	// ---------------------------------------------------------------- glowing nebulae

	/**
	 * A glowing cloud of hydrogen (H II region) or a cluster's birth cloud. Parameters:
	 * <ul>
	 * <li>seed; bright: overall strength (1)</li>
	 * <li>hollow: a cavity blown out by the central stars, as a fraction of the radius (the Rosette ≈ 0.25)</li>
	 * <li>core: a teal heart where oxygen glows (0..1); blue: a blue reflection patch beside it (0..1)</li>
	 * <li>lanes: how many dark dust lanes cross it (from T2; 0 unless a reference shows them)</li>
	 * <li>color=blue: a reflection nebula (dust lit by a star) in the BLUE ramp instead of hydrogen's PINK</li>
	 * </ul>
	 * Plain idea: an oval glow with a ragged edge that gets lumpier as you zoom: clumps at T1, dark lanes at T2, bright
	 * rims and small clumps at T3 (where the gas faces its stars). The cloud fades to nothing well inside its picture.
	 */
	private static Design emission(Map<String, String> p, float major, float minor, float pa, int tier) {
		int seed = (int) num(p, "seed", 1);
		float bright = num(p, "bright", 1), hollow = num(p, "hollow", 0), core = num(p, "core", 0), blue = num(p, "blue", 0);
		int laneCount = (int) num(p, "lanes", 0);
		boolean dust = "blue".equals(p.get("color")); // a reflection nebula: blue dust lit by its star
		float a = major / 2, b = Math.max(minor, major * 0.2F) / 2;
		float[][] lanes = new float[laneCount][];
		Rng rng = new Rng(seed * 101L + 5);
		for (int i = 0; i < laneCount; i++) {
			float cu = 0.6F * (rng.next() - 0.5F) * 2, cv = 0.6F * (rng.next() - 0.5F) * 2;
			double ang = rng.next() * Math.PI;
			float len = 0.35F + 0.35F * rng.next();
			lanes[i] = new float[] {cu - len * (float) Math.cos(ang), cv - len * (float) Math.sin(ang), cu + len * (float) Math.cos(ang),
				cv + len * (float) Math.sin(ang), 0.05F + 0.04F * rng.next()};
		}
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0] / a, v = ax[1] / b;
			// A ragged outline: the coordinates are warped by smooth noise about a fifth of the radius.
			float wu = u + 0.22F * (vnoise(u * 2.2F, v * 2.2F, seed) - 0.5F) * 2, wv = v + 0.22F * (vnoise(u * 2.2F + 5, v * 2.2F, seed + 1) - 0.5F) * 2;
			float r = (float) Math.hypot(wu, wv);
			float body = sstep(1.0F, 0.35F, r) * (0.45F + 0.4F * (float) Math.exp(-r * r / 0.25F));
			if (tier >= T1) {
				body *= 0.7F + 0.55F * fbm(wu * 2.4F + 1, wv * 2.4F, seed + 2, tier >= T2 ? 3 : 2);
			}
			if (hollow > 0) {
				body *= (1 - 0.95F * sstep(hollow * 1.15F, hollow * 0.6F, r)) * (0.75F + 0.35F * sstep(0.9F, hollow * 1.4F, r));
				body += 0.28F * g1(r, hollow * 1.45F, 0.16F) * sstep(0.95F, 0.6F, r) * (0.5F + 0.7F * fbm(wu * 3, wv * 3, seed + 4, 2));
			}
			if (tier >= T2) {
				for (float[] l : lanes) {
					body *= 1 - 0.85F * seg(wu, wv, l[0], l[1], l[2], l[3], l[4]);
				}
			}
			if (tier >= T3) {
				float ridge = 1 - Math.abs(2 * fbm(wu * 3.5F + 7, wv * 3.5F, seed + 6, 2) - 1);
				body *= 0.85F + 0.35F * sstep(0.7F, 0.92F, ridge);
				body *= DeepSkyFamilies.detail(x, y, seed, tier);
			}
			o[0] = bright * 0.5F * body;
			o[1] = core > 0 ? bright * core * 0.9F * g2(wu, wv, 0, 0, 0.28F, 0.28F) * (hollow > 0 ? sstep(hollow * 0.7F, hollow * 1.2F, r) : 1) : 0;
			o[2] = blue > 0 ? bright * blue * 0.7F * g2(wu, wv, 0.45F, -0.35F, 0.3F, 0.25F) : 0;
		};
		return new Design(f, new int[][] {dust ? BLUE : PINK, TEAL, BLUE}, new float[] {1, 1.15F, 1}, BANDS, Math.max(a, b) * 1.25F, 1, new float[0]);
	}

	/**
	 * A hand-designed nebula, described entirely by numbers in deep_sky.tsv (Phase 16 showpieces: North America, the
	 * Heart, the Flame, the Pacman...). Every position is in arcminutes from the catalog position (x west, y south),
	 * read from a north-up reference image. Parameters:
	 * <ul>
	 * <li>o: the outline as a polygon "x/y;x/y;...", or without it an oval of the catalog size × sc at pa, moved by ox, oy</li>
	 * <li>rim: 0..1, how much brighter the glow is just inside its outline (loops like the Heart)</li>
	 * <li>s: dark lanes "x0/y0/x1/y1/width;..."; d: dark blobs "x/y/rx/ry;..." (cut-outs)</li>
	 * <li>r: bright rims "x0/y0/x1/y1/width;..."; k: bright knots "x/y/rx/ry;..."</li>
	 * <li>q: thin rings (bubbles) "x/y/radius/width/teal;..."; b: blue reflection patches "x/y/rx/ry;..."</li>
	 * <li>color=blue for a reflection nebula; bright; boost (tiny ones drawn bigger while small); seed</li>
	 * </ul>
	 * Big features show from T1, anything under 3′ across from T2, and the glow gets lumpier with each tier.
	 */
	private static Design glow(Map<String, String> p, float major, float minor, float pa, int tier) {
		int seed = (int) num(p, "seed", 1);
		float bright = num(p, "bright", 1), sc = num(p, "sc", 1), ox = num(p, "ox", 0), oy = num(p, "oy", 0), rimAmount = num(p, "rim", 0);
		float boost = num(p, "boost", 1);
		boolean blueDust = "blue".equals(p.get("color"));
		float[][] outline = list(p.get("o"), 2);
		float[][] lanes = list(p.get("s"), 5), blobs = list(p.get("d"), 4), rims = list(p.get("r"), 5), knots = list(p.get("k"), 4);
		float[][] rings = list(p.get("q"), 5), blues = list(p.get("b"), 4);
		float a = major * sc / 2, b = Math.max(minor, major * 0.2F) * sc / 2;
		float size;
		if (outline.length > 0) {
			float far = 0;
			for (float[] pt : outline) {
				far = Math.max(far, (float) Math.hypot(pt[0], pt[1]));
			}
			size = far;
		} else {
			size = (float) Math.hypot(ox, oy) + Math.max(a, b);
		}
		float soft = Math.max(0.3F, size * 0.08F);
		Field f = (x, y, o) -> {
			float wx = x + soft * (vnoise(x / (soft * 3), y / (soft * 3), seed) - 0.5F) * 2;
			float wy = y + soft * (vnoise(x / (soft * 3) + 7, y / (soft * 3), seed + 1) - 0.5F) * 2;
			float inside, edge;
			if (outline.length > 0) {
				float dist = polygonDistance(outline, wx, wy);
				inside = sstep(soft, -soft * 1.5F, dist);
				edge = g1(dist, -soft * 1.2F, soft * 1.1F);
			} else {
				float[] ax = axes(wx - ox, wy - oy, pa);
				float r = (float) Math.hypot(ax[0] / a, ax[1] / b);
				inside = sstep(1.0F, 0.45F, r) * (0.55F + 0.45F * (float) Math.exp(-r * r / 0.3F));
				edge = g1(r, 0.8F, 0.12F);
			}
			float body = inside * (1 - rimAmount * 0.55F) + rimAmount * 0.5F * edge * inside;
			if (tier >= T1) {
				// Broad clumps, never holes: the noise only dims the glow by up to a third.
				body *= 0.72F + 0.4F * fbm(x / (size * 0.3F) + 1, y / (size * 0.3F), seed + 2, tier >= T2 ? 3 : 2);
			}
			if (tier == T3) {
				body *= DeepSkyFamilies.detail(x, y, seed, tier);
			}
			float dark = 0;
			for (float[] l : lanes) {
				if (tier >= T1 || l[4] > size * 0.06F) {
					dark = Math.max(dark, seg(wx, wy, l[0], l[1], l[2], l[3], l[4]));
				}
			}
			for (float[] d : blobs) {
				if (tier >= (Math.max(d[2], d[3]) * 2 < 3 ? T2 : T1)) {
					dark = Math.max(dark, sstep(1.0F, 0.6F, (float) Math.hypot((wx - d[0]) / d[2], (wy - d[1]) / d[3])));
				}
			}
			float light = 0;
			for (float[] r : rims) {
				light += tier >= T1 ? 0.32F * seg(wx, wy, r[0], r[1], r[2], r[3], r[4]) : 0;
			}
			for (float[] k : knots) {
				light += 0.5F * g2(wx, wy, k[0], k[1], k[2] * 0.6F, k[3] * 0.6F);
			}
			float teal = 0;
			for (float[] q : rings) {
				if (tier >= (q[2] * 2 < 3 ? T2 : T1) || tier >= T1) {
					float ring = 0.6F * g1((float) Math.hypot(wx - q[0], wy - q[1]), q[2], Math.max(q[3], 0.1F));
					if (q[4] > 0) {
						teal += ring;
					} else {
						light += ring;
					}
				}
			}
			float blueLight = 0;
			for (float[] bl : blues) {
				blueLight += 0.55F * g2(wx, wy, bl[0], bl[1], bl[2] * 0.6F, bl[3] * 0.6F);
			}
			float keep = 1 - 0.9F * dark;
			o[0] = bright * (0.5F * body + light) * keep;
			o[1] = bright * teal * keep;
			o[2] = bright * blueLight * keep;
		};
		return new Design(f, new int[][] {blueDust ? BLUE : PINK, TEAL, BLUE}, new float[] {1, 1.15F, 1.05F}, BANDS, size * 1.15F + soft * 2,
			boost, new float[0]);
	}

	/** "x/y/...;x/y/..." into rows of n numbers (missing numbers are 0). */
	static float[][] list(@Nullable String text, int n) {
		if (text == null || text.isBlank()) {
			return new float[0][];
		}
		String[] items = text.split(";");
		float[][] out = new float[items.length][n];
		for (int i = 0; i < items.length; i++) {
			String[] parts = items[i].split("/");
			for (int j = 0; j < Math.min(n, parts.length); j++) {
				out[i][j] = Float.parseFloat(parts[j]);
			}
		}
		return out;
	}

	// ---------------------------------------------------------------- supernova remnants

	/**
	 * Supernova remnant filaments. Two shapes:
	 * <ul>
	 * <li>An arc (the Veil's sides): a bowed strand along the major axis, {@code bow} × half-length of sag toward +v
	 * (the convex side), centered {@code ox, oy} arcminutes from the catalog position. It splits into {@code threads}
	 * braided strands from T2 (more and finer at T3 and T4), and a teal (oxygen) strand runs on the convex, leading
	 * side.</li>
	 * <li>shell=1 (IC 443, the Pencil's whole loop): broken filaments around an oval, brightest toward {@code side}
	 * degrees (from the major axis).</li>
	 * </ul>
	 * The strands are at least 2 texels wide whatever the zoom: thicker at T1, finer and more of them close up, where
	 * their brightness wanders and they break into pieces.
	 */
	private static Design filament(Map<String, String> p, float major, float minor, float pa, int tier) {
		int seed = (int) num(p, "seed", 1);
		float bow = num(p, "bow", 0.1F), ox = num(p, "ox", 0), oy = num(p, "oy", 0);
		int threads = (int) num(p, "threads", 3);
		boolean shell = num(p, "shell", 0) > 0;
		float side = num(p, "side", 0);
		boolean leadMinus = num(p, "lead", 1) < 0; // the oxygen (teal) strand on the -v side instead
		float half = major / 2, spread = Math.max(minor, major * 0.03F) / 2;
		int strands = tier <= T1 ? 1 : tier == T2 ? Math.min(2, threads) : tier == T3 ? threads + 1 : threads * 2;
		float width = spread * (tier <= T1 ? 0.5F : tier == T2 ? 0.26F : tier == T3 ? 0.13F : 0.075F);
		Field f = (x, y, o) -> {
			if (shell) {
				float[] ax = axes(x - ox, y - oy, pa);
				float u = ax[0] / half, v = ax[1] / (Math.max(minor, major * 0.5F) / 2);
				float r = (float) Math.hypot(u, v);
				float th = (float) Math.atan2(v, u);
				float arcMask = 0.35F + 0.65F * (float) Math.pow(0.5 + 0.5 * Math.cos(th - Math.toRadians(side)), 1.5);
				float wobble = 0.06F * (vnoise((float) Math.cos(th) * 3 + 2, (float) Math.sin(th) * 3, seed) - 0.5F) * 2;
				float lines = 0;
				for (int k = 0; k < strands; k++) {
					lines = Math.max(lines, g1(r + wobble, 0.92F - 0.07F * k, Math.max(0.025F, width / half)));
				}
				float broken = tier >= T2 ? 0.35F + 0.65F * sstep(0.35F, 0.65F, fbm(u * 2.5F + 3, v * 2.5F, seed + 3, 2)) : 1;
				o[0] = 0.75F * lines * arcMask * broken;
				o[1] = tier >= T2 ? 0.55F * g1(r + wobble, 0.97F, Math.max(0.02F, width / half * 0.7F)) * arcMask * broken : 0; // oxygen on the leading edge
				return;
			}
			float[] ax = axes(x - ox, y - oy, pa);
			float u = ax[0] / half;
			float along = sstep(1.08F, 0.8F, Math.abs(u));
			float center = bow * half * (1 - u * u);
			float red = 0, teal = 0;
			for (int k = 0; k < strands; k++) {
				float lane = strands == 1 ? 0 : (k / (float) (strands - 1) - 0.5F) * 2 * spread;
				float wander = spread * 0.6F * (vnoise(u * 3.0F + k * 7, k, seed + k) - 0.5F) * 2
					+ (tier >= T3 ? spread * 0.25F * (vnoise(u * 11 + k * 3, k, seed + 20 + k) - 0.5F) * 2 : 0);
				float d = ax[1] - center - lane - wander;
				// Brightness wanders along each strand, and close up the strands break into pieces.
				float pieces = tier >= T2 ? 0.55F + 0.6F * fbm(u * 5 + k * 1.7F, k * 3.1F, seed + 11, 2) : 1;
				if (tier >= T3) {
					pieces *= sstep(0.25F, 0.45F, fbm(u * 14 + k * 2.3F, k, seed + 31, 2));
				}
				float strand = g1(d, 0, width) * pieces * (k == strands - 1 || k == 0 ? 1 : 0.8F);
				if (strands > 1 && k == (leadMinus ? 0 : strands - 1)) {
					teal = Math.max(teal, strand); // the leading, convex side
				} else {
					red = Math.max(red, strand);
				}
			}
			if (strands == 1) {
				teal = 0.45F * red;
			}
			o[0] = 0.85F * red * along;
			o[1] = 0.8F * teal * along;
		};
		float extent = (float) Math.hypot(ox, oy) + (shell ? Math.max(half, Math.max(minor, major * 0.5F) / 2) * 1.1F : half * 1.08F + spread * 2);
		return new Design(f, new int[][] {RED, TEAL}, new float[] {1, 1.05F}, BANDS, extent, 1, new float[0]);
	}

	// ---------------------------------------------------------------- planetary nebulae

	/**
	 * Phase 16 planetary nebula shapes (the {@code planetary:} family's ring and disk are in DeepSkyFamilies):
	 * <ul>
	 * <li>shells (the Cat's Eye): a bright oval core with two crossing loops (T1), an outer shell (T2), and a faint round
	 * halo out to {@code halo} × the radius (T3)</li>
	 * <li>bipolar (the Bug, the Bow-Tie): two lobes fanning out along the major axis from a dark, pinched waist; red
	 * lobes, a teal middle</li>
	 * <li>ansae (the Saturn Nebula): an oval body with a thin jet ending in a knot at each end</li>
	 * </ul>
	 * They're tiny, so they're drawn up to {@code boost} (10) times bigger while small: a bright dot at 10×, their true
	 * size from about 80× on.
	 */
	static Design planetary(String shape, Map<String, String> p, float major, float minor, float pa, int tier) {
		float boost = num(p, "boost", 10), bright = num(p, "bright", 1), halo = num(p, "halo", 2.2F);
		float ra = major / 2, q = Math.max(0.3F, minor / major);
		float[] star = {0, 0, 0, 0xDDE6FF, 0.5F};
		return switch (shape) {
			case "bipolar" -> {
				Field f = (x, y, o) -> {
					float[] ax = axes(x, y, pa);
					float u = ax[0] / ra, v = ax[1] / (ra * q);
					float lobe = 0;
					for (int s = -1; s <= 1; s += 2) {
						float lu = (u - s * 0.55F) / 0.5F;
						float lv = v / (0.2F + 0.9F * Math.min(1.1F, Math.abs(u)));
						lobe = Math.max(lobe, sstep(1.0F, 0.5F, (float) Math.hypot(lu, lv)) * (0.55F + 0.45F * sstep(1.0F, 0.2F, Math.abs(u))));
					}
					float waist = tier >= T1 ? 1 - 0.75F * g1(u, 0, 0.07F) * sstep(0.1F, 0.5F, Math.abs(v)) : 1;
					float texture = tier >= T2 ? 0.75F + 0.4F * fbm(u * 4 + 1, v * 4, 63, 2) : 1;
					o[0] = bright * 0.7F * lobe * waist * texture * sstep(0.0F, 0.35F, Math.abs(u));
					o[1] = bright * 1.0F * g2(u, v, 0, 0, 0.22F, 0.3F) * waist;
				};
				yield new Design(f, new int[][] {RED, TEAL}, new float[] {1, 1.2F}, BANDS, ra * 1.12F, boost, tier >= T2 ? star : new float[0]);
			}
			case "ansae" -> {
				Field f = (x, y, o) -> {
					float[] ax = axes(x, y, pa);
					float u = ax[0] / ra, v = ax[1] / (ra * q);
					float body = sstep(0.8F, 0.55F, (float) Math.hypot(u / 0.72F, v)) * (0.75F + 0.35F * g2(u, v, 0, 0, 0.3F, 0.4F));
					float jets = tier >= T1 ? 0.45F * (seg(u, v, -1.25F, 0, 1.25F, 0, 0.07F) * sstep(0.5F, 0.7F, Math.abs(u))) : 0;
					float knots = tier >= T1 ? 0.75F * (g2(u, v, 1.3F, 0, 0.11F, 0.11F) + g2(u, v, -1.3F, 0, 0.11F, 0.11F)) : 0;
					float rim = tier >= T2 ? 0.3F * g1((float) Math.hypot(u / 0.72F, v), 0.72F, 0.07F) : 0;
					o[0] = bright * (0.75F * body + rim);
					o[1] = bright * (jets + knots);
				};
				yield new Design(f, new int[][] {TEAL, PINK}, new float[] {1.1F, 1}, BANDS, ra * 1.5F, boost, tier >= T2 ? star : new float[0]);
			}
			default -> { // shells
				Field f = (x, y, o) -> {
					float[] ax = axes(x, y, pa);
					float u = ax[0] / ra, v = ax[1] / (ra * q);
					float r = (float) Math.hypot(u, v);
					float inner = sstep(0.6F, 0.35F, r) * (0.8F + 0.3F * g2(u, v, 0, 0, 0.25F, 0.25F));
					float loops = 0;
					if (tier >= T1) {
						for (float tilt : new float[] {35, -35}) {
							double t = Math.toRadians(tilt);
							float lu = (float) (u * Math.cos(t) + v * Math.sin(t)), lv = (float) (-u * Math.sin(t) + v * Math.cos(t));
							loops = Math.max(loops, g1((float) Math.hypot(lu / 0.95F, lv / 0.5F), 1, 0.12F));
						}
					}
					float outer = tier >= T2 ? 0.35F * g1(r, 1.15F, 0.1F) : 0;
					float haloGlow = tier >= T3 ? 0.12F * sstep(halo, halo * 0.7F, r) * sstep(1.1F, 1.4F, r) : 0;
					o[0] = bright * (0.9F * inner + 0.55F * loops + outer);
					o[1] = bright * haloGlow;
				};
				yield new Design(f, new int[][] {GREEN, RED}, new float[] {1.1F, 0.8F}, BANDS, ra * (tier >= T3 ? halo * 1.05F : 1.35F), boost,
					tier >= T2 ? star : new float[0]);
			}
		};
	}

	// ---------------------------------------------------------------- galaxies

	/**
	 * An edge-on disk galaxy with a dust lane (NGC 891, the Needle, the Whale). Parameters: bulge (0 none .. 1 big),
	 * lane (darkness 0..1), off (lane offset across the disk, fraction of the half-thickness; we see the near side of
	 * the dust), warm (1 old yellow light, 0 bluer), seed. Its light falls off in ovals, so the ends taper smoothly. The
	 * lane shows at T1 as a dimmer middle and as a dark cut-out from T2; at T3 it breaks into patches.
	 */
	private static Design edgeLane(Map<String, String> p, float major, float minor, float pa, int tier) {
		float bulge = num(p, "bulge", 0.3F), laneDark = num(p, "lane", 0.85F), off = num(p, "off", 0.1F);
		int seed = (int) num(p, "seed", 1);
		float a = major / 2, b = Math.max(minor * 0.4F, major * 0.04F);
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0] / a, v = ax[1] / b;
			float re = (float) Math.hypot(u, v * 0.8F);
			float disk = (float) Math.exp(-re / 0.38F) * sstep(1.06F, 0.8F, re);
			float core = bulge * (float) Math.exp(-(u * u) / (0.015F + 0.02F * bulge) - v * v / (0.5F + 1.5F * bulge));
			float laneShape = (float) Math.exp(-Math.pow((v - off) / 0.2F, 2)) * sstep(0.95F, 0.55F, Math.abs(u));
			float lane = tier <= T0 ? 1 : tier == T1 ? 1 - 0.4F * laneDark * laneShape : 1 - laneDark * laneShape;
			if (tier >= T3) {
				lane = 1 - (1 - lane) * (0.7F + 0.5F * fbm(u * 12 + 2, v * 2, seed, 2));
				disk *= 0.85F + 0.3F * fbm(u * 8 + 5, v * 3, seed + 1, 2);
			}
			o[0] = (0.9F * disk + core) * lane;
		};
		int[] ramp = num(p, "warm", 1) > 0 ? WARM : GRAY;
		return new Design(f, new int[][] {ramp}, new float[] {1}, BANDS, a * 1.1F, 1, new float[0]);
	}

	/**
	 * An irregular galaxy (NGC 6822, IC 1613, NGC 4449, NGC 55). Parameters: bar (0 none .. 1: a bright bar of stars
	 * along the major axis, as in NGC 6822 and NGC 55), barlen (fraction of the radius), knots (pink star-forming
	 * patches, from T2, gathered toward the +u end), seed. A ragged, patchy disk of star clouds: patchy at T1, broken
	 * into clumps and gaps at T2, a grainy swarm at T3 (where it starts to resolve into stars).
	 */
	private static Design irregular(Map<String, String> p, float major, float minor, float pa, int tier) {
		float bar = num(p, "bar", 0), barLen = num(p, "barlen", 0.55F);
		int seed = (int) num(p, "seed", 1), knotCount = (int) num(p, "knots", 10);
		float a = major / 2, q = Math.max(0.2F, minor / major);
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u0 = ax[0] / a, v0 = ax[1] / (a * q);
			float u = u0 + 0.18F * (vnoise(u0 * 2.5F, v0 * 2.5F, seed + 9) - 0.5F) * 2, v = v0 + 0.18F * (vnoise(u0 * 2.5F + 4, v0 * 2.5F, seed + 10) - 0.5F) * 2;
			float r = (float) Math.hypot(u, v);
			float halo = 0.3F * (float) Math.exp(-r / 0.4F) * sstep(1.0F, 0.6F, r);
			float barLight = bar * 0.55F * (float) Math.exp(-Math.pow(u / barLen, 4) - Math.pow(v / 0.38F, 2));
			float clumps = tier >= T1 ? 0.45F + 0.9F * sstep(0.3F, 0.75F, fbm(u * 3 + 1, v * 3, seed, tier >= T2 ? 3 : 2)) : 1;
			if (tier >= T3) {
				clumps *= 0.75F + 0.5F * fbm(u * 9 + 3, v * 9, seed + 5, 2);
			}
			o[0] = (halo + barLight) * clumps;
		};
		List<float[]> knots = new ArrayList<>();
		Rng rng = new Rng(seed * 13L + 1);
		for (int i = 0; i < knotCount; i++) {
			float u = 0.2F + 0.7F * rng.next() * rng.next() + (rng.next() < 0.3F ? -0.6F * rng.next() : 0), v = (rng.next() - 0.5F) * 0.9F;
			float[] xy = DeepSkyFamilies.fromAxes(u * a, v * a * q, pa);
			knots.add(new float[] {xy[0], xy[1], 0, 0xFF8FC0, 0.6F + 0.3F * rng.next()});
		}
		return new Design(f, new int[][] {BLUE}, new float[] {1}, BANDS, a * 1.08F, 1, tier >= T2 ? sparkles(knots) : new float[0]);
	}

	// ---------------------------------------------------------------- showpieces

	/**
	 * IC 434 and the Horsehead (Barnard 33). Reference: DSS2 color via CDS hips2fits, north up, centered on B33
	 * (85.245°, −2.458°), 15′ and 72′ fields (read 2026-11-26). Field stars: Alnitak 31′ north, σ Orionis 34′ west.
	 *
	 * Plain idea: IC 434 is a long strip of red glow running south from Alnitak, lit from the west by σ Orionis. Its
	 * east edge is the front of a dark dust cloud, and the edge is brightest right there. The Horsehead is a knob of
	 * that dust poking west into the glow. Since pictures can only add light, the horse is drawn as a hole in the glow
	 * (the art guide's "cut-out"), joined at its neck to the dark cloud. It shows from T1 (a notch) and reads as a head
	 * from about 25×.
	 *
	 * Coordinates are relative to the catalog position of IC 434, which is within 0.5′ of B33.
	 */
	private static Design horsehead(int tier) {
		// The glow's east edge (x where it starts, by y), from the references: north to south.
		float[][] edge = {{3.5F, -32}, {2.6F, -20.6F}, {0.5F, -11}, {-0.3F, -7.5F}, {-1.3F, -4.3F}, {-2.1F, -1.6F}, {-3.5F, 2.7F},
			{-4.8F, 6.4F}, {-5.5F, 15}, {-6.4F, 31}};
		Field f = (x, y, o) -> {
			float ex = edgeX(edge, y);
			float wobble = (tier >= T2 ? 0.9F : 0.5F) * (vnoise(x / 2.5F, y / 2.5F, 434) - 0.5F) * 2;
			float s = x - ex + wobble; // arcminutes west of the edge
			float rim = 0.62F * g1(s, 1.0F, tier >= T2 ? 0.9F : 1.4F) * (0.75F + 0.35F * sstep(8, -30, y)); // brightest toward Alnitak
			float broad = 0.26F * (float) Math.exp(-Math.max(0, s) / 10.0F) * sstep(-0.6F, 0.8F, s);
			float glow = (rim + broad) * sstep(-0.3F, 0.3F, s) * sstep(36, 26, Math.abs(y)) * sstep(30, 20, s);
			if (tier >= T2) {
				glow *= 0.8F + 0.35F * fbm(x / 3 + 4, y / 3, 435, 3); // streaks and clumps in the glow
			}
			// The horse: its outline (traced from the references, then simplified), joined to the dark cloud at its
			// neck. A soft edge a quarter of an arcminute wide keeps it from shimmering.
			float horse = tier >= T1 ? sstep(0.25F, -0.1F, polygonDistance(HORSE, x, y)) : 0;
			o[0] = glow * (1 - horse);
		};
		return new Design(f, new int[][] {PINK}, new float[] {1}, BANDS, 34, 1, new float[0]);
	}

	/**
	 * Centaurus A (NGC 5128, C77). Reference: DSS2 color via hips2fits, 30′ field, north up (2026-11-27): a round,
	 * bright ball of old stars about 6′ across in a halo out to ~13′, crossed by a warped dark dust lane at PA ≈ 110°,
	 * about 9′ long and 1.3′ thick (the remains of a spiral galaxy it swallowed). The lane shows from T1; at T3 its edges
	 * light up blue with the young stars born in the collision.
	 */
	private static Design centaurusA(float major, int tier) {
		float halo = major / 2;
		Field f = (x, y, o) -> {
			float r = (float) Math.hypot(x, y * 1.1F);
			float body = 1.1F * (float) Math.exp(-r / 1.2F) + 0.45F * (float) Math.exp(-r / 3.5F) + 0.12F * sstep(halo, halo * 0.4F, r);
			float[] ax = axes(x, y, 110);
			float u = ax[0], v = ax[1];
			float warp = 0.35F * (float) Math.sin(u / 4.5F * Math.PI) - 0.08F * u; // the lane's S-shaped twist
			float laneShape = g1(v - warp, 0, 0.55F) * sstep(5.2F, 3.2F, Math.abs(u));
			float lane = tier >= T1 ? 1 - 0.9F * laneShape : 1 - 0.4F * laneShape;
			if (tier >= T3) {
				lane = 1 - (1 - lane) * (0.75F + 0.4F * fbm(u * 1.5F + 2, v * 3, 77, 2));
			}
			o[0] = body * lane;
			o[1] = tier >= T3 ? 0.3F * g1(Math.abs(v - warp), 0.75F, 0.18F) * sstep(4.5F, 2.5F, Math.abs(u)) * (0.6F + 0.6F * fbm(u * 2, v, 78, 2)) : 0;
		};
		return new Design(f, new int[][] {WARM, BLUE}, new float[] {1, 1.1F}, BANDS, halo * 1.05F, 1, new float[0]);
	}

	/**
	 * The Antennae (NGC 4038 and 4039, C60 and C61). Reference: DSS2 color via hips2fits, 15′ field, north up
	 * (2026-11-27): two overlapping galaxy bodies, NGC 4038 to the north (about 1.9′) and NGC 4039 just south (1.6′),
	 * with faint tidal tails curving out east, one north and one south, in a "C" about 13′ tall. Coordinates are from
	 * NGC 4038's catalog position. The tails show from T1; pink knots of new stars (the collision's starburst) from T2.
	 */
	private static Design antennae(int tier) {
		float[][] tailNorth = {{-0.1F, -0.5F}, {-1.2F, -1.6F}, {-2.2F, -2.75F}, {-3.0F, -4.2F}, {-3.5F, -5.6F}};
		float[][] tailSouth = {{0.2F, 1.7F}, {-1.0F, 2.8F}, {-2.2F, 4.0F}, {-1.9F, 5.3F}, {-1.5F, 6.2F}, {0.7F, 7.5F}};
		Field f = (x, y, o) -> {
			float a = sstep(1.0F, 0.4F, (float) Math.hypot((x + 0.06F) / 1.0F, (y + 0.5F) / 0.85F));
			float bb = sstep(1.0F, 0.4F, (float) Math.hypot((x - 0.2F) / 0.85F, (y - 1.4F) / 0.65F));
			float body = 0.75F * Math.max(a, bb) * (tier >= T2 ? 0.75F + 0.45F * fbm(x * 2 + 1, y * 2, 60, 2) : 1);
			float tails = 0;
			if (tier >= T1) {
				for (float[][] tail : new float[][][] {tailNorth, tailSouth}) {
					for (int i = 1; i < tail.length; i++) {
						float fade = 1 - 0.6F * i / tail.length;
						tails = Math.max(tails, fade * seg(x, y, tail[i - 1][0], tail[i - 1][1], tail[i][0], tail[i][1], 0.32F));
					}
				}
			}
			o[0] = body;
			o[1] = 0.22F * tails;
		};
		List<float[]> knots = new ArrayList<>();
		Rng rng = new Rng(6061);
		for (int i = 0; i < 14; i++) {
			float t = (float) (rng.next() * Math.PI * 2);
			float rr = 0.5F + 0.4F * rng.next();
			boolean north = rng.next() < 0.6F;
			knots.add(new float[] {(north ? -0.06F : 0.2F) + rr * (float) Math.cos(t), (north ? -0.5F : 1.4F) + rr * 0.8F * (float) Math.sin(t), 0,
				0xFF8FC0, 0.6F + 0.3F * rng.next()});
		}
		return new Design(f, new int[][] {WARM, GRAY}, new float[] {1.1F, 1}, BANDS, 8.5F, 1, tier >= T2 ? sparkles(knots) : new float[0]);
	}

	/**
	 * The Horsehead's outline (arcminutes from IC 434's catalog position, x west, y south), clockwise from the back of
	 * the head: the ear, forehead, snout pointing west, mouth, jaw, throat, the narrow neck into the dark cloud, and back up
	 * the mane. Glow shows behind the ears and under the jaw, so the head stands out on its neck.
	 */
	static final float[][] HORSE = {{-0.75F, -2.9F}, {-0.1F, -3.05F}, {0.45F, -2.35F}, {1.15F, -1.65F}, {1.75F, -0.95F}, {1.65F, -0.3F},
		{1.2F, -0.05F}, {1.25F, 0.7F}, {0.55F, 1.35F}, {-0.3F, 1.5F}, {-1.2F, 1.9F}, {-2.6F, 2.4F}, {-3.8F, 2.4F}, {-3.8F, -0.2F},
		{-2.2F, -0.4F}, {-1.2F, -1.6F}, {-1.05F, -2.5F}};

	/** Signed distance to a closed polygon: negative inside. */
	static float polygonDistance(float[][] poly, float x, float y) {
		float best = Float.MAX_VALUE;
		boolean inside = false;
		for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
			float x0 = poly[j][0], y0 = poly[j][1], x1 = poly[i][0], y1 = poly[i][1];
			if ((y1 > y) != (y0 > y) && x < (x0 - x1) * (y - y1) / (y0 - y1) + x1) {
				inside = !inside;
			}
			float dx = x1 - x0, dy = y1 - y0;
			float t = Math.max(0, Math.min(1, ((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy)));
			best = Math.min(best, (float) Math.hypot(x - x0 - t * dx, y - y0 - t * dy));
		}
		return inside ? -best : best;
	}

	/** The x of a north-to-south polyline at height y. */
	private static float edgeX(float[][] line, float y) {
		if (y <= line[0][1]) {
			return line[0][0];
		}
		for (int i = 1; i < line.length; i++) {
			if (y <= line[i][1]) {
				float t = (y - line[i - 1][1]) / (line[i][1] - line[i - 1][1]);
				return line[i - 1][0] + t * (line[i][0] - line[i - 1][0]);
			}
		}
		return line[line.length - 1][0];
	}
}
