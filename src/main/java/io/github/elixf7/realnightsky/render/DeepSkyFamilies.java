package io.github.elixf7.realnightsky.render;

import static io.github.elixf7.realnightsky.render.DeepSkyPainter.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The Phase 14 painter families: designs driven by each object's measured properties instead of one shape per type,
 * with detail tiers. No Minecraft imports.
 *
 * A family painter key carries its numbers after a colon, e.g. {@code king:c=1.53,rc=0.62,rh=1.69,mu=16.59,e=0.11}
 * (from the Harris catalogue for M13), so deep_sky.tsv can hold them and the design cache keys on them.
 */
final class DeepSkyFamilies {
	private DeepSkyFamilies() {}

	/** The design for a family painter key, or null if the key isn't one of these families. */
	static @Nullable Design design(String painter, float major, float minor, float pa, int tier) {
		int colon = painter.indexOf(':');
		if (colon > 0) {
			Map<String, String> p = params(painter.substring(colon + 1));
			return switch (painter.substring(0, colon)) {
				case "king" -> king(p, pa, tier);
				case "galaxy" -> galaxy(p, major, minor, pa, tier);
				case "planetary" -> switch (p.getOrDefault("shape", "ring")) {
					case "shells", "bipolar", "ansae" -> NebulaFamilies.planetary(p.get("shape"), p, major, minor, pa, tier);
					default -> planetary(p, major, minor, pa, tier);
				};
				default -> NebulaFamilies.design(painter.substring(0, colon), p, major, minor, pa, tier);
			};
		}
		return switch (painter) {
			case "m1" -> crab(tier);
			case "m8" -> lagoon(tier);
			case "m16" -> eagle(tier);
			case "m20" -> trifid(tier);
			case "m76" -> littleDumbbell(major, minor, pa, tier);
			case "m82" -> cigar(major, minor, pa, tier);
			default -> NebulaFamilies.showpiece(painter, major, minor, pa, tier);
		};
	}

	static Map<String, String> params(String text) {
		Map<String, String> map = new HashMap<>();
		for (String part : text.split(",")) {
			int eq = part.indexOf('=');
			if (eq > 0) {
				map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
			}
		}
		return map;
	}

	private static float num(Map<String, String> p, String key, float fallback) {
		String v = p.get(key);
		return v == null ? fallback : Float.parseFloat(v);
	}

	/** Sky offset (x west, y south, arcminutes) of a point at (u, v) along an object's major/minor axes. */
	static float[] fromAxes(float u, float v, float pa) {
		double t = Math.toRadians(pa);
		float dx = (float) -Math.sin(t), dy = (float) -Math.cos(t);
		return new float[] {u * dx - v * dy, u * dy + v * dx};
	}

	// ---------------------------------------------------------------- globular clusters

	/** King (1962) projected density, 1 at the center: (1/√(1+(r/rc)²) − 1/√(1+(rt/rc)²))², normalized. */
	static float kingProfile(float r, float rc, float rt) {
		if (r >= rt) {
			return 0.0F;
		}
		double edge = 1.0 / Math.sqrt(1.0 + (rt / rc) * (rt / rc));
		double center = 1.0 - edge;
		double v = 1.0 / Math.sqrt(1.0 + (r / rc) * (r / rc)) - edge;
		return (float) (v * v / (center * center));
	}

	/**
	 * A globular cluster from its measured structure (Harris 1996, 2010 edition): concentration c = log(rt/rc), core
	 * radius rc and half-light radius rh (arcminutes), central surface brightness mu (V mag per square arcsecond) and
	 * ellipticity e.
	 *
	 * Plain idea: each cluster's real light profile decides its look. A collapsed core like M15's is a tiny blazing
	 * point in a loose halo; M4 is a broad, faint, grainy ball. The glow follows the King profile, softened the way the
	 * eye sees it (to the power 0.55), and is brighter for a brighter center. Stars are scattered by the same profile,
	 * mostly dim (these members are fainter than any catalog star), with a few orange giants listed first so they show
	 * at low tiers.
	 */
	private static Design king(Map<String, String> p, float pa, int tier) {
		float c = num(p, "c", 1.5F), rc = num(p, "rc", 0.5F), rh = num(p, "rh", 1.5F), mu = num(p, "mu", 16.5F), e = num(p, "e", 0.0F);
		float rt = rc * (float) Math.pow(10.0, c);
		float extent = Math.min(rt, 4.5F * rh);
		// Close up the cluster "resolves": the glow eases back as more of its stars show one by one.
		float amp = 2.2F * (float) Math.pow(10.0, -0.25 * (mu - 15.0)) * (tier >= T4 ? 0.72F : tier == T3 ? 0.88F : 1.0F);
		float q = 1.0F - e;
		Field f = (x, y, o) -> {
			float[] a = axes(x, y, pa);
			float r = (float) Math.hypot(a[0], a[1] / q);
			o[0] = amp * (float) Math.pow(kingProfile(r, rc, rt), 0.55);
		};
		List<float[]> giants = new ArrayList<>();
		List<float[]> members = new ArrayList<>();
		Rng rng = new Rng((long) (rc * 1000 + rh * 7 + c * 13));
		// The same list at every tier (tiers show its first part), so stars never jump as you zoom.
		int wanted = Math.round(Math.max(200, Math.min(2500, 480 * rh)));
		int guard = 0;
		while (members.size() + giants.size() < wanted && guard++ < wanted * 80) {
			float r = extent * (float) Math.sqrt(rng.next());
			if (rng.next() > Math.pow(kingProfile(r, rc, rt), 0.55)) {
				continue;
			}
			double ang = rng.next() * Math.PI * 2;
			float[] xy = fromAxes(r * (float) Math.cos(ang), r * (float) Math.sin(ang) * q, pa);
			float kind = rng.next();
			if (kind < 0.07F) {
				giants.add(new float[] {xy[0], xy[1], 0, 0xFFB878, 0.5F + 0.15F * rng.next()}); // red giants
			} else {
				members.add(new float[] {xy[0], xy[1], 0, kind < 0.12F ? 0xD8E4FF : 0xFFF1DC, 0.24F + 0.26F * rng.next()});
			}
		}
		giants.addAll(members);
		return new Design(f, new int[][] {OLD}, new float[] {1}, CLUSTER_BANDS, extent, 1, sparkles(giants));
	}

	// ---------------------------------------------------------------- galaxies

	/**
	 * A disk galaxy from its morphology. Parameters:
	 * <ul>
	 * <li>s: Hubble stage (0 S0, 1 Sa, 2 Sab, 3 Sb, 4 Sbc, 5 Sc, 6 Scd, 7 Sd, 8 Sm)</li>
	 * <li>bar: bar strength 0..1 (SB ≈ 1, SAB ≈ 0.5); bl: bar half-length (fraction of the radius); ba: bar angle from
	 * the major axis, in the galaxy's own plane (degrees)</li>
	 * <li>ring: inner ring radius (fraction; 0 = none); floc: 0 grand design .. 1 patchy, many short arms</li>
	 * <li>lop: lopsidedness 0..1 toward angle lopa; knots: star-forming regions at full detail; seed</li>
	 * </ul>
	 * Plain idea: the stage sets the bulge's size and how tightly the arms wind (Sa: big bulge, tight arms; Sc: small
	 * bulge, open arms); bars, rings and patchiness come from the object's own classification. Detail arrives by tier:
	 * a smudge with a core (T0), the disk's shape and a hint of arms (T1), full arms, bar and ring (T2), then broken-up
	 * arms and pink star-forming knots (T3+).
	 */
	private static Design galaxy(Map<String, String> p, float major, float minor, float pa, int tier) {
		float stage = num(p, "s", 4), bar = num(p, "bar", 0), bl = num(p, "bl", 0.3F), ba = num(p, "ba", 30);
		float ring = num(p, "ring", 0), floc = num(p, "floc", 0), lop = num(p, "lop", 0), lopa = num(p, "lopa", 0);
		int seed = (int) num(p, "seed", 1);
		float q = Math.max(0.12F, minor / major), a = major / 2;
		// Early types (Sa) have big bulges; late ones (Scd, Sd: M33, M101) little more than a bright nucleus.
		float bulgeR = Math.max(0.018F, 0.16F - 0.02F * stage);
		float bulgeAmp = Math.max(0.45F, 1.35F - 0.12F * stage);
		double pitch = Math.toRadians(8 + 3.2 * stage);
		float r0 = bar > 0 ? bl : 0.12F;
		float armContrast = tier <= T0 ? 0.0F : tier == T1 ? 0.45F : 1.0F;
		float barAngle = (float) Math.toRadians(ba);
		// Short arcs for flocculent arms: start radius, start angle, length (in angle), width (fraction of the radius).
		List<float[]> arcList = new ArrayList<>();
		Rng arcRng = new Rng(seed * 17L + 3);
		for (int i = 0; i < 34; i++) {
			arcList.add(new float[] {0.18F + 0.6F * arcRng.next(), (float) (arcRng.next() * Math.PI * 2), 0.6F + 0.9F * arcRng.next(),
				0.025F + 0.02F * arcRng.next()});
		}
		float[][] arcs = arcList.toArray(new float[0][]);
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0] / a, v = ax[1] / q / a; // in the galaxy's own plane, radius 1 at the edge
			float r = (float) Math.hypot(u, v) + 1e-6F;
			float th = (float) Math.atan2(v, u);
			float bulge = bulgeAmp * (float) (Math.exp(-r / (bulgeR * 0.45)) * 0.7 + Math.exp(-r / bulgeR) * 0.5);
			float bu = (float) (u * Math.cos(barAngle) + v * Math.sin(barAngle));
			float bv = (float) (-u * Math.sin(barAngle) + v * Math.cos(barAngle));
			float barLight = tier >= T1 ? bar * 0.4F * g2(bu, bv, 0, 0, bl * 0.55F, bl * 0.11F) : 0;
			double phase = th - barAngle - Math.log(Math.max(r, r0) / r0) / Math.tan(pitch);
			float grand = (float) Math.pow(0.5 + 0.5 * Math.cos(2 * phase), 3);
			// Flocculent: many short arcs that each follow the spiral's pitch (M63), instead of two long arms.
			float patchy = 0;
			if (floc > 0) {
				for (float[] arc : arcs) {
					double along = Math.log(r / arc[0]) / Math.tan(pitch);
					if (along < -0.05 || along > arc[2]) {
						continue;
					}
					double d = Math.IEEEremainder(th - arc[1] - along, 2 * Math.PI) * r;
					patchy = Math.max(patchy, (float) Math.exp(-d * d / (2 * arc[3] * arc[3])) * sstep(-0.05F, 0.15F, (float) along)
						* sstep((float) arc[2], (float) arc[2] - 0.25F, (float) along));
				}
			}
			float arm = ((1 - floc) * grand + floc * patchy) * sstep(0.06F, 0.22F, r); // no arm pattern inside the bulge
			if (tier >= T3) {
				arm *= 0.65F + 0.6F * sstep(0.3F, 0.6F, fbm(u * 7 + 1, v * 7, seed + 3, 2)); // arms break into segments
			}
			float lopsided = 1 + lop * (float) Math.cos(th - Math.toRadians(lopa)) * sstep(0.2F, 0.6F, r);
			float disk = 0.62F * (float) Math.exp(-r / 0.36F) * lopsided * sstep(1.05F, 0.8F, r);
			float ringLight = ring > 0 && tier >= T2 ? 0.25F * g1(r, ring, 0.035F) : 0;
			o[0] = bulge + barLight;
			// Phase 16: a faint envelope out to the catalog's size, so the outline is the galaxy's real oval (before, only the
			// arms reached the edge and nearly round galaxies came out S-shaped; DeepSkyShapeTest).
			float envelope = 0.08F * sstep(1.0F, 0.6F, r);
			o[1] = Math.max(envelope, disk * (0.3F + 0.9F * armContrast * arm)) + ringLight;
		};
		List<float[]> knots = new ArrayList<>();
		int full = (int) num(p, "knots", 6 + 3 * stage);
		int count = tier >= T3 ? full : tier == T2 ? full / 3 : 0;
		Rng rng = new Rng(seed * 31L + 7);
		for (int i = 0; i < count; i++) {
			float r = 0.3F + 0.6F * rng.next();
			double th = barAngle + Math.log(Math.max(r, r0) / r0) / Math.tan(pitch) + (rng.next() < 0.5 ? Math.PI : 0) + 0.25 * (rng.next() - 0.5);
			if (floc > 0.5F) {
				float[] arc = arcs[(int) (rng.next() * arcs.length)];
				double along = rng.next() * arc[2];
				r = arc[0] * (float) Math.exp(along * Math.tan(pitch));
				th = arc[1] + along;
			}
			float[] xy = fromAxes(r * (float) Math.cos(th) * a, r * (float) Math.sin(th) * a * q, pa);
			knots.add(new float[] {xy[0], xy[1], i == 0 && stage >= 6 ? 1 : 0, 0xFF8FC0, 0.7F + 0.25F * rng.next()});
		}
		int[] diskRamp = stage >= 5 ? BLUE : GRAY;
		return new Design(f, new int[][] {WARM, diskRamp}, new float[] {1.2F, 1}, BANDS, a * 1.06F, 1, sparkles(knots));
	}

	// ---------------------------------------------------------------- planetary nebulae

	/**
	 * A planetary nebula. shape = ring (M57: a bright shell, red outside, teal inside, a faint fill; the long sides
	 * brighter) or disk (the Owl: a faint, even disc with two dark "eyes"). bright = overall strength (faint ones stay
	 * in the SAGE ramp's low bands); boost = how much bigger it's drawn while small; eye, eyea = the eyes' distance
	 * (fraction of the radius) and angle (degrees from the major axis).
	 */
	private static Design planetary(Map<String, String> p, float major, float minor, float pa, int tier) {
		String shape = p.getOrDefault("shape", "ring");
		float bright = num(p, "bright", 1.0F), boost = num(p, "boost", 2.5F);
		float qa = Math.max(0.5F, minor / major), ra = major / 2;
		if (shape.equals("disk")) {
			float eye = num(p, "eye", 0.3F), eyeAngle = num(p, "eyea", 100);
			boolean teal = num(p, "teal", 0) > 0;
			double t = Math.toRadians(eyeAngle);
			float ex = (float) Math.cos(t) * eye * ra, ey = (float) Math.sin(t) * eye * ra;
			Field f = (x, y, o) -> {
				float[] a = axes(x, y, pa);
				float r = (float) Math.hypot(a[0], a[1] / qa) / ra;
				float disc = sstep(1.0F, 0.82F, r) * (0.85F + 0.25F * g1(r, 0, 0.6F));
				float eyes = tier >= T1 && eye > 0 ? 0.75F * (g2(a[0], a[1], ex, ey, ra * 0.17F, ra * 0.19F) + g2(a[0], a[1], -ex, -ey, ra * 0.17F, ra * 0.19F)) : 0;
				float rim = tier >= T2 && teal ? 0.25F * g1(r, 0.85F, 0.1F) : 0; // a slightly brighter edge close up
				o[0] = bright * (0.55F * disc + rim) * (1 - Math.min(0.9F, eyes));
			};
			// Phase 16: most planetaries are a bright blue-green disc (teal=1); the Owl keeps its dim grey-green.
			return new Design(f, new int[][] {teal ? TEAL : SAGE}, new float[] {1}, BANDS, ra * 1.1F, boost, teal ? new float[] {0, 0, 0, 0xDDE6FF, 0.5F} : new float[0]);
		}
		Field f = (x, y, o) -> {
			float[] a = axes(x, y, pa);
			float e = (float) Math.hypot(a[0] / ra, a[1] / (ra * qa));
			float side = 0.8F + 0.3F * (float) Math.abs(a[1] / (ra * qa) / Math.max(1e-3, e));
			o[0] = bright * (g1(e, 0.98F, 0.09F) * side * 1.05F + (tier >= T3 ? 0.1F * g1(e, 1.45F, 0.25F) : 0));
			o[1] = bright * g1(e, 0.78F, 0.1F) * side;
			o[2] = bright * 0.3F * (float) Math.exp(-Math.pow(e / 0.62F, 4));
		};
		float[] star = {0, 0, 0, 0xDDE6FF, 0.5F}; // the central star (mag ~15): shows once it's big enough
		return new Design(f, new int[][] {RED, TEAL, BLUE}, new float[] {1, 1.15F, 0.5F}, BANDS, ra * (tier >= T3 ? 1.75F : 1.2F), boost,
			tier >= T2 ? star : new float[0]);
	}

	// ---------------------------------------------------------------- showpieces with detail tiers

	/** The Crab with detail tiers: the filaments get finer as it grows. */
	private static Design crab(int tier) {
		float freq = tier <= T1 ? 1.2F : tier == T2 ? 1.8F : 2.6F;
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, 125);
			float r = (float) Math.hypot(ax[0] / 3.2F, ax[1] / 2.2F);
			float edge = sstep(1.05F, 0.85F, r);
			float ridge = 1 - Math.abs(2 * fbm(x * freq + 4, y * freq, 41, 3) - 1);
			float fil = sstep(0.62F, 0.85F, ridge);
			o[0] = edge * (0.22F + 0.85F * fil) * (0.55F + 0.55F * r);
			o[1] = 0.8F * (float) Math.exp(-r * r / 0.2F) * (tier >= T3 ? 0.85F + 0.3F * fbm(x * 2 + 9, y * 2, 44, 2) : 1);
		};
		return new Design(f, new int[][] {RED, BLUE}, new float[] {1, 1.1F}, BANDS, 3.6F, 1, new float[0]);
	}

	/**
	 * The Lagoon with detail tiers: a soft glow with its dark channel (T0–T1), then the bright Hourglass and ragged cloud
	 * edges (T2), then small dark Bok globules (T3+).
	 */
	private static Design lagoon(int tier) {
		float warp = tier >= T2 ? 4.0F : 2.5F;
		Field f = (x, y, o) -> {
			float wx = x + warp * (vnoise(x / 7, y / 7, 12) - 0.5F) * 2, wy = y + warp * (vnoise(x / 7 + 7, y / 7 + 2, 13) - 0.5F) * 2;
			float body = 0.55F * g2(wx, wy, 0, 0, 22, 10) + 0.25F * g2(wx, wy, -8, -2, 30, 15);
			if (tier >= T2) {
				body *= 0.75F + 0.5F * fbm(wx / 6 + 1, wy / 6, 19, 3);
			}
			if (tier >= T3) {
				body *= 0.82F + 0.36F * fbm(wx / 1.6F + 3, wy / 1.6F, 23, 2); // clumps a few texels wide close up
			}
			float hourglass = tier >= T2 ? 1.1F * g2(wx, wy, 6, 1, 2.2F, 2.6F) : 0.5F * g2(wx, wy, 6, 1, 3.5F, 3.5F);
			float lagoon = 1 - 0.9F * seg(wx, wy, -20, 6, 18, -2, 1.6F) * sstep(-14, -4, wx);
			float globules = 1;
			if (tier >= T3) {
				for (float[] gl : new float[][] {{-2, 3.5F}, {1.5F, 4.2F}, {-6, 2.5F}, {9, -2}, {3, -3.5F}}) {
					globules *= 1 - 0.9F * g2(x, y, gl[0], gl[1], 0.45F, 0.6F);
				}
			}
			o[0] = (body + hourglass * 0.4F) * lagoon * globules;
			o[1] = hourglass * lagoon * globules;
		};
		return new Design(f, new int[][] {PINK, WARM}, new float[] {1, 1.3F}, BANDS, 46, 1, new float[0]);
	}

	/**
	 * The Eagle with detail tiers: an irregular glow around its cluster (T0–T2), then the Pillars of Creation as dark
	 * fingers cut out of the glow (T3+, the "cutout" idea; they're 2–4′ long, so they only make sense close up).
	 */
	private static Design eagle(int tier) {
		Field f = (x, y, o) -> {
			float wx = x + 2.5F * (vnoise(x / 5, y / 5, 21) - 0.5F) * 2, wy = y + 2.5F * (vnoise(x / 5 + 4, y / 5, 22) - 0.5F) * 2;
			float body = 0.75F * g2(wx, wy, 0, 1, 11, 9) * (0.7F + 0.55F * fbm(wx / 5 + 2, wy / 5, 16, 3)) + 0.2F * g2(wx, wy, -5, -3, 7, 6);
			float pillars = 0;
			if (tier >= T3) {
				// Three columns rising from the south-east toward the north-west, wide at the base and narrow at the tip
				// (positions approximate: check against a north-up reference before shipping).
				// They point north-west, toward the young cluster whose light carves them (tips up and to the right on a
				// north-up picture); the tallest about 4′ long.
				float[][] cols = {{-4.6F, 5.4F, -1.8F, 2.0F, 0.95F}, {-2.4F, 6.2F, -0.9F, 4.3F, 0.75F}, {-0.4F, 6.8F, 0.5F, 5.5F, 0.6F}};
				for (float[] c : cols) {
					float dx = c[2] - c[0], dy = c[3] - c[1];
					float t = Math.max(0, Math.min(1, ((x - c[0]) * dx + (y - c[1]) * dy) / (dx * dx + dy * dy)));
					pillars = Math.max(pillars, seg(x, y, c[0], c[1], c[2], c[3], c[4] * (1.0F - 0.3F * t)));
				}
			}
			o[0] = body * (1 - 0.95F * pillars) * sstep(17, 11, (float) Math.hypot(x, y));
		};
		return new Design(f, new int[][] {PINK}, new float[] {1}, BANDS, 18, 1, new float[0]);
	}

	/**
	 * A shared close-up detail layer for big glowing nebulae (Phase 14): 1 while small; clumps about 1.6′ across at
	 * T3 and finer ones at T4, so an 80× view of M42 or M8 isn't one flat color. These are shapes in the glow (they
	 * change which band a texel falls in), not per-texel grain.
	 */
	static float detail(float x, float y, int seed, int tier) {
		if (tier < T3) {
			return 1;
		}
		float d = 0.82F + 0.36F * fbm(x / 1.6F + 3, y / 1.6F, seed + 101, 2);
		if (tier >= T4) {
			d *= 0.88F + 0.24F * fbm(x / 0.7F + 1, y / 0.7F, seed + 202, 2);
		}
		return d;
	}

	/**
	 * The Trifid (M20): a round red glow split by three uneven dark lanes, with the blue reflection nebula to the
	 * north. Phase 14 rework: ragged edges and lanes that taper and wander, instead of a geometric pie.
	 */
	private static Design trifid(int tier) {
		Field f = (x, y, o) -> {
			float warp = tier >= T2 ? 1.6F : 0.8F;
			float wx = x + warp * (vnoise(x / 2.5F, y / 2.5F, 61) - 0.5F) * 2, wy = y + warp * (vnoise(x / 2.5F + 9, y / 2.5F, 62) - 0.5F) * 2;
			float r = (float) Math.hypot(wx, wy);
			float red = 0.85F * sstep(8.8F, 6.2F, r) * (0.8F + 0.3F * g2(wx, wy, 0, 0, 4, 4));
			float lanes = 0;
			if (tier >= T1) {
				// Three lanes from just off the center, wide near the middle and thinning outward, each with a bend.
				float[][] arms = {{80, 9.5F, 1.0F}, {205, 8.5F, 0.85F}, {325, 9.0F, 0.75F}};
				for (float[] arm : arms) {
					double t = Math.toRadians(arm[0]);
					float mx = 0.5F + 4.5F * (float) Math.cos(t + 0.12), my = 0.4F + 4.5F * (float) Math.sin(t + 0.12);
					float ex = arm[1] * (float) Math.cos(t), ey = arm[1] * (float) Math.sin(t);
					float lane = Math.max(seg(wx, wy, 0.5F, 0.4F, mx, my, arm[2]), seg(wx, wy, mx, my, ex, ey, arm[2] * 0.6F));
					lanes = Math.max(lanes, lane);
				}
			}
			float detail = detail(wx, wy, 20, tier);
			o[0] = red * (1 - 0.92F * lanes) * detail;
			o[1] = 0.55F * g2(wx, wy, 0, -12, 8, 6) * sstep(6, 8.5F, r) * detail; // the blue reflection nebula to the north
		};
		return new Design(f, new int[][] {PINK, BLUE}, new float[] {1, 1}, BANDS, 19, 1, new float[0]);
	}

	/**
	 * The Little Dumbbell (M76): a bright box-shaped bar (a ring seen edge-on) with brighter knots at its ends and a
	 * teal heart, and two faint loops on either side across it that show only close up. Phase 14 rework (before: a
	 * big orange oval with a thin teal line).
	 */
	private static Design littleDumbbell(float major, float minor, float pa, int tier) {
		float ra = major / 2;
		Field f = (x, y, o) -> {
			float[] a = axes(x, y, pa);
			float u = a[0] / ra, v = a[1] / ra;
			float box = sstep(0.8F, 0.62F, Math.abs(u)) * sstep(0.4F, 0.28F, Math.abs(v));
			float knots = tier >= T1 ? 0.6F * (g2(u, v, 0.5F, 0, 0.14F, 0.14F) + g2(u, v, -0.5F, 0, 0.14F, 0.14F)) : 0;
			// Faint lobes bulging out on both sides across the bar, like a butterfly's hind wings.
			float lobe = (float) Math.hypot(u / 0.75F, (Math.abs(v) - 0.42F) / 0.5F);
			float loops = tier >= T2 ? (0.16F * sstep(1.05F, 0.85F, lobe) + 0.16F * g1(lobe, 0.95F, 0.1F)) * sstep(0.25F, 0.45F, Math.abs(v)) : 0;
			o[0] = 0.6F * box + knots;
			o[1] = 0.7F * box * g2(u, v, 0, 0, 0.3F, 0.13F);
			o[2] = loops;
		};
		return new Design(f, new int[][] {RED, TEAL, PINK}, new float[] {1, 1.3F, 0.8F}, BANDS, ra * 1.15F, 2.0F, new float[0]);
	}

	/**
	 * The Cigar Galaxy (M82): a bright, mottled edge-on body crossed by dark dust patches, with red filaments of
	 * hydrogen blowing out of its middle on both sides (a starburst wind). Phase 14 rework (before: a chunky polygon
	 * with two triangular spikes). The plumes show from T2, their filaments from T3.
	 */
	private static Design cigar(float major, float minor, float pa, int tier) {
		float a = major / 2, b = Math.max(minor / 2, major * 0.1F);
		Field f = (x, y, o) -> {
			float[] ax = axes(x, y, pa);
			float u = ax[0] / a, v = ax[1] / b;
			// A cigar: flat along its length, rounded at the ends (not a diamond).
			float body = 1.1F * (float) Math.exp(-Math.pow(Math.abs(u) / 0.62F, 1.8)) * (float) Math.exp(-Math.pow(v / 0.62F, 2));
			if (tier >= T2) {
				// Dark dust patches crossing the middle, narrow and many.
				float dust = sstep(0.55F, 0.75F, fbm(u * 10 + 3, v * 2.4F, 82, 2)) * sstep(0.7F, 0.15F, Math.abs(u)) * sstep(1.0F, 0.2F, Math.abs(v));
				body *= 1 - 0.65F * dust;
			}
			float plumes = 0;
			if (tier >= T3) {
				// Faint filaments fanning out of the middle on both sides (only close up; they're faint).
				float fan = (float) Math.exp(-Math.pow(u / (0.12F + 0.12F * Math.abs(v)), 2)) * sstep(0.8F, 1.4F, Math.abs(v)) * sstep(3.2F, 2.0F, Math.abs(v));
				float threads = sstep(0.55F, 0.8F, 1 - Math.abs(2 * fbm(u / (0.12F + 0.1F * Math.abs(v)) * 1.2F, v * 1.1F, 84, 2) - 1));
				plumes = (tier >= T4 ? 0.26F : 0.2F) * fan * threads;
			}
			o[0] = body;
			o[1] = plumes;
		};
		return new Design(f, new int[][] {WARM, RED}, new float[] {1, 0.9F}, BANDS, Math.max(a * 1.1F, b * 3.4F), 1, new float[0]);
	}
}
