package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shared look for Real Night Sky's cards (Phase 7): vanilla's item-tooltip box, Minecraft's own font, whole GUI pixels only
 * (no scaling), so text is always crisp. Colors follow vanilla's item rarity colors.
 */
final class CardDrawing {
	static final int LINE = 10;
	static final int NAMED = 0xFFFFFF55;      // yellow, like an uncommon item
	static final int PLAIN = 0xFFFFFFFF;
	static final int AQUA = 0xFF55FFFF;       // constellations (Phase 6's color)
	static final int GRAY = 0xFFAAAAAA;
	static final int HEADER = 0xFFFFD27F;
	static final int FACT = 0xFFE8DCB4;       // warm parchment
	static final int DIVIDER = 0xFF3A2A66;

	private CardDrawing() {}

	/** Card text → Minecraft text (arguments that are themselves card text are converted too). */
	static MutableComponent component(Text text) {
		if (text.key() == null) {
			return Component.literal(text.literal());
		}
		Object[] args = new Object[text.args().length];
		for (int k = 0; k < args.length; k++) {
			args[k] = text.args()[k] instanceof Text inner ? component(inner) : text.args()[k];
		}
		return Component.translatable(text.key(), args);
	}

	/** The tooltip box around a content area (the box itself reaches ~4 px past it). */
	static void box(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, height, null);
	}

	static void icon(GuiGraphicsExtractor graphics, String sprite, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RealNightSkyClient.id("object/" + sprite), x, y, 16, 16);
	}

	static void divider(GuiGraphicsExtractor graphics, int x, int y, int width) {
		graphics.fill(x, y, x + width, y + 1, DIVIDER);
	}

	/** Word-wrapped lines of a text at a width. */
	static List<FormattedCharSequence> wrap(Font font, Component text, int width) {
		return font.split(text, width);
	}

	/** Draws wrapped lines; returns the y below them. */
	static int lines(GuiGraphicsExtractor graphics, Font font, List<FormattedCharSequence> lines, int x, int y, int color) {
		for (FormattedCharSequence line : lines) {
			graphics.text(font, line, x, y, color, true);
			y += LINE;
		}
		return y;
	}
}
