package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Phase 16 accuracy check for the ~330 generated pictures: the painted glow's shape must match the catalog. From the
 * moments of the picture's footprint (its lit texels) we get its tilt and how round its outline is; the tilt must be within 10° of OpenNGC's
 * position angle (for clearly elongated objects) and the roundness close to minor/major. A picture drawn flipped,
 * turned or squashed fails here, whatever it looks like.
 */
class DeepSkyShapeTest {
	@Test
	void generatedPicturesMatchTheCatalogShape() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		List<String> failures = new ArrayList<>();
		int checked = 0;
		for (Entry e : catalog.entries.subList(117, catalog.entries.size())) {
			String painter = e.painter();
			boolean generated = painter.startsWith("galaxy:") || painter.startsWith("edge:") || painter.equals("elliptical")
				|| painter.startsWith("irregular:") || (painter.startsWith("emission:") && !painter.contains("hollow"));
			if (!generated || e.minor() <= 0) {
				continue;
			}
			// About 50 texels across: T2, where the main shape is fully drawn.
			float scale = e.major() / 50.0F;
			DeepSkyPainter.Picture p = DeepSkyPainter.paint(new DeepSkyPainter.Request(painter, e.major(), e.minor(), e.positionAngle(), scale,
				-1, 0, 0, 1, 1, false));
			double[] m = moments(p);
			if (m == null) {
				failures.add(e.id() + ": empty");
				continue;
			}
			checked++;
			double q = e.minor() / e.major();
			double measuredQ = Math.sqrt(m[1] / m[0]);
			double paDiff = Math.abs(((m[2] - e.positionAngle()) % 180 + 270) % 180 - 90);
			// Disks with a round bulge, and lumpy nebulae, read rounder than their outline: allow that, not the reverse.
			boolean roundOk = measuredQ > q * 0.75 - 0.05 && measuredQ < Math.max(q * 1.5 + 0.12, 0.5);
			boolean paOk = q > 0.7 || paDiff <= (painter.startsWith("irregular:") ? 15 : 10); // irregulars are ragged by nature
			if (!roundOk || !paOk) {
				failures.add(String.format("%s (%s): q %.2f vs %.2f, PA %.0f vs %.0f", e.id(), painter.split(":")[0], measuredQ, q, m[2],
					e.positionAngle()));
			}
		}
		System.out.println("shape check: " + checked + " pictures, " + failures.size() + " off");
		failures.forEach(System.out::println);
		assertTrue(checked > 180, "checked " + checked);
		assertTrue(failures.isEmpty(), failures.size() + " pictures don't match their catalog shape");
	}

	/** {major variance, minor variance, PA of the major axis (degrees, north through east)}, or null if blank. */
	static double[] moments(DeepSkyPainter.Picture p) {
		int n = p.size();
		double sw = 0, sx = 0, sy = 0;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double w = luminance(p.pixels()[j * n + i]);
				sw += w;
				sx += w * i;
				sy += w * j;
			}
		}
		if (sw <= 0) {
			return null;
		}
		double cx = sx / sw, cy = sy / sw, xx = 0, yy = 0, xy = 0;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double w = luminance(p.pixels()[j * n + i]);
				double dx = i - cx, dy = j - cy;
				xx += w * dx * dx;
				yy += w * dy * dy;
				xy += w * dx * dy;
			}
		}
		xx /= sw;
		yy /= sw;
		xy /= sw;
		double t = Math.sqrt((xx - yy) * (xx - yy) / 4 + xy * xy);
		double l1 = (xx + yy) / 2 + t, l2 = (xx + yy) / 2 - t;
		double ang = 0.5 * Math.atan2(2 * xy, xx - yy); // from +x (west on this upright picture), toward +y (north; row 0 is the bottom)
		// A direction (west, north) = (cos, sin); PA is measured from north through east: atan2(east, north).
		double pa = Math.toDegrees(Math.atan2(-Math.cos(ang), Math.sin(ang)));
		return new double[] {l1, Math.max(0, l2), (pa % 180 + 180) % 180};
	}

	/** The picture's footprint: every lit texel counts the same, so the outline is measured, not the arms or bar inside. */
	private static double luminance(int argb) {
		return (argb >>> 24) == 0 ? 0 : 1;
	}
}
