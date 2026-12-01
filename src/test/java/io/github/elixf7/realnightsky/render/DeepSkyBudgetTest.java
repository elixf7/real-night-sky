package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.io.IOException;
import org.junit.jupiter.api.Test;

/**
 * Phase 16 budgets with ~725 objects: the sparkle buffer, the painter thread for a busy view, and
 * the renderer's per-frame scan. Times are logged; the limits are generous so slow machines don't fail the build.
 */
class DeepSkyBudgetTest {
	/** A 10× spyglass view: 3 px texels at 1440p over a 7° field. */
	private static final float TEN_X = 0.876F;

	@Test
	void sparkleBufferStaysSmall() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		long sparkles = 0;
		for (Entry e : catalog.entries) {
			if (DeepSkyPainter.draws(e.painter())) {
				sparkles += DeepSkyPainter.maxSparkles(e.painter(), e.major(), e.minor(), e.positionAngle());
			}
		}
		long bytes = sparkles * 4 * 24; // 4 vertices of POSITION_TEX_COLOR (24 bytes)
		System.out.printf("sparkle capacity: %,d sparkles, %,d KB%n", sparkles, bytes / 1024);
		assertTrue(bytes < 32L * 1024 * 1024, "sparkle buffer " + bytes);
	}

	@Test
	void aBusyVirgoViewPaintsQuickly() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		double[] m87 = catalog.byId("m87").direction();
		double cos = Math.cos(Math.toRadians(7.5));
		DeepSkyPainter.paint(request(catalog.byId("m87"))); // warm up
		int count = 0;
		long start = System.nanoTime();
		for (Entry e : catalog.entries) {
			double[] d = e.direction();
			if (DeepSkyPainter.draws(e.painter()) && d[0] * m87[0] + d[1] * m87[1] + d[2] * m87[2] > cos) {
				DeepSkyPainter.paint(request(e));
				count++;
			}
		}
		double ms = (System.nanoTime() - start) / 1e6;
		System.out.printf("Virgo at 10x: %d pictures in %.0f ms%n", count, ms);
		assertTrue(count > 20, "Virgo pictures: " + count);
		assertTrue(ms < 5000, "Virgo paint " + ms + " ms");
	}

	@Test
	void theFrameScanIsCheap() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		float[] forward = {0.3F, 0.5F, 0.81F};
		double sum = 0;
		long start = System.nanoTime();
		int frames = 200;
		for (int f = 0; f < frames; f++) {
			for (Entry e : catalog.entries) {
				double[] d = e.direction();
				float radius = DeepSkyPainter.drawnRadiusArcmin(e.painter(), e.major(), e.minor(), e.positionAngle(), TEN_X);
				sum += d[0] * forward[0] + d[1] * forward[1] + d[2] * forward[2] + radius;
			}
		}
		double perFrame = (System.nanoTime() - start) / 1e6 / frames;
		System.out.printf("frame scan: %.3f ms (%d objects)%n", perFrame, catalog.entries.size());
		assertTrue(perFrame < 2.0 && sum != 0, "scan " + perFrame + " ms");
	}

	private static DeepSkyPainter.Request request(Entry e) {
		float s = DeepSkyPainter.fitScale(e.painter(), e.major(), e.minor(), e.positionAngle(), TEN_X);
		return new DeepSkyPainter.Request(e.painter(), e.major(), e.minor(), e.positionAngle(), s, -1, 0, 0, 1, 1, false);
	}
}
