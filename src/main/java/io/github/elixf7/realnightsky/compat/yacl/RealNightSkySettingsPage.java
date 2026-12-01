package io.github.elixf7.realnightsky.compat.yacl;

import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.gui.OptionListWidget;
import dev.isxander.yacl3.gui.SearchFieldWidget;
import dev.isxander.yacl3.gui.YACLScreen;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.SkyLook;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.hud.DeviceScreen;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The settings screen: YACL's option list in the Star Atlas frame, with the Sky look row always on top (Phase 11).
 *
 * Plain idea: the Sky look is the one setting that changes what every other number means, so it sits above the tabs
 * as four buttons and a line saying what was detected. It applies and saves the moment you click it; everything
 * below it is saved with YACL's Save button as usual.
 */
final class RealNightSkySettingsPage extends YACLScreen {
	private static final int HEADER_HEIGHT = 40;
	private static final int BUTTON_HEIGHT = 20;
	private static final int GOLD = 0xFFE2AC, COPPER = 0xFFE0915A, TEXT = 0xFFECE6D6, DIM = 0xFF9B97AB, WARN = 0xFFF2C14E;

	private final Map<SkyLook, Button> lookButtons = new EnumMap<>(SkyLook.class);
	private int headerTop;
	private int labelX = -1;

	RealNightSkySettingsPage(YetAnotherConfigLib config, Screen parent) {
		super(config, parent);
	}

	@Override
	protected void init() {
		super.init();
		headerTop = tabArea.top();
		int listTop = headerTop + HEADER_HEIGHT;
		tabArea = new ScreenRectangle(0, listTop, width, height - listTop);
		tabManager.setTabArea(tabArea);

		// The row spans the option list's two-thirds of the screen. On a narrow screen the label makes way for the buttons.
		int left = 12, right = width / 3 * 2 - 8, gap = 2;
		Component label = Component.translatable("realnightsky.config.sky_look");
		int withLabel = left + font.width(label) + 8;
		boolean showLabel = (right - withLabel - 3 * gap) / 4 >= 72;
		labelX = showLabel ? left : -1;
		int x = showLabel ? withLabel : left;
		int buttonWidth = (right - x - 3 * gap) / 4;
		lookButtons.clear();
		for (SkyLook look : SkyLook.values()) {
			String key = "realnightsky.config.sky_look." + look.name().toLowerCase(Locale.ROOT);
			Button button = addRenderableWidget(Button.builder(Component.translatable(key), b -> choose(look))
				.bounds(x, headerTop + 4, buttonWidth, BUTTON_HEIGHT)
				.tooltip(Tooltip.create(Component.translatable(key + ".description"))).build());
			lookButtons.put(look, button);
			x += buttonWidth + gap;
		}
		refreshButtons();
	}

	/** Applies and saves the look at once: the sky behind the menu changes with it. */
	private void choose(SkyLook look) {
		RealNightSkyConfig.get().skyLook = look;
		RealNightSkyConfig.save();
		refreshButtons();
	}

	private void refreshButtons() {
		SkyLook chosen = RealNightSkyConfig.get().skyLook;
		lookButtons.forEach((look, button) -> {
			Component name = Component.translatable("realnightsky.config.sky_look." + look.name().toLowerCase(Locale.ROOT));
			button.setMessage(look == chosen ? name.copy().withColor(GOLD) : name);
		});
	}

	/** "Detected: … · using the … look", or what a manual choice means right now. */
	private Component status() {
		SkyLook chosen = RealNightSkyConfig.get().skyLook;
		boolean packInUse = IrisCompat.isShaderPackInUse();
		String packName = packInUse ? IrisCompat.packName() : "";
		SkyLook auto = SkyLook.AUTO.resolve(packInUse, packName);
		Component autoName = lookName(auto);
		if (chosen == SkyLook.AUTO) {
			Component detected = !packInUse ? Component.translatable("realnightsky.config.sky_look.status.no_pack")
				: packName.isEmpty() ? Component.translatable("realnightsky.config.sky_look.status.unknown_pack")
				: Component.literal(packName.replaceFirst("(?i)\\.zip$", ""));
			return Component.translatable("realnightsky.config.sky_look.status.auto", detected, autoName).withColor(DIM);
		}
		if (chosen == auto) {
			return Component.translatable("realnightsky.config.sky_look.status.manual", lookName(chosen)).withColor(DIM);
		}
		return Component.translatable("realnightsky.config.sky_look.status.mismatch", lookName(chosen), autoName).withColor(WARN);
	}

	private static Component lookName(SkyLook look) {
		return Component.translatable("realnightsky.config.sky_look." + look.name().toLowerCase(Locale.ROOT));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		DeviceScreen.settingsBackdrop(g, width, height);
		int paneRight = width / 3 * 2 - 6;
		g.fill(0, 0, width, headerTop, 0xFF262632);
		g.fill(0, headerTop - 1, width, headerTop, 0xFF865633);
		g.fill(5, headerTop, paneRight, tabArea.top() - 1, 0xFF302521);
		g.fill(5, headerTop, 7, tabArea.top() - 1, COPPER);
		if (labelX >= 0) {
			g.text(font, Component.translatable("realnightsky.config.sky_look"), labelX, headerTop + 4 + (BUTTON_HEIGHT - 8) / 2, 0xFF000000 | GOLD, false);
		}
		// A copper bar under the chosen look, so the choice reads at a glance.
		Button chosen = lookButtons.get(RealNightSkyConfig.get().skyLook);
		if (chosen != null) {
			g.fill(chosen.getX() + 1, chosen.getBottom(), chosen.getRight() - 1, chosen.getBottom() + 2, COPPER);
		}
		g.text(font, status(), 12, headerTop + 4 + BUTTON_HEIGHT + 5, TEXT, false);
		for (var child : children()) {
			if (child instanceof SearchFieldWidget search) {
				// EditBox renders a hint with an opaque text color on this Minecraft version.
				search.setEmptyText(Component.empty());
				search.setHint(Component.translatable("realnightsky.config.search"));
			}
			if (child instanceof OptionListWidget list) {
				g.enableScissor(list.getX(), list.getY(), list.getRight(), list.getBottom());
				for (var row : list.children()) {
					if (row instanceof OptionListWidget.GroupSeparatorEntry && row.isViewable()
							&& row.getRectangle().bottom() > list.getY() && row.getY() < list.getBottom()) {
						int x = list.getRowLeft(), end = x + list.getRowWidth();
						g.fill(x, row.getY(), end, row.getRectangle().bottom() - 1, row.isMouseOver(mx, my) ? 0xFF35374B : 0xFF24283B);
						g.fill(x, row.getRectangle().bottom() - 2, end, row.getRectangle().bottom() - 1, 0xFF5E5866);
					}
				}
				g.disableScissor();
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
		if (click.button() == 0 && !popupControllerVisible) {
			for (var child : children()) {
				if (child instanceof OptionListWidget list && list.isMouseOver(click.x(), click.y())
						&& click.x() >= list.getRowLeft() && click.x() < list.getRowRight()) {
					for (var row : list.children()) {
						if (row instanceof OptionListWidget.GroupSeparatorEntry group && row.isViewable()
								&& row.isMouseOver(click.x(), click.y())) {
							group.setExpanded(!group.isExpanded());
							return true;
						}
					}
				}
			}
		}
		return super.mouseClicked(click, doubleClick);
	}
}
