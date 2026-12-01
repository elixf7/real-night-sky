package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Not a check: writes build/proto16/*.png, Phase 16 designs at 10×, 25×, 40× and 80× at true in-game scale, with the
 * real catalog stars (stars.bin and deep_stars.bin, to mag 10.5) drawn on top at their true positions. That's the
 * field-star check: a flipped, turned or wrong-sized picture shows at once against its stars.
 *
 * Rows can override the painter and shape, so prototypes can be compared before deep_sky.tsv carries them.
 */
class Phase16Sheets {
	private static final int CELL = 230;
	private static final float[] ZOOMS = {10, 25, 40, 80};

	/** id, painter (or null for the catalog's), major, minor, pa (NaN for the catalog's), label. */
	record Row(String id, String painter, float major, float minor, float pa, String label) {
		Row(String id, String painter, String label) {
			this(id, painter, Float.NaN, Float.NaN, Float.NaN, label);
		}
	}

	static final Row[] PROTOTYPES = {
		new Row("ic434", "ic434", "IC 434 + Horsehead (cutout)"),
		new Row("c34", "filament:seed=34,bow=0.21,ox=-4.1,oy=-3.75,threads=3", 63, 6, 343, "West Veil (filament)"),
		new Row("c49", "emission:seed=49,hollow=0.25,lanes=3", "Rosette (emission)"),
		new Row("c6", "planetary:shape=shells,halo=2.2", 0.45F, 0.35F, 10, "Cat's Eye (shells)"),
		new Row("c69", "planetary:shape=bipolar", 2.0F, 0.9F, 100, "Bug Nebula (bipolar)"),
		new Row("c55", "planetary:shape=ansae", 0.7F, 0.45F, 75, "Saturn Nebula (ansae)"),
		new Row("c23", "edge:bulge=0.25,lane=0.9,off=0.12,seed=23", "NGC 891 (edge-on lane)"),
		new Row("c57", "irregular:bar=1,barlen=0.6,knots=12,seed=57", 17.4F, 14, 10, "NGC 6822 (irregular)"),
	};

	/** Phase 16 hand-designed pictures, as in the catalog, in sheets of ten. */
	static final String[] SHOWPIECES = {"ic434", "c34", "c33", "c20", "ic5070", "c27", "c11", "c9", "c31", "c49",
		"ngc2024", "ngc1977", "ngc281", "ic1396", "ngc2359", "ngc6334", "ngc2174", "ngc2736", "ic443", "ngc1499",
		"ic1805", "ic1848", "c4", "c19", "c100", "c46", "c77", "c60", "c63", "c74",
		"c39", "c59", "c2", "c22", "c56", "c65", "c38", "c32", "c67", "c5"};

	@Test
	void writeShowpieces() throws IOException {
		for (int n = 0; n * 10 < SHOWPIECES.length; n++) {
			Row[] rows = new Row[Math.min(10, SHOWPIECES.length - n * 10)];
			for (int i = 0; i < rows.length; i++) {
				String id = SHOWPIECES[n * 10 + i];
				rows[i] = new Row(id, null, id);
			}
			write("showpieces_" + (n + 1), rows);
		}
	}

	@Test
	void writePrototypes() throws IOException {
		write("prototypes", PROTOTYPES);
	}

	/** Generated (not hand-designed) Phase 16 objects, grouped by family, at 25× with their real stars. */
	@Test
	void writeFamilySheets() throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		StarCatalog stars = StarCatalog.loadBundled();
		DeepStarCatalog deep = DeepStarCatalog.loadBundled();
		new File("build/proto16").mkdirs();
		String[] families = {"galaxy:", "edge:", "irregular:", "elliptical", "emission:color=blue", "emission:seed", "planetary:", "filament:", "king:"};
		int cols = 8, cell = 170;
		for (String family : families) {
			List<DeepSkyCatalog.Entry> list = catalog.entries.subList(117, catalog.entries.size()).stream()
				.filter(e -> e.painter().startsWith(family)).limit(32).toList();
			if (list.isEmpty()) {
				continue;
			}
			int rowsN = (list.size() + cols - 1) / cols;
			BufferedImage img = new BufferedImage(cols * cell, rowsN * (cell + 16), BufferedImage.TYPE_INT_RGB);
			Graphics2D g = img.createGraphics();
			g.setColor(new Color(0x05060C));
			g.fillRect(0, 0, img.getWidth(), img.getHeight());
			g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
			for (int i = 0; i < list.size(); i++) {
				DeepSkyCatalog.Entry e = list.get(i);
				int x0 = (i % cols) * cell, y0 = (i / cols) * (cell + 16);
				float zoom = e.major() > 20 ? 10 : e.major() > 6 ? 25 : 40;
				BufferedImage tile = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_RGB);
				PrototypeDraw.draw(tile, e, e.painter(), zoom, 0, 0, CELL);
				drawStars(tile, e, stars, deep, zoom, 0, 0);
				g.drawImage(tile.getSubimage((CELL - cell) / 2, (CELL - cell) / 2, cell, cell), x0, y0, null);
				g.setColor(new Color(0xB0B4C8));
				g.drawString(e.designation() + " " + Math.round(zoom) + "×", x0 + 3, y0 + cell + 12);
			}
			ImageIO.write(img, "png", new File("build/proto16/family_" + family.replace(":", "") + ".png"));
		}
	}

	static void write(String name, Row[] rows) throws IOException {
		DeepSkyCatalog catalog = DeepSkyCatalog.loadBundled();
		StarCatalog stars = StarCatalog.loadBundled();
		DeepStarCatalog deep = DeepStarCatalog.loadBundled();
		new File("build/proto16").mkdirs();
		int labelW = 150;
		BufferedImage img = new BufferedImage(labelW + ZOOMS.length * CELL, 22 + rows.length * CELL, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(new Color(0x05060C));
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
		g.setColor(new Color(0xC8C8D8));
		for (int z = 0; z < ZOOMS.length; z++) {
			g.drawString(String.format("%.0f×", ZOOMS[z]), labelW + z * CELL + CELL / 2 - 12, 16);
		}
		for (int r = 0; r < rows.length; r++) {
			Row row = rows[r];
			DeepSkyCatalog.Entry base = catalog.byId(row.id());
			DeepSkyCatalog.Entry e = new DeepSkyCatalog.Entry(base.id(), base.messier(), base.source(), base.type(), base.kind(), base.raDeg(),
				base.decDeg(), base.direction(), base.magnitude(), Float.isNaN(row.major()) ? base.major() : row.major(),
				Float.isNaN(row.minor()) ? base.minor() : row.minor(), Float.isNaN(row.pa()) ? base.positionAngle() : row.pa(),
				base.distanceLy(), base.constellation(), base.nakedEye(), row.painter() == null ? base.painter() : row.painter(),
				base.caldwell(), base.designation(), base.alsoKnownAs(), base.cardMagnitude(), base.redGlow());
			int y0 = 22 + r * CELL;
			g.setColor(new Color(0xC8C8D8));
			g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
			int line = 0;
			for (String part : wrap(row.label(), 20)) {
				g.drawString(part, 6, y0 + 20 + 15 * line++);
			}
			for (int z = 0; z < ZOOMS.length; z++) {
				int x0 = labelW + z * CELL;
				PrototypeDraw.draw(img, e, e.painter(), ZOOMS[z], x0, y0, CELL);
				drawStars(img, e, stars, deep, ZOOMS[z], x0, y0);
				g.setColor(new Color(0x1C1E2A));
				g.drawRect(x0, y0, CELL - 1, CELL - 1);
			}
		}
		ImageIO.write(img, "png", new File("build/proto16/" + name + ".png"));
	}

	/** Catalog stars around the object as the sky draws them: 1 texel (3 px), 2 texels for bright ones. */
	static void drawStars(BufferedImage img, DeepSkyCatalog.Entry e, StarCatalog stars, DeepStarCatalog deep, float zoom, int x0, int y0) {
		double ra = Math.toRadians(e.raDeg()), dec = Math.toRadians(e.decDeg());
		double[] d = e.direction();
		double[] east = {-Math.sin(ra), Math.cos(ra), 0};
		double[] north = {-Math.sin(dec) * Math.cos(ra), -Math.sin(dec) * Math.sin(ra), Math.cos(dec)};
		float pxPerArcmin = 3.425F * zoom / 10.0F;
		double reach = Math.toRadians(CELL / pxPerArcmin / 60.0);
		for (int set = 0; set < 2; set++) {
			int n = set == 0 ? stars.count : deep.count;
			for (int i = 0; i < n; i++) {
				float sx = set == 0 ? stars.x[i] : deep.x[i], sy = set == 0 ? stars.y[i] : deep.y[i], sz = set == 0 ? stars.z[i] : deep.z[i];
				double c = sx * d[0] + sy * d[1] + sz * d[2];
				if (c < Math.cos(reach)) {
					continue;
				}
				double xi = (sx * east[0] + sy * east[1] + sz * east[2]) / c, eta = (sx * north[0] + sy * north[1] + sz * north[2]) / c;
				int px = x0 + CELL / 2 + (int) Math.round(-xi * 3437.75 * pxPerArcmin), py = y0 + CELL / 2 + (int) Math.round(-eta * 3437.75 * pxPerArcmin);
				float mag = set == 0 ? stars.mag[i] : deep.mag[i];
				float a = Math.max(0.25F, Math.min(1.0F, (11.0F - mag) / 5.0F));
				int half = mag < 6.5F ? 3 : 1;
				for (int dy = -half; dy <= half; dy++) {
					for (int dx = -half; dx <= half; dx++) {
						int x = px + dx, y = py + dy;
						if (x >= x0 && y >= y0 && x < x0 + CELL && y < y0 + CELL) {
							int old = img.getRGB(x, y);
							int v = Math.round(255 * a);
							int rr = Math.min(255, ((old >> 16) & 0xFF) + v), gg = Math.min(255, ((old >> 8) & 0xFF) + v), bb = Math.min(255, (old & 0xFF) + v);
							img.setRGB(x, y, (rr << 16) | (gg << 8) | bb);
						}
					}
				}
			}
		}
	}

	private static List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() + word.length() + 1 > width && line.length() > 0) {
				out.add(line.toString());
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		out.add(line.toString());
		return out;
	}
}
