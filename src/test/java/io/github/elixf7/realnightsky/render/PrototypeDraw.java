package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import java.awt.image.BufferedImage;

/** Test helper: draws one deep-sky picture and its sparkles into a cell at a zoom, as the sky would (3 px texels). */
final class PrototypeDraw {
	private PrototypeDraw() {}

	static void draw(BufferedImage img, DeepSkyCatalog.Entry e, String painter, float zoom, int x0, int y0, int cell) {
		float pxPerArcmin = 3.425F * zoom / 10.0F;
		float scale = 3.0F / pxPerArcmin;
		int cellTexels = cell / 3;
		float radius = DeepSkyPainter.drawnRadiusArcmin(painter, e.major(), e.minor(), e.positionAngle(), scale);
		int whole = (int) Math.ceil(2.0F * radius / scale) + 4;
		DeepSkyPainter.Request request = whole <= cellTexels
			? new DeepSkyPainter.Request(painter, e.major(), e.minor(), e.positionAngle(), scale, -1, 0, 0, 1, 1, false)
			: new DeepSkyPainter.Request(painter, e.major(), e.minor(), e.positionAngle(), scale, -1, 0, 0, 1, 1, false, cellTexels, 0, 0);
		DeepSkyPainter.Picture p = DeepSkyPainter.paint(request);
		int cx = x0 + cell / 2, cy = y0 + cell / 2;
		for (int j = 0; j < p.size(); j++) {
			for (int i = 0; i < p.size(); i++) {
				int argb = p.pixels()[j * p.size() + i];
				if ((argb >>> 24) == 0) {
					continue;
				}
				for (int dy = 0; dy < 3; dy++) {
					for (int dx = 0; dx < 3; dx++) {
						int x = cx + (i - p.size() / 2) * 3 + dx, y = cy - (j - p.size() / 2) * 3 - dy;
						if (x >= x0 && y >= y0 && x < x0 + cell && y < y0 + cell) {
							img.setRGB(x, y, argb & 0xFFFFFF);
						}
					}
				}
			}
		}
		float[] s = DeepSkyPainter.sparkles(painter, e.major(), e.minor(), e.positionAngle(), scale);
		for (int k = 0; k + 4 < s.length; k += 5) {
			int sx = Math.round(cx + s[k] / scale * 3), sy = Math.round(cy + s[k + 1] / scale * 3);
			int rgb = (int) s[k + 3];
			float a = Math.min(1.0F, s[k + 4] * 0.85F);
			int half = s[k + 2] > 0.5F ? 2 : 1;
			for (int dy = -half; dy < half; dy++) {
				for (int dx = -half; dx < half; dx++) {
					int x = sx + dx, y = sy + dy;
					if (x >= x0 && y >= y0 && x < x0 + cell && y < y0 + cell) {
						int old = img.getRGB(x, y);
						int r = Math.min(255, ((old >> 16) & 0xFF) + Math.round(((rgb >> 16) & 0xFF) * a));
						int gg = Math.min(255, ((old >> 8) & 0xFF) + Math.round(((rgb >> 8) & 0xFF) * a));
						int b = Math.min(255, (old & 0xFF) + Math.round((rgb & 0xFF) * a));
						img.setRGB(x, y, (r << 16) | (gg << 8) | b);
					}
				}
			}
		}
	}
}
