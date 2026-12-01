package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Journal;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Sky Journal's only on-screen hint (Phase 10, playtest 2026-11-25: "the journal should be the name popup"). It is
 * drawn right after vanilla's item-name popup, 12 pixels above it, with the same fade, and only for the spyglass:
 * "J Sky Journal", plus "· 2 new" when there are unread entries.
 */
public final class JournalHint {
	private static final int KEY = 0xFFFF55;
	private static final int TEXT = 0xAAAAAA;
	private static final int NEW = 0xC9A8FF;

	private JournalHint() {}

	/** Called at the end of vanilla's {@code Hud.extractSelectedItemName}. */
	public static void extract(GuiGraphicsExtractor graphics, Minecraft minecraft, ItemStack shown, int timer) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		if (!config.journalEnabled || !config.journalHint || timer <= 0 || !shown.is(Items.SPYGLASS)
			|| minecraft.gameMode == null || RealNightSkyClient.journalKey().isUnbound()) {
			return;
		}
		int alpha = Math.min(255, (int) (timer * 256.0F / 10.0F));
		if (alpha <= 8) {
			return;
		}
		Font font = minecraft.font;
		Component key = RealNightSkyClient.journalKey().getTranslatedKeyMessage();
		Component label = Component.literal(" ").append(Component.translatable("realnightsky.journal.title"));
		int unread = Journal.progress().unreadCount();
		Component extra = unread > 0 ? Component.literal(" · ").append(Component.translatable("realnightsky.journal.hint_new", unread)) : Component.empty();
		int width = font.width(key) + font.width(label) + font.width(extra);
		int x = (graphics.guiWidth() - width) / 2;
		int y = graphics.guiHeight() - 59 - 12;
		if (!minecraft.gameMode.canHurtPlayer()) {
			y += 14;
		}
		graphics.text(font, key, x, y, ARGB.color(alpha, KEY), true);
		x += font.width(key);
		graphics.text(font, label, x, y, ARGB.color(alpha, TEXT), true);
		x += font.width(label);
		graphics.text(font, extra, x, y, ARGB.color(alpha, NEW), true);
	}
}
