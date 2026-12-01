package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.SkyText;
import io.github.elixf7.realnightsky.config.ScopeReadout;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Clear spyglass lens with a nine-slice copper body and small readout chips (date, latitude, zoom; see ScopeReadout). */
public final class ScopeOverlay {
	private static final Identifier FRAME = RealNightSkyClient.id("scope/frame");
	private static final int BLACK = 0xFF000000;
	private static final float FRAME_FIT = 0.84F;
	private static final int RIM = 6;
	private static final int CORNER = 8;

	private static float scale = 1.125F;

	private ScopeOverlay() {}

	/** The same eased aperture used by either scope style. */
	public static void rememberScale(float current) {
		scale = current;
	}

	static int aperture(int width, int height) {
		return Mth.floor(Math.min(width, height) * scale * (RealNightSkyConfig.get().observatoryScope ? FRAME_FIT : 1));
	}

	static boolean contains(int width, int height, float x, float y, int padding) {
		int side = aperture(width, height);
		int rim = RealNightSkyConfig.get().observatoryScope ? RIM : 0;
		if (x < padding || y < padding || x > width - padding || y > height - padding) {
			return false;
		}
		double half = side / 2.0;
		double dx = Math.abs(x - ((width - side) / 2 + half));
		double dy = Math.abs(y - ((height - side) / 2 + half));
		double reach = half - rim - padding;
		if (dx > reach || dy > reach) {
			return false;
		}
		if (rim == 0 || side < 32) {
			return true;
		}
		double corner = Math.max(0, CORNER - padding);
		double cx = Math.max(0, dx - (reach - corner));
		double cy = Math.max(0, dy - (reach - corner));
		return cx * cx + cy * cy <= corner * corner;
	}

	public static void extract(GuiGraphicsExtractor graphics, Font font) {
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		int size = aperture(screenWidth, screenHeight);
		int left = (screenWidth - size) / 2;
		int top = (screenHeight - size) / 2;
		int right = left + size;
		int bottom = top + size;
		graphics.fill(RenderPipelines.GUI, 0, bottom, screenWidth, screenHeight, BLACK);
		graphics.fill(RenderPipelines.GUI, 0, 0, screenWidth, top, BLACK);
		graphics.fill(RenderPipelines.GUI, 0, top, left, bottom, BLACK);
		graphics.fill(RenderPipelines.GUI, right, top, screenWidth, bottom, BLACK);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, FRAME, left, top, size, size);
		if (size < 48) {
			return;
		}
		int midX = (left + right) / 2, midY = (top + bottom) / 2;
		int copper = 0xFFC68859;
		graphics.fill(midX - 1, top + 2, midX + 2, top + 6, copper);
		graphics.fill(left + 2, midY - 1, left + 6, midY + 2, copper);
		graphics.fill(right - 6, midY - 1, right - 2, midY + 2, copper);
		ScopeReadout readout = RealNightSkyConfig.get().scopeReadout;
		if (readout == ScopeReadout.NONE) {
			return;
		}
		String zoom = Math.round(SkySpriteRenderer.zoom()) + "×";
		int zoomLeft = right - 12 - chipWidth(font, zoom);
		chip(graphics, font, zoom, zoomLeft, top + 8);
		SkyModel.Sky sky = SkyModel.last();
		if (readout != ScopeReadout.ALL || sky == null) {
			return;
		}
		// Date and latitude, top left, in the zoom chip's style (replaces the old observatory HUD and its middle-click).
		String date = DATE.format(AstroTime.dateTime(sky.julianDay()));
		String latitude = SkyText.latitude(Math.toDegrees(sky.latitude()));
		int x = left + 12;
		if (x + chipWidth(font, date) + 4 + chipWidth(font, latitude) + 4 > zoomLeft) {
			return; // a very small window: the zoom chip wins
		}
		chip(graphics, font, date, x, top + 8);
		chip(graphics, font, latitude, x + chipWidth(font, date) + 4, top + 8);
	}

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	private static int chipWidth(Font font, String text) {
		return font.width(text) + 8;
	}

	private static void chip(GuiGraphicsExtractor graphics, Font font, String text, int x, int y) {
		graphics.fill(x, y, x + chipWidth(font, text), y + 12, 0xCF141A20);
		graphics.text(font, text, x + 4, y + 2, 0xFFE4B788, false);
	}
}
