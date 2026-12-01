package io.github.elixf7.realnightsky.render;

import org.joml.Vector3f;

/**
 * Debug-only sky content (shown in the SKYWATCH_DEBUG sky mode): orientation markers and a calibration block.
 *
 * Two groups, drawn with different transforms:
 * - WORLD group: fixed to the world (zenith and N/E/S/W markers). Minecraft axes: north = -Z, south = +Z,
 *   east = +X, west = -X, up = +Y.
 * - SKY group: fixed to the turning sky. Vanilla's star frame turns around local X (local -X = north);
 *   local -Y is overhead at midnight. Holds the poles, equator ring, sun/anti-sun markers, and the calibration
 *   block (magnitude ladder, color row, planet samples) next to the anti-sun point.
 */
final class TestPattern {
	private static final int WHITE = 0xFFFFFF;
	private static final int RED = 0xFF4040;
	private static final int GREEN = 0x40FF40;
	private static final int BLUE = 0x4080FF;
	private static final int YELLOW = 0xFFE040;
	private static final int CYAN = 0x40FFFF;
	private static final int MAGENTA = 0xFF40FF;
	private static final int ORANGE = 0xFF9020;
	private static final int GREY = 0x909090;

	private static final int EQUATOR_DOTS = 36;
	private static final int LADDER_STEPS = 9;
	private static final float HORIZON_ALTITUDE_DEG = 10.0F;

	/** Planet samples: color and magnitude (Venus, Jupiter, Mars, Saturn). */
	private static final int[] PLANET_COLORS = {0xFFFAEC, 0xFFF2DC, 0xFFB082, 0xF6E6BE};
	private static final float[] PLANET_MAGS = {-4.2F, -2.4F, 0.6F, 0.8F};

	static final int WORLD_QUADS = 5;
	static final int SKY_QUADS = skyQuads();

	private static int skyQuads() {
		int quads = 4 + EQUATOR_DOTS + PLANET_COLORS.length + StarStyle.CLASS_COLORS.length * StarStyle.quadsFor(0.0F);
		for (int i = 0; i < LADDER_STEPS; i++) {
			quads += StarStyle.quadsFor(-1.5F + i);
		}
		return quads;
	}

	private TestPattern() {}

	static void writeWorld(SpriteWriter w) {
		float alt = (float) Math.toRadians(HORIZON_ALTITUDE_DEG);
		float h = (float) Math.cos(alt);
		float y = (float) Math.sin(alt);
		w.quad(new Vector3f(0, 1, 0), StarSprite.MARKER, 1.0F, WHITE);   // zenith
		w.quad(new Vector3f(0, y, -h), StarSprite.MARKER, 1.0F, RED);    // north
		w.quad(new Vector3f(h, y, 0), StarSprite.MARKER, 1.0F, GREEN);   // east
		w.quad(new Vector3f(0, y, h), StarSprite.MARKER, 1.0F, BLUE);    // south
		w.quad(new Vector3f(-h, y, 0), StarSprite.MARKER, 1.0F, YELLOW); // west
	}

	static void writeSky(SpriteWriter w) {
		w.quad(new Vector3f(-1, 0, 0), StarSprite.MARKER, 1.0F, CYAN);   // north celestial pole
		w.quad(new Vector3f(1, 0, 0), StarSprite.MARKER, 1.0F, CYAN);    // south celestial pole
		w.quad(new Vector3f(0, 1, 0), StarSprite.MARKER, 1.0F, MAGENTA); // sun side
		w.quad(new Vector3f(0, -1, 0), StarSprite.MARKER, 1.0F, ORANGE); // anti-sun: overhead at midnight
		for (int i = 0; i < EQUATOR_DOTS; i++) {
			double a = 2 * Math.PI * i / EQUATOR_DOTS;
			w.quad(new Vector3f(0, (float) Math.cos(a), (float) Math.sin(a)), StarSprite.PLANET, 0.6F, GREY);
		}
		for (int i = 0; i < LADDER_STEPS; i++) {
			float magnitude = -1.5F + i;
			w.star(-0.32F + 0.08F * i, -1, -0.12F, magnitude, StarStyle.COLOR_F);
		}
		for (int i = 0; i < StarStyle.CLASS_COLORS.length; i++) {
			w.star(-0.20F + 0.08F * i, -1, 0.12F, 0.0F, StarStyle.CLASS_COLORS[i]);
		}
		for (int i = 0; i < PLANET_COLORS.length; i++) {
			w.quad(new Vector3f(-0.12F + 0.08F * i, -1, 0.24F), StarSprite.PLANET,
				StarStyle.intensityFor(PLANET_MAGS[i]), PLANET_COLORS[i]);
		}
	}
}
