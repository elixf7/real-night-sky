package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CometPainterTest {
	private static final double TAIL = Math.toRadians(2);
	private static final double[] CENTER = {1, 0, 0};

	@Test
	void fanGetsWiderOnScreenUnderHigherMagnification() {
		double wide = screenHalfWidth(5_000);
		double close = screenHalfWidth(40_000);
		assertTrue(close > wide * 5, "the higher zoom should resolve the fan laterally");
		assertTrue(CometPainter.comaPixels(TAIL, 40_000, 1) > CometPainter.comaPixels(TAIL, 5_000, 1));
	}

	private static double screenHalfWidth(double scale) {
		return CometPainter.fanHalfWidth(TAIL, 0.35, 3 / scale) * scale;
	}

	@Test
	void fanStartsAntiSolarAndBendsTowardTheTrail() {
		List<float[]> vertices = new ArrayList<>();
		double scale = 40_000;
		SpriteWriter writer = new SpriteWriter((x, y, z, u, v, color) -> vertices.add(new float[]{x, y, z}), false,
			(float) (SpriteWriter.RADIUS / scale), 1);
		SmallBodies.View view = new SmallBodies.View(SmallBody.ENCKE, CENTER, 1, 1, 0, 8.8, 0, 0, 0, 0, 2, 12);
		var drawn = CometPainter.write(writer, view, Mat3.identity(), CENTER, scale, 1, 1);
		int quads = drawn.quads();
		assertNotNull(drawn.tailWitness());
		assertTrue(drawn.tailWitness()[2] > 0);
		assertEquals(quads * 4, vertices.size());
		assertTrue(quads <= CometPainter.MAX_QUADS);
		assertTrue(vertices.stream().allMatch(p -> Float.isFinite(p[0]) && Float.isFinite(p[1]) && Float.isFinite(p[2])));
		assertTrue(vertices.get(1)[2] > 0, "with PA zero the fan leaves toward north");
		float[] farEnd = vertices.stream().max(java.util.Comparator.comparingDouble(p -> p[2])).orElseThrow();
		assertTrue(farEnd[1] > 0, "the far end bends east toward the dust trail");
	}

	@Test
	void anUnresolvedTailCannotCountAsDrawn() {
		var view = new SmallBodies.View(SmallBody.ENCKE, CENTER, 1, 1, 0, 8, 0, 0, 0, 0, 0.001, 0);
		var writer = new SpriteWriter((x, y, z, u, v, color) -> {}, false, 1, 1);
		assertNull(CometPainter.write(writer, view, Mat3.identity(), CENTER, 5_000, 1, 1).tailWitness());
	}
}
