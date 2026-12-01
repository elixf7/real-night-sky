package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Not a check: writes build/zoom/deep_sky_zoom_*.png, chosen objects at 10×, 25×, 40× and 80× at true in-game scale
 * (3 px texels at 1440p), cropped to the cell when bigger: how detail arrives as you zoom (Phase 14 art checks).
 */
class DeepSkyZoomSheets {
	private static final int CELL = 210;
	private static final float[] ZOOMS = {10, 25, 40, 80};
	private static final String[][] SHEETS = {
		{"m42", "m43", "m8", "m16", "m17", "m20", "carina_nebula"},
		{"m1", "m27", "m57", "m76", "m97", "m82", "m51"},
		{"m31", "m33", "m81", "m83", "m101", "m104", "m64"},
		{"m13", "m15", "m4", "m22", "omega_centauri", "tuc47", "m11"},
	};

	@Test
	void writeSheets() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		new File("build/zoom").mkdirs();
		for (int n = 0; n < SHEETS.length; n++) {
			String[] ids = SHEETS[n];
			BufferedImage img = new BufferedImage(ZOOMS.length * CELL + 110, 22 + ids.length * CELL, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = img.createGraphics();
			g.setColor(new Color(0x05060C));
			g.fillRect(0, 0, img.getWidth(), img.getHeight());
			g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
			g.setColor(new Color(0xC8C8D8));
			for (int z = 0; z < ZOOMS.length; z++) {
				g.drawString(String.format("%.0f×", ZOOMS[z]), 110 + z * CELL + CELL / 2 - 12, 16);
			}
			for (int k = 0; k < ids.length; k++) {
				DeepSkyCatalog.Entry e = catalog.byId(ids[k]);
				int y0 = 22 + k * CELL;
				g.setColor(new Color(0xC8C8D8));
				g.drawString(e.id().toUpperCase(), 6, y0 + 20);
				for (int z = 0; z < ZOOMS.length; z++) {
					PrototypeDraw.draw(img, e, e.painter(), ZOOMS[z], 110 + z * CELL, y0, CELL);
					g.setColor(new Color(0x24242E));
					g.drawRect(110 + z * CELL, y0, CELL - 1, CELL - 1);
				}
			}
			g.dispose();
			ImageIO.write(img, "png", new File("build/zoom/deep_sky_zoom_" + (n + 1) + ".png"));
		}
	}
}
