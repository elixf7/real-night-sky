package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.github.elixf7.realnightsky.data.DarkNebulaCatalog;
import io.github.elixf7.realnightsky.data.DarkNebulaCatalog.Outline;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The dotted edge of a dark nebula (Phase 16, option "A", 2026-11-27): it fades in while the crosshair is inside
 * the cloud (through the spyglass, or just holding it for the naked-eye ones: the Coalsack, the Pipe, the Great Rift)
 * or while the cloud is selected, and fades out when you look away. Drawn with the constellation lines, in their
 * muted blue-grey, as short dashes of fixed screen size.
 *
 * Plain idea: a dark nebula is a hole in the Milky Way, so there's nothing to draw except where its edge is. The
 * outline only shows when you're looking at it, so the sky stays clean.
 */
public final class DarkNebulaOutlines {
	/** Dashes: this many pixels long with this gap (1440p), about 1.5 px wide like the constellation lines. */
	static final float DASH_PIXELS = 6.0F, GAP_PIXELS = 6.0F;
	static final int RGB = 0x96AADC;
	static final float INTENSITY = 0.42F;
	/** Fade in/out speed (per second). */
	private static final float FADE_RATE = 3.0F;
	/** The most dashes one frame draws (the Great Rift at high zoom would ask for thousands; only the ones in view count). */
	public static final int MAX_QUADS = 1600;

	private static @Nullable Outline active;
	private static float fade;
	private static long lastNanos;

	private DarkNebulaOutlines() {}

	/**
	 * Which outline to show this frame and how strongly.
	 *
	 * @param lookCatalog the crosshair direction in catalog coordinates
	 * @param wanted      the outline that should show (the selected cloud, else the one under the crosshair), or null
	 */
	public static void update(@Nullable Outline wanted) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0 : Math.min(0.1F, (now - lastNanos) / 1e9F);
		lastNanos = now;
		if (wanted != null && wanted != active) {
			if (fade <= 0.05F || active == null) {
				active = wanted;
			} else {
				fade = Math.max(0, fade - dt * FADE_RATE * 2); // fade the old one out first
				return;
			}
		}
		fade = Math.max(0, Math.min(1, fade + (wanted != null ? dt : -dt) * FADE_RATE));
		if (fade <= 0) {
			active = null;
		}
	}

	/** The cloud whose outline is showing (or fading), for picking. */
	public static @Nullable Outline active() {
		return active;
	}

	/**
	 * Writes this frame's dashes (catalog-frame directions; the line pass turns them with the sky).
	 *
	 * @param forwardCatalog the camera direction in catalog coordinates, to skip dashes out of view
	 * @return quads written
	 */
	static int write(BufferBuilder builder, boolean sqrtColors, float unitsPerPixel, float sizeScale, double[] forwardCatalog, double viewRadians) {
		Outline o = active;
		if (o == null || fade <= 0.001F) {
			return 0;
		}
		SpriteWriter w = HorizonFade.catalog(new SpriteWriter(builder, sqrtColors, unitsPerPixel, sizeScale));
		double radiansPerPixel = unitsPerPixel / SpriteWriter.RADIUS;
		double dash = DASH_PIXELS * radiansPerPixel, period = (DASH_PIXELS + GAP_PIXELS) * radiansPerPixel;
		double cosView = Math.cos(Math.min(Math.PI, viewRadians * 1.2));
		int quads = 0;
		double walked = 0;
		double[][] pts = o.points();
		for (int i = 0; i < pts.length && quads < MAX_QUADS; i++) {
			double[] a = pts[i], b = pts[(i + 1) % pts.length];
			double length = Math.acos(Math.max(-1, Math.min(1, a[0] * b[0] + a[1] * b[1] + a[2] * b[2])));
			if (length <= 0) {
				continue;
			}
			// Skip edges wholly out of view (both ends and the middle behind the view cone).
			double[] mid = slerp(a, b, 0.5);
			if (dot(a, forwardCatalog) < cosView && dot(b, forwardCatalog) < cosView && dot(mid, forwardCatalog) < cosView - length) {
				walked += length;
				continue;
			}
			double start = (period - walked % period) % period - period;
			for (double t = start; t < length && quads < MAX_QUADS; t += period) {
				double t0 = Math.max(0, t), t1 = Math.min(length, t + dash);
				if (t1 <= t0) {
					continue;
				}
				double[] p = slerp(a, b, t0 / length), q = slerp(a, b, t1 / length);
				if (dot(p, forwardCatalog) < cosView) {
					continue;
				}
				if (w.line((float) p[0], (float) p[1], (float) p[2], (float) q[0], (float) q[1], (float) q[2], ConstellationMesh.LINE_PIXELS, 0, 0,
					1.0F, false, INTENSITY * fade, RGB)) {
					quads++;
				}
			}
			walked += length;
		}
		return quads;
	}

	private static double[] slerp(double[] a, double[] b, double t) {
		double[] p = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
		double len = Math.sqrt(dot(p, p));
		return new double[] {p[0] / len, p[1] / len, p[2] / len};
	}

	private static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	/** The cloud under a direction (catalog frame), or null. */
	public static @Nullable Outline under(@Nullable DarkNebulaCatalog catalog, double[] direction) {
		return catalog == null ? null : catalog.containing(direction);
	}

	/** Camera forward (world) into catalog coordinates. */
	static double[] toCatalog(io.github.elixf7.realnightsky.astro.Mat3 equatorialToWorld, Vector3fc forward) {
		return equatorialToWorld.transpose().apply(forward.x(), forward.y(), forward.z());
	}
}
