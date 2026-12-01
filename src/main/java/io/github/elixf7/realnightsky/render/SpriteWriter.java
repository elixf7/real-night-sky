package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Vector3f;

/**
 * Writes star shapes onto the sky sphere.
 *
 * Plain idea: a star is one or more solid rectangles facing the viewer. Their edges come from the geometry itself
 * (every pixel samples the same solid white texel), so they stay sharp under any filtering; only the shader pack's
 * anti-aliasing touches them. Sizes are in screen pixels at 1440p, scaled for other resolutions.
 */
final class SpriteWriter {
	/** Distance of the sky sphere, same as vanilla stars. */
	static final float RADIUS = 100.0F;
	/** No shape is drawn smaller than this many pixels across, so it always covers a pixel center. */
	private static final float MIN_PIXELS = 1.5F;

	/** Where vertices go: Minecraft's BufferBuilder on the render thread, or a plain buffer when built off-thread. */
	interface VertexSink {
		void vertex(float x, float y, float z, float u, float v, int argb);

		static VertexSink of(BufferBuilder builder) {
			return (x, y, z, u, v, argb) -> builder.addVertex(x, y, z).setUv(u, v).setColor(argb);
		}
	}

	private final VertexSink builder;
	private final boolean sqrtColors;
	private final float unitsPerPixel;
	private final float sizeScale;
	/** "Up" in the frame the shapes are given in, when they should fade toward the horizon; see {@link #fadeTowardHorizon}. */
	private boolean horizonFade;
	private float upX, upY, upZ;

	/**
	 * @param sqrtColors    pre-compensate for packs that square the color (Complementary's custom-sky path)
	 * @param unitsPerPixel world units per screen pixel at {@link #RADIUS}
	 * @param sizeScale     screen pixels per design pixel (framebuffer height / 1440)
	 */
	SpriteWriter(BufferBuilder builder, boolean sqrtColors, float unitsPerPixel, float sizeScale) {
		this(VertexSink.of(builder), sqrtColors, unitsPerPixel, sizeScale);
	}

	SpriteWriter(VertexSink builder, boolean sqrtColors, float unitsPerPixel, float sizeScale) {
		this.builder = builder;
		this.sqrtColors = sqrtColors;
		this.unitsPerPixel = unitsPerPixel;
		this.sizeScale = sizeScale;
	}

	/**
	 * From here on, stars, rectangles and sprites dim toward the horizon ({@link StarVisibility#extinction}), for
	 * environments that don't fade the sky themselves (the Vanilla look, Phase 11). A disc or a line fades as a whole,
	 * by its center. Picture cells ({@link #skyQuad}) are not affected.
	 *
	 * @param upX "up" as a unit vector in the same frame as the directions passed to this writer
	 */
	SpriteWriter fadeTowardHorizon(float upX, float upY, float upZ) {
		this.horizonFade = true;
		this.upX = upX;
		this.upY = upY;
		this.upZ = upZ;
		return this;
	}

	/**
	 * A star: a solid square, or for major stars a square core plus two crossing bars. Writes
	 * {@link StarStyle#quadsFor} quads.
	 *
	 * @param angle    the star's own rotation (radians), so shapes don't all line up
	 * @param barScale stretch of the cross bars this frame (glint animation); 1 = normal
	 */
	void star(float dx, float dy, float dz, float magnitude, int rgb, float intensity, float angle, float barScale) {
		float side = StarStyle.squarePixels(magnitude);
		rect(dx, dy, dz, side, side, angle, intensity, rgb);
		if (StarStyle.isMajor(magnitude)) {
			float bar = StarStyle.barPixels(magnitude) * barScale;
			rect(dx, dy, dz, bar, StarStyle.BAR_PIXELS, angle, intensity, rgb);
			rect(dx, dy, dz, StarStyle.BAR_PIXELS, bar, angle, intensity, rgb);
		}
	}

	/**
	 * A round, steady disc (planets and moons, Phase 8): rows of solid rectangles that trace a circle, aligned with
	 * the screen (Minecraft's camera never rolls), so no star shape looks like it. Rows are 1 screen pixel tall up to
	 * 32 px across, then thicker so a big disc stays a handful of quads.
	 *
	 * @param diameterPx diameter in screen pixels
	 * @return quads written
	 */
	int disc(float dx, float dy, float dz, float diameterPx, float intensity, int rgb) {
		Vector3f n = new Vector3f(dx, dy, dz).normalize();
		int color = color(rgb, intensity * horizonFactor(n));
		int rows = Math.max(1, Math.min(32, Math.round(diameterPx)));
		float rowPx = diameterPx / rows;
		float radius = diameterPx / 2.0F;
		Vector3f center = new Vector3f(n).mul(RADIUS);
		Vector3f helper = Math.abs(n.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		Vector3f a = new Vector3f(n).cross(helper).normalize();
		Vector3f b = new Vector3f(a).cross(n).normalize();
		StarSprite solid = StarSprite.SOLID;
		int quads = 0;
		for (int r = 0; r < rows; r++) {
			float y0 = -radius + r * rowPx;
			float yMid = y0 + rowPx / 2.0F;
			float half = (float) Math.sqrt(Math.max(0.0F, radius * radius - yMid * yMid));
			half = Math.round(half * 2.0F) / 2.0F; // whole pixels across, so the edge is a clean staircase
			if (half <= 0.0F) {
				continue;
			}
			Vector3f rowCenter = new Vector3f(b).mul((yMid) * unitsPerPixel).add(center);
			Vector3f u = new Vector3f(a).mul(half * unitsPerPixel);
			Vector3f v = new Vector3f(b).mul(rowPx / 2.0F * unitsPerPixel);
			vertex(rowCenter, u, v, -1, -1, solid.u0, solid.v0, color);
			vertex(rowCenter, u, v, 1, -1, solid.u1, solid.v0, color);
			vertex(rowCenter, u, v, 1, 1, solid.u1, solid.v1, color);
			vertex(rowCenter, u, v, -1, 1, solid.u0, solid.v1, color);
			quads++;
		}
		return quads;
	}

	/**
	 * A whole texture on one screen-aligned quad (a planet's spyglass picture), {@code widthPx} × {@code heightPx}
	 * screen pixels. Texture u runs along the quad's horizontal axis, v upward.
	 */
	void image(float dx, float dy, float dz, float widthPx, float heightPx, float intensity, int rgb) {
		write(dx, dy, dz, widthPx, heightPx, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, intensity, rgb);
	}

	/** The quad axes used for a direction: [0] = screen-right, [1] = screen-up (unit vectors in the given frame). */
	static Vector3f[] screenAxes(float dx, float dy, float dz) {
		Vector3f n = new Vector3f(dx, dy, dz).normalize();
		Vector3f helper = Math.abs(n.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		Vector3f a = new Vector3f(n).cross(helper).normalize();
		Vector3f b = new Vector3f(a).cross(n).normalize();
		return new Vector3f[] {a, b};
	}

	/** A star with default intensity and no rotation or animation (calibration block). */
	void star(float dx, float dy, float dz, float magnitude, int rgb) {
		star(dx, dy, dz, magnitude, rgb, StarStyle.intensityFor(magnitude), 0.0F, 1.0F);
	}

	/** A pixel-art sprite from the sheet (debug markers, planet samples), {@code sprite.pixels} pixels wide. */
	void quad(Vector3f dir, StarSprite sprite, float intensity, int rgb) {
		float size = sprite.pixels * Math.max(1.0F, Math.round(sizeScale));
		write(dir.x, dir.y, dir.z, size, size, 0.0F, sprite.u0, sprite.v0, sprite.u1, sprite.v1, intensity, rgb);
	}

	/** A solid rectangle, {@code widthPx} x {@code heightPx} design pixels, turned by {@code angle} in its plane. */
	void rect(float dx, float dy, float dz, float widthPx, float heightPx, float angle, float intensity, int rgb) {
		rectInPixels(dx, dy, dz, widthPx * sizeScale, heightPx * sizeScale, angle, intensity, rgb);
	}

	/** A solid rectangle sized in framebuffer pixels. */
	void rectInPixels(float dx, float dy, float dz, float widthPx, float heightPx, float angle, float intensity, int rgb) {
		StarSprite solid = StarSprite.SOLID;
		write(dx, dy, dz, widthPx, heightPx, angle, solid.u0, solid.v0, solid.u1, solid.v1, intensity, rgb);
	}

	/**
	 * A thin line between two sky directions (one quad): a constellation segment.
	 *
	 * Plain idea: the camera sits at the center of the sky sphere, so a straight line between two points on the
	 * sphere looks exactly like the great-circle arc between them. The quad's sides are pushed apart along the
	 * circle's normal (a × b), which is square to the view everywhere along the line. Each end stops
	 * {@code gapA}/{@code gapB} design pixels short of its star.
	 *
	 * @param progress how much of the line to draw (0..1), for the draw-in animation
	 * @param fromB    grow from the B end instead of A
	 * @return false (nothing written) if the line is too short to survive its gaps or isn't drawn yet
	 */
	boolean line(float ax, float ay, float az, float bx, float by, float bz, float widthPx, float gapAPx, float gapBPx,
			float progress, boolean fromB, float intensity, int rgb) {
		Vector3f a = new Vector3f(ax, ay, az).normalize().mul(RADIUS);
		Vector3f b = new Vector3f(bx, by, bz).normalize().mul(RADIUS);
		Vector3f n = new Vector3f(a).cross(b);
		Vector3f along = new Vector3f(b).sub(a);
		float length = along.length();
		float gapA = gapAPx * sizeScale * unitsPerPixel;
		float gapB = gapBPx * sizeScale * unitsPerPixel;
		if (progress <= 0.0F || n.lengthSquared() < 1e-6F || gapA + gapB >= length) {
			return false;
		}
		int color = color(rgb, intensity * horizonFactor(new Vector3f(a).add(b).normalize()));
		along.div(length);
		n.normalize().mul(0.5F * Math.max(widthPx * sizeScale, 1.0F) * unitsPerPixel);
		Vector3f start = new Vector3f(along).mul(gapA).add(a);
		Vector3f end = new Vector3f(along).mul(-gapB).add(b);
		if (progress < 1.0F) {
			if (fromB) {
				start.sub(end).mul(progress).add(end);
			} else {
				end.sub(start).mul(progress).add(start);
			}
		}
		Vector3f zero = new Vector3f();
		StarSprite solid = StarSprite.SOLID;
		vertex(start, n, zero, -1, 0, solid.u0, solid.v0, color);
		vertex(end, n, zero, -1, 0, solid.u1, solid.v0, color);
		vertex(end, n, zero, 1, 0, solid.u1, solid.v1, color);
		vertex(start, n, zero, 1, 0, solid.u0, solid.v1, color);
		return true;
	}

	/**
	 * One cell of a picture laid on the sky (constellation art): four corners given as unit vectors in the order
	 * (u0,v0), (u1,v0), (u1,v1), (u0,v1), with matching texture coordinates.
	 */
	void skyQuad(double[] p00, double[] p10, double[] p11, double[] p01, float u0, float v0, float u1, float v1,
			float intensity, int rgb) {
		int color = color(rgb, intensity);
		corner(p00, u0, v0, color);
		corner(p10, u1, v0, color);
		corner(p11, u1, v1, color);
		corner(p01, u0, v1, color);
	}

	private void corner(double[] p, float u, float v, int color) {
		builder.vertex((float) p[0] * RADIUS, (float) p[1] * RADIUS, (float) p[2] * RADIUS, u, v, color);
	}

	/** 1, or with {@link #fadeTowardHorizon} on, how much light gets through the air in this (unit) direction. */
	private float horizonFactor(Vector3f n) {
		return horizonFade ? StarVisibility.extinction(n.x * upX + n.y * upY + n.z * upZ) : 1.0F;
	}

	/** Vertex color for a base color and intensity, √-compensated if needed. */
	private int color(int rgb, float intensity) {
		int lit = scaleRgb(rgb, intensity);
		return StarStyle.argb(sqrtColors ? sqrtRgb(lit) : lit, 1.0F);
	}

	private void write(float dx, float dy, float dz, float widthPx, float heightPx, float angle,
		float tu0, float tv0, float tu1, float tv1, float intensity, int rgb) {
		// Brightness goes into the RGB, not the alpha: Complementary's custom-sky program multiplies by the vertex
		// color's rgb only and ignores its alpha (gbuffers_skytextured: color.rgb *= glColor.rgb).
		Vector3f n = new Vector3f(dx, dy, dz).normalize();
		int color = color(rgb, intensity * horizonFactor(n));
		float hw = 0.5F * Math.max(widthPx, MIN_PIXELS) * unitsPerPixel;
		float hh = 0.5F * Math.max(heightPx, MIN_PIXELS) * unitsPerPixel;
		Vector3f center = new Vector3f(n).mul(RADIUS);
		Vector3f helper = Math.abs(n.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		Vector3f a = new Vector3f(n).cross(helper).normalize();
		Vector3f b = new Vector3f(a).cross(n).normalize();
		float c = (float) Math.cos(angle);
		float s = (float) Math.sin(angle);
		Vector3f u = new Vector3f(a).mul(c).add(new Vector3f(b).mul(s)).mul(hw);
		Vector3f v = new Vector3f(b).mul(c).sub(new Vector3f(a).mul(s)).mul(hh);
		vertex(center, u, v, -1, -1, tu0, tv0, color);
		vertex(center, u, v, 1, -1, tu1, tv0, color);
		vertex(center, u, v, 1, 1, tu1, tv1, color);
		vertex(center, u, v, -1, 1, tu0, tv1, color);
	}

	private void vertex(Vector3f c, Vector3f u, Vector3f v, int su, int sv, float tu, float tv, int color) {
		builder.vertex(c.x + su * u.x + sv * v.x, c.y + su * u.y + sv * v.y, c.z + su * u.z + sv * v.z, tu, tv, color);
	}

	private static int scaleRgb(int rgb, float k) {
		int r = Math.round(Math.min(255, ((rgb >> 16) & 0xFF) * k));
		int g = Math.round(Math.min(255, ((rgb >> 8) & 0xFF) * k));
		int b = Math.round(Math.min(255, (rgb & 0xFF) * k));
		return (r << 16) | (g << 8) | b;
	}

	private static int sqrtRgb(int rgb) {
		int r = sqrtChannel((rgb >> 16) & 0xFF);
		int g = sqrtChannel((rgb >> 8) & 0xFF);
		int b = sqrtChannel(rgb & 0xFF);
		return (r << 16) | (g << 8) | b;
	}

	private static int sqrtChannel(int c) {
		return Math.round((float) Math.sqrt(c / 255.0) * 255.0F);
	}
}
