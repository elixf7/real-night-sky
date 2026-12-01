package io.github.elixf7.realnightsky;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.elixf7.realnightsky.command.RealNightSkyCommands;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.hud.ConstellationCard;
import io.github.elixf7.realnightsky.hud.DeviceScreen;
import io.github.elixf7.realnightsky.hud.SkyAchievements;
import io.github.elixf7.realnightsky.hud.StarCard;
import io.github.elixf7.realnightsky.render.SkyPerf;
import io.github.elixf7.realnightsky.render.SkyPipelines;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RealNightSkyClient implements ClientModInitializer {
	public static final String MOD_ID = "realnightsky";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Which stars to draw. Development only: the measuring run (DevPerf) switches it to compare with vanilla's stars. */
	public enum SkyMode {
		SKYWATCH, SKYWATCH_DEBUG, VANILLA, BOTH;

		public boolean drawSkywatch() {
			return this != VANILLA;
		}

		public boolean drawVanilla() {
			return this == VANILLA || this == BOTH;
		}

		/** Show orientation markers and the calibration block on top of the real stars. */
		public boolean debug() {
			return this == SKYWATCH_DEBUG;
		}

		SkyMode next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	public static SkyMode skyMode = SkyMode.SKYWATCH;

	private static final KeyMapping.Category MAIN_KEY_CATEGORY = KeyMapping.Category.register(id("main"));
	/** Middle mouse by default. Vanilla ignores pick-block while an item is in use, so it's free while scoped. */
	private static KeyMapping trackKey;
	/** Opens the Sky Journal (Phase 10). J is free in vanilla 26.3. */
	private static KeyMapping journalKey;
	/** Set by {@code /nightsky journal}: the chat screen must close first, so the book opens on the next tick. */
	private static boolean openJournalNextTick;

	@Override
	public void onInitializeClient() {
		RealNightSkyConfig.load();
		Journal.load();
		SkyData.startLoading();
		SkyPipelines.init();
		IrisCompat.init();

		trackKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.realnightsky.track",
			InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE, MAIN_KEY_CATEGORY));
		journalKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.realnightsky.journal", InputConstants.KEY_J, MAIN_KEY_CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(RealNightSkyClient::onEndTick);
		HudElementRegistry.addLast(id("star_card"), SkyPerf.ENABLED ? (graphics, delta) -> {
			SkyPerf.begin();
			StarCard.extract(graphics, delta);
			SkyPerf.endHud();
		} : StarCard::extract);
		HudElementRegistry.addLast(id("constellation_card"), SkyPerf.ENABLED ? (graphics, delta) -> {
			SkyPerf.begin();
			ConstellationCard.extract(graphics, delta);
			SkyPerf.endHud();
		} : ConstellationCard::extract);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> RealNightSkyCommands.register(dispatcher));

		LOGGER.info("Real Night Sky loaded");
	}

	private static void onEndTick(Minecraft minecraft) {
		if (SkyPerf.ENABLED) {
			SkyPerf.begin();
			tick(minecraft);
			SkyPerf.endTick();
			DevPerf.tick(minecraft);
		} else {
			tick(minecraft);
		}
	}

	private static void tick(Minecraft minecraft) {
		Spyglass.tick(minecraft);
		SkyFinder.tick(minecraft);
		SkyAchievements.tick(minecraft);
		Constellations.tick(minecraft);
		DevJournalShots.tick(minecraft);
		DevLookShots.tick(minecraft);
		io.github.elixf7.realnightsky.hud.DevVisitorCheck.tick(minecraft);
		boolean journalOn = RealNightSkyConfig.get().journalEnabled;
		while (journalKey.consumeClick()) {
			if (journalOn && minecraft.player != null && minecraft.gui.screen() == null) {
				DeviceScreen.openFromSpyglass(minecraft);
			}
		}
		if (openJournalNextTick) {
			openJournalNextTick = false;
			if (journalOn && minecraft.player != null && minecraft.gui.screen() == null) {
				DeviceScreen.open(minecraft);
			}
		}
		while (trackKey.consumeClick()) {
			// Middle-click while scoped: follow the selection if there is one (Phase 8). Nothing else (Phase 11).
			if (minecraft.player != null && minecraft.player.isScoping()) {
				Spyglass.onMiddleClick(minecraft);
			}
		}
	}

	public static KeyMapping journalKey() {
		return journalKey;
	}

	/** {@code /nightsky journal}: open the book once the chat screen has closed. */
	public static void requestJournal() {
		openJournalNextTick = true;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
