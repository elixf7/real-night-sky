package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * A pale green coma, a separate nucleus sparkle and a curved dust fan in flat brightness bands.
 * The fan starts anti-solar and bends back toward the orbit. Its width is angular, so the spyglass
 * magnifies it along with its length. See the Phase 17 mockups and research §11 for the reference.
 */
final class CometPainter {
	private static final int MAX_STEPS = 32;
	private static final int FAN_RGB = 0x9BC0A8;
	static final int MAX_QUADS = MAX_STEPS * 3 + 32 * 2 + 3;

	private CometPainter() {}

	record Drawn(int quads, double @Nullable [] tailWitness) {}

	static Drawn write(SpriteWriter writer, SmallBodies.View view, Mat3 toWorld, double[] center,
			double pixelsPerRadian, float resolutionScale, float brightness) {
		double length = Math.toRadians(view.tailLengthDeg());
		float coma = comaPixels(length, pixelsPerRadian, resolutionScale);
		Vector3d at = vector(center);
		Drawn tail = fan(writer, view, toWorld, at, length, pixelsPerRadian, resolutionScale, brightness);
		int quads = tail.quads();
		float x = (float) center[0], y = (float) center[1], z = (float) center[2];
		quads += writer.disc(x, y, z, coma, brightness * 0.24F, 0x79A998);
		quads += writer.disc(x, y, z, coma * 0.53F, brightness * 0.35F, 0xB3D7B6);
		writer.rectInPixels(x, y, z, 4 * resolutionScale, 4 * resolutionScale, 0, brightness, 0xE7F5DE);
		writer.rectInPixels(x, y, z, 2 * resolutionScale, 8 * resolutionScale, 0, brightness * 0.55F, 0xD3E6D0);
		writer.rectInPixels(x, y, z, 8 * resolutionScale, 2 * resolutionScale, 0, brightness * 0.55F, 0xD3E6D0);
		return new Drawn(quads + 3, tail.tailWitness());
	}

	static float comaPixels(double length, double pixelsPerRadian, float resolutionScale) {
		return (float) Math.max(12 * resolutionScale, Math.min(84 * resolutionScale, length * pixelsPerRadian * 0.095));
	}

	private static Drawn fan(SpriteWriter writer, SmallBodies.View view, Mat3 toWorld, Vector3d at, double length,
			double pixelsPerRadian, float resolutionScale, float brightness) {
		double texel = 3 * resolutionScale / pixelsPerRadian;
		if (length < 2 * texel) {
			return new Drawn(0, null);
		}
		double pa = Math.toRadians(view.tailPa());
		double[] d = view.direction();
		double ra = Math.atan2(d[1], d[0]);
		double sinDec = d[2], cosDec = Math.hypot(d[0], d[1]);
		Vector3d north = vector(toWorld.apply(-sinDec * Math.cos(ra), -sinDec * Math.sin(ra), cosDec));
		Vector3d east = vector(toWorld.apply(-Math.sin(ra), Math.cos(ra), 0));
		Vector3d along = new Vector3d(north).mul(Math.cos(pa)).fma(Math.sin(pa), east);
		Vector3d across = new Vector3d(east).mul(Math.cos(pa)).fma(-Math.sin(pa), north);
		double bend = Math.toRadians(Math.clamp(Math.IEEEremainder(view.trailPa() - view.tailPa(), 360), -24, 24));
		int steps = (int) Math.clamp(Math.ceil(length / (3 * texel)), 1, MAX_STEPS);
		int quads = 0;
		for (int i = 0; i < steps; i++) {
			double t0 = (double) i / steps, t1 = (double) (i + 1) / steps;
			double t = (t0 + t1) * 0.5;
			double width = fanHalfWidth(length, t, texel);
			float level = brightness * (t < 0.24 ? 0.37F : t < 0.55 ? 0.24F : t < 0.8 ? 0.14F : 0.07F);
			double[] edges = {-width, -width * 0.46, width * 0.46, width};
			Vector3d start = new Vector3d(at).fma(length * t0, along).fma(length * Math.tan(bend) * t0 * t0, across);
			Vector3d end = new Vector3d(at).fma(length * t1, along).fma(length * Math.tan(bend) * t1 * t1, across);
			int bands = width >= 4 * texel ? 3 : 1;
			for (int band = 0; band < bands; band++) {
				double lo = bands == 1 ? -width : edges[band];
				double hi = bands == 1 ? width : edges[band + 1];
				drawBand(writer, across, start, end, lo, hi, level * (band == 1 || bands == 1 ? 1 : 0.55F));
				quads++;
			}
		}
		double witness = 0.30;
		Vector3d sample = new Vector3d(at).fma(length * witness, along)
			.fma(length * Math.tan(bend) * witness * witness, across).normalize();
		return new Drawn(quads, new double[] {sample.x, sample.y, sample.z});
	}

	static double fanHalfWidth(double length, double t, double texel) {
		// Open out behind the nucleus, then taper near the end. Quantize to keep the silhouette stepped.
		double angular = length * (0.025 + 0.28 * t) * (1 - Math.pow(t, 5));
		return Math.max(texel, Math.round(angular / texel) * texel);
	}

	private static void drawBand(SpriteWriter writer, Vector3d across, Vector3d start, Vector3d end, double lo, double hi, float level) {
		StarSprite solid = StarSprite.SOLID;
		writer.skyQuad(point(start, across, lo), point(end, across, lo), point(end, across, hi), point(start, across, hi),
			solid.u0, solid.v0, solid.u1, solid.v1, level, FAN_RGB);
	}

	private static Vector3d vector(double[] a) {
		return new Vector3d(a[0], a[1], a[2]);
	}

	private static double[] point(Vector3d center, Vector3d across, double offset) {
		Vector3d p = new Vector3d(center).fma(offset, across).normalize();
		return new double[] {p.x, p.y, p.z};
	}
}
