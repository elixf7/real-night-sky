package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.ConstellationFacts;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.io.IOException;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The constellation card (Phase 7): double-click a constellation while holding the spyglass (not looking through
 * it) to read its story and astronomy facts. Any later click, raising the spyglass to your eye, or putting it away
 * closes it ({@link Constellations} keeps the open/closed state).
 *
 * Plain idea: vanilla's tooltip box on the left of the screen, with the constellation's name and nickname, a short
 * story (myth or history, our own words), and a few facts worked out from the star catalog.
 */
public final class ConstellationCard {
	private static final int WIDTH = 170;
	private static final int EDGE = 12;

	private static @Nullable ConstellationFacts table;
	private static boolean tableFailed;
	/** Facts for the open card, computed once when it opens. */
	private static @Nullable String factsFor;
	private static ConstellationFacts.@Nullable Facts facts;

	private ConstellationCard() {}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		String code = Constellations.openCard();
		StarCatalog catalog = SkyData.catalog();
		if (code == null || catalog == null) {
			return;
		}
		ConstellationFacts.Facts info = facts(code, catalog);
		Font font = Minecraft.getInstance().font;
		graphics.nextStratum();

		Component name = Component.translatable("realnightsky.constellation." + code);
		String nicknameKey = "realnightsky.lore." + code + ".nickname";
		Component nickname = Language.getInstance().has(nicknameKey) ? Component.translatable(nicknameKey) : null;
		// A different story (and sky fact) each night when there are several (Phase 10 content).
		String storyKey = Nightly.pick("realnightsky.lore." + code + ".story", code.hashCode());
		boolean hasStory = storyKey != null;
		List<Component> rows = skyRows(info, catalog);
		String factKey = Nightly.pick("realnightsky.lore." + code + ".fact", code.hashCode() + 1);
		if (factKey != null) {
			rows.add(0, Component.translatable(factKey).withColor(CardDrawing.PLAIN));
		}
		// Wider when the story wouldn't fit the screen's height (1440p at auto GUI scale is only 240 GUI pixels tall).
		int maxWidth = Math.max(WIDTH, graphics.guiWidth() - 2 * EDGE - 8);
		int width = WIDTH;
		List<FormattedCharSequence> story;
		List<FormattedCharSequence> sky;
		int height;
		while (true) {
			story = hasStory ? font.split(Component.translatable(storyKey), width) : List.of();
			sky = new ArrayList<>();
			for (Component row : rows) {
				sky.addAll(font.split(row, width));
			}
			height = 22 + 3 + (story.isEmpty() ? 0 : CardDrawing.LINE + story.size() * CardDrawing.LINE + 5)
				+ CardDrawing.LINE + sky.size() * CardDrawing.LINE - 1;
			if (height <= graphics.guiHeight() - 2 * EDGE || width >= maxWidth) {
				break;
			}
			width = Math.min(maxWidth, width + 20);
		}
		int x = EDGE;
		int y = Math.max(EDGE, (graphics.guiHeight() - height) / 2);

		CardDrawing.box(graphics, x, y, width, height);
		CardDrawing.icon(graphics, "constellation", x, y + 1);
		graphics.text(font, name, x + 20, y, CardDrawing.AQUA, true);
		if (nickname != null) {
			graphics.text(font, nickname, x + 20, y + CardDrawing.LINE, CardDrawing.GRAY, true);
		}
		int yy = y + 22;
		CardDrawing.divider(graphics, x, yy, width);
		yy += 3;
		if (!story.isEmpty()) {
			graphics.text(font, Component.translatable("realnightsky.lore.header.story"), x, yy, CardDrawing.HEADER, true);
			yy = CardDrawing.lines(graphics, font, story, x, yy + CardDrawing.LINE, CardDrawing.FACT);
			yy += 2;
			CardDrawing.divider(graphics, x, yy - 1, width);
			yy += 3;
		}
		graphics.text(font, Component.translatable("realnightsky.lore.header.sky"), x, yy, CardDrawing.HEADER, true);
		CardDrawing.lines(graphics, font, sky, x, yy + CardDrawing.LINE, CardDrawing.PLAIN);
	}

	/** "Brightest star: Rigel (0.2)", "Size: 26th of 88", "Best seen: February evenings", origin. */
	private static List<Component> skyRows(ConstellationFacts.Facts info, StarCatalog catalog) {
		List<Component> rows = new ArrayList<>();
		if (info.brightestStar() >= 0) {
			StarDescriber.Card star = StarDescriber.describe(catalog, info.brightestStar(), SkyData.names(), Year.now().getValue());
			String mag = String.format(Locale.ROOT, "%.1f", catalog.mag[info.brightestStar()]);
			rows.add(row("realnightsky.lore.brightest", CardDrawing.component(star.name()), Component.literal(mag)));
		}
		if (info.row() != null) {
			rows.add(row("realnightsky.lore.size", Component.literal(ConstellationFacts.ordinal(info.row().rank()))));
		}
		Component when = switch (info.visibility()) {
			case ALWAYS_UP -> Component.translatable("realnightsky.lore.best_seen.always");
			case NEVER_RISES -> Component.translatable("realnightsky.lore.best_seen.never");
			case SEASONAL -> Component.translatable("realnightsky.lore.best_seen.month", Component.translatable("realnightsky.month." + info.bestMonth()));
		};
		rows.add(row("realnightsky.lore.best_seen", when));
		if (info.row() != null) {
			rows.add(row("realnightsky.lore.origin", Component.translatable("realnightsky.lore.origin." + info.row().origin())));
		}
		return rows;
	}

	/** A row whose fixed words are gray and whose values are white. */
	private static Component row(String key, Component... values) {
		Object[] args = new Object[values.length];
		for (int k = 0; k < values.length; k++) {
			args[k] = values[k].copy().withColor(CardDrawing.PLAIN);
		}
		MutableComponent row = Component.translatable(key, args);
		return row.withColor(CardDrawing.GRAY);
	}

	private static ConstellationFacts.Facts facts(String code, StarCatalog catalog) {
		ConstellationFacts.Facts cached = facts;
		if (cached != null && code.equals(factsFor)) {
			return cached;
		}
		ConstellationFacts loaded = table();
		ConstellationFacts.Facts computed = loaded == null
			? new ConstellationFacts.Facts(null, -1, 1, ConstellationFacts.Visibility.SEASONAL)
			: loaded.facts(code, catalog, io.github.elixf7.realnightsky.SkyModel.latitudeDegrees());
		facts = computed;
		factsFor = code;
		return computed;
	}

	static @Nullable ConstellationFacts table() {
		if (table == null && !tableFailed) {
			try {
				table = ConstellationFacts.loadBundled();
			} catch (IOException | RuntimeException e) {
				tableFailed = true;
				RealNightSkyClient.LOGGER.error("Couldn't load the constellation facts; cards will show less", e);
			}
		}
		return table;
	}
}
