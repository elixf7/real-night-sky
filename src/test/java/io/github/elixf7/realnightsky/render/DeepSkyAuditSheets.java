package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Not a check: writes build/audit/deep_sky_*.png, every deep-sky picture with its sparkles, for the Phase 14 art audit.
 * Each cell shows the object at the zoom where it best fills the cell (3 px texels), north up,
 * east left, labeled with its id, painter, size and the zoom shown.
 */
class DeepSkyAuditSheets {
	private static final int CELL = 300;
	private static final int COLS = 6;
	private static final int PER_SHEET = 24;

	@Test
	void writeAuditSheets() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		List<DeepSkyCatalog.Entry> entries = catalog.entries.stream().filter(e -> DeepSkyPainter.draws(e.painter())).toList();
		new File("build/audit").mkdirs();
		for (int sheetIndex = 0; sheetIndex * PER_SHEET < entries.size(); sheetIndex++) {
			List<DeepSkyCatalog.Entry> part = entries.subList(sheetIndex * PER_SHEET, Math.min(entries.size(), (sheetIndex + 1) * PER_SHEET));
			int rows = (part.size() + COLS - 1) / COLS;
			BufferedImage sheet = new BufferedImage(COLS * CELL, rows * CELL, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = sheet.createGraphics();
			g.setColor(new Color(0x05060C));
			g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
			for (int k = 0; k < part.size(); k++) {
				draw(sheet, g, part.get(k), (k % COLS) * CELL, (k / COLS) * CELL);
			}
			g.dispose();
			ImageIO.write(sheet, "png", new File("build/audit/deep_sky_" + (sheetIndex + 1) + ".png"));
		}
	}

	private static void draw(BufferedImage sheet, Graphics2D g, DeepSkyCatalog.Entry e, int x0, int y0) {
		float radius = DeepSkyPainter.drawnRadiusArcmin(e.painter(), e.major(), e.minor(), e.positionAngle(), 1e-6F);
		// The zoom (10×–80×) at which the picture best fills the cell; 13.7 px per arcminute per 40× at 1440p.
		float pxPerArcminAt10 = 3.425F;
		float wantPx = (CELL - 30) / (2.0F * radius);
		float zoom = Math.max(10.0F, Math.min(80.0F, 10.0F * wantPx / pxPerArcminAt10));
		float pxPerArcmin = pxPerArcminAt10 * zoom / 10.0F;
		float scale = Math.max(3.0F / pxPerArcmin, 2 * radius / ((CELL - 30) / 3.0F - 4));
		DeepSkyPainter.Picture p = DeepSkyPainter.paint(new DeepSkyPainter.Request(e.painter(), e.major(), e.minor(), e.positionAngle(),
			scale, -1, 0, 0, 1, 1, false));
		int cx = x0 + CELL / 2, cy = y0 + CELL / 2 + 8;
		for (int j = 0; j < p.size(); j++) {
			for (int i = 0; i < p.size(); i++) {
				int argb = p.pixels()[j * p.size() + i];
				if ((argb >>> 24) == 0) {
					continue;
				}
				for (int dy = 0; dy < 3; dy++) {
					for (int dx = 0; dx < 3; dx++) {
						int x = cx + (i - p.size() / 2) * 3 + dx, y = cy - (j - p.size() / 2) * 3 - dy;
						if (x >= x0 && y >= y0 + 16 && x < x0 + CELL && y < y0 + CELL) {
							sheet.setRGB(x, y, argb & 0xFFFFFF);
						}
					}
				}
			}
		}
		// Sparkles as star squares (3 px, big ones 5 px), x west = right, y south = down.
		float[] s = DeepSkyPainter.sparkles(e.painter(), e.major(), e.minor(), e.positionAngle(), scale);
		float pxPerArcminDrawn = 3.0F / scale;
		for (int k = 0; k + 4 < s.length; k += 5) {
			int sx = Math.round(cx + s[k] * pxPerArcminDrawn), sy = Math.round(cy + s[k + 1] * pxPerArcminDrawn);
			int half = s[k + 2] > 0.5F ? 2 : 1;
			int rgb = (int) s[k + 3];
			float a = s[k + 4];
			int r = Math.round(((rgb >> 16) & 0xFF) * a), gg = Math.round(((rgb >> 8) & 0xFF) * a), b = Math.round((rgb & 0xFF) * a);
			for (int dy = -half; dy <= half; dy++) {
				for (int dx = -half; dx <= half; dx++) {
					int x = sx + dx, y = sy + dy;
					if (x >= x0 && y >= y0 + 16 && x < x0 + CELL && y < y0 + CELL) {
						sheet.setRGB(x, y, (r << 16) | (gg << 8) | b);
					}
				}
			}
		}
		g.setColor(new Color(0xC8C8D8));
		g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
		String family = e.painter().contains(":") ? e.painter().substring(0, e.painter().indexOf(':')) : e.painter();
		g.drawString(String.format("%s  %s  %.0f'x%.0f'  @%.0fx", e.id(), family, e.major(), e.minor(), zoom), x0 + 4, y0 + 12);
		g.setColor(new Color(0x30303C));
		g.drawRect(x0, y0, CELL - 1, CELL - 1);
	}
}
