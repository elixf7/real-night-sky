package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;

/**
 * Paints a planet's spyglass picture as pixel art (Phase 8; maps and real rotation since Phase 15), correct for
 * tonight: which side is lit, which side faces us as it turns, how far Saturn's rings are tilted, and where moon
 * shadows fall on Jupiter. No Minecraft imports.
 *
 * Plain idea: for every pixel of a small square image, work out whether it's on the planet (or its rings), where on
 * the planet's surface it lands (latitude and longitude, from the planet's real spin axes), what's there
 * ({@link PlanetMaps}), whether the Sun lights it, and how close to the edge it is (the edge darkens in three flat steps,
 * like the rest of the sky's pixel art). Jupiter and Saturn are drawn slightly squashed, as they are. Directions are in
 * the image's own frame: x to the right, y up, z toward the viewer, matching the quad on screen.
 */
public final class PlanetPainter {
	/** Saturn's rings reach 2.27 times its radius; its picture is this much wider than the globe. */
	static final float SATURN_WIDTH = 2.3F;

	/**
	 * Everything that decides the picture.
	 *
	 * @param globePx       the globe's diameter in pixels
	 * @param sunX          unit vector toward the Sun's side, in image coordinates (x right, y up)
	 * @param phaseAngle    degrees (0 = full)
	 * @param poleX         the north pole's direction projected on the image (not normalized: short = pole toward us)
	 * @param ringTilt      Saturn's ring tilt, degrees (signed)
	 * @param axes          the planet's surface axes in image coordinates (x, y, z each): through longitude 0 on the
	 *                      equator, through 90° east, and the north pole; 9 floats (PlanetRotation, Phase 15)
	 * @param ttDays        days from J2000 (Jupiter's spots drift)
	 * @param marsLs        Mars's season (its polar caps)
	 * @param shadows       moon shadows on the face, as (x, y) offsets from the center in pixels; may be empty
	 */
	public record Params(Planet planet, int globePx, float sunX, float sunY, float phaseAngle, float poleX, float poleY,
		float ringTilt, float[] axes, float ttDays, float marsLs, float[] shadows) {}

	private PlanetPainter() {}

	/** Side of the square image for these parameters. */
	public static int size(Planet planet, int globePx) {
		return planet == Planet.SATURN ? (int) Math.ceil(globePx * SATURN_WIDTH) + 2 : globePx + 2;
	}

	/** How flattened the planet is (equator vs pole), for drawing: Jupiter 6.5%, Saturn 9.8% (others negligible). */
	static float flattening(Planet planet) {
		return planet == Planet.JUPITER ? 0.06487F : planet == Planet.SATURN ? 0.09796F : 0.0F;
	}

	/**
	 * The picture as ARGB pixels, row 0 at the bottom (v grows upward on the quad).
	 *
	 * @return {@code size × size} pixels
	 */
	public static int[] paint(Params p) {
		int size = size(p.planet(), p.globePx());
		int[] out = new int[size * size];
		float c = size / 2.0F;
		float radius = p.globePx() / 2.0F;
		// The pole on the image; if it points nearly at us, any "up" will do.
		float poleLength = (float) Math.hypot(p.poleX(), p.poleY());
		float upX = poleLength < 0.05F ? 0.0F : p.poleX() / poleLength;
		float upY = poleLength < 0.05F ? 1.0F : p.poleY() / poleLength;
		boolean saturn = p.planet() == Planet.SATURN;
		if (saturn) {
			rings(out, size, c, radius, upX, upY, p.ringTilt(), false, p.globePx());
		}
		// A flattened planet looks squashed along its pole by sqrt(1 − e²·cos²B), B = how far the pole tilts away.
		float f = flattening(p.planet());
		float e2 = 2 * f - f * f;
		float cosB2 = Math.min(1.0F, poleLength * poleLength);
		float squash = (float) Math.sqrt(1.0 - e2 * cosB2);
		float[] ax = p.axes();
		int tier = PlanetMaps.tier(p.globePx());
		double cosPhase = Math.cos(Math.toRadians(p.phaseAngle()));
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float nx = (x + 0.5F - c) / radius;
				float ny = (y + 0.5F - c) / radius;
				if (f > 0) {
					float across = nx * upY - ny * upX;
					float along = (nx * upX + ny * upY) / squash;
					nx = across * upY + along * upX;
					ny = -across * upX + along * upY;
				}
				float rr = nx * nx + ny * ny;
				if (rr > 1.0F) {
					continue;
				}
				// Lit side: along the Sun direction u, across it v; the terminator is an ellipse.
				float u = nx * p.sunX() + ny * p.sunY();
				float v = -nx * p.sunY() + ny * p.sunX();
				float w = (float) Math.sqrt(Math.max(0.0F, 1.0F - v * v));
				if (u < -w * cosPhase) {
					out[y * size + x] = 0xFF000000; // night side: blocks what's behind (Saturn's back ring)
					continue;
				}
				float nz = (float) Math.sqrt(1.0F - rr);
				// Where on the planet this pixel is: its surface axes seen in the image frame.
				double bx = nx * ax[0] + ny * ax[1] + nz * ax[2];
				double by = nx * ax[3] + ny * ax[4] + nz * ax[5];
				double bz = nx * ax[6] + ny * ax[7] + nz * ax[8];
				double lat = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, bz))));
				double lon = Math.toDegrees(Math.atan2(by, bx));
				int color = PlanetMaps.color(p.planet(), lat, lon, tier, p.ttDays(), p.marsLs());
				// The edge darkens in three flat steps (pixel art, no gradient).
				float limb = nz > 0.5F ? 1.0F : nz > 0.22F ? 0.86F : 0.72F;
				out[y * size + x] = shade(color, limb);
			}
		}
		if (saturn) {
			rings(out, size, c, radius, upX, upY, p.ringTilt(), true, p.globePx());
		}
		float[] shadows = p.shadows();
		for (int k = 0; k + 1 < shadows.length; k += 2) {
			int sx = Math.round(c + shadows[k] - 1.0F);
			int sy = Math.round(c + shadows[k + 1] - 1.0F);
			int dot = Math.max(1, Math.round(p.globePx() / 24.0F));
			for (int yy = sy; yy < sy + dot + 1; yy++) {
				for (int xx = sx; xx < sx + dot + 1; xx++) {
					if (xx >= 0 && yy >= 0 && xx < size && yy < size && (out[yy * size + xx] >>> 24) != 0) {
						out[yy * size + xx] = 0xFF000000;
					}
				}
			}
		}
		return out;
	}

	/**
	 * Saturn's rings (C, B, Cassini division, A) as an ellipse across the pole. The back half is drawn before the
	 * globe and the front half after, so the globe hides the back and the front crosses the globe.
	 */
	private static void rings(int[] out, int size, float c, float radius, float upX, float upY, float tilt, boolean front, int globePx) {
		float rx = radius * 2.27F;
		float ry = Math.max(0.5F, rx * (float) Math.abs(Math.sin(Math.toRadians(tilt))));
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float px = x + 0.5F - c;
				float py = y + 0.5F - c;
				float along = px * upY - py * upX; // across the pole: the rings' long axis
				float north = px * upX + py * upY; // along the pole
				float e = (float) Math.sqrt((along / rx) * (along / rx) + (north / ry) * (north / ry));
				if (e > 1.0F || e < 0.53F) {
					continue;
				}
				// We see the north face when the tilt is positive; then the far half of the ring lies north.
				boolean isFront = tilt >= 0 ? north < 0 : north > 0;
				if (isFront != front) {
					continue;
				}
				int color;
				if (e < 0.67F) {
					color = 0x6E6450; // faint C ring
				} else if (e < 0.845F) {
					color = 0xE2CE98; // bright B ring
				} else if (e < 0.875F) {
					continue;         // Cassini division
				} else if (globePx >= 80 && e > 0.968F && e < 0.978F) {
					continue;         // the Encke gap, close up (2.21 Saturn radii)
				} else {
					color = 0xC8B585; // A ring
				}
				if (ry < 1.2F) {
					color = 0xDCC690; // edge-on: one blended line
				}
				out[y * size + x] = 0xFF000000 | color;
			}
		}
	}

	private static int shade(int rgb, float k) {
		int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
		int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
		int b = Math.min(255, Math.round((rgb & 0xFF) * k));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}
}
