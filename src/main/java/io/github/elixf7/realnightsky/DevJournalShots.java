package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.hud.DeviceScreen;
import io.github.elixf7.realnightsky.learn.Progress;
import io.github.elixf7.realnightsky.learn.SkyIds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Development aid only (Phase 10): with the environment variable {@code SKYWATCH_DEV_JOURNAL=1}, a dev run fills an
 * empty journal with sample finds, opens the book, and saves a screenshot of every page into {@code run/screenshots}.
 * Lets the pages be checked without someone at the keyboard. Does nothing in normal play.
 */
final class DevJournalShots {
	private static final boolean ENABLED = "1".equals(System.getenv("SKYWATCH_DEV_JOURNAL"));
	private static int ticks;
	private static int page = -1;
	private static boolean done;
	private static int findShotTick;

	private DevJournalShots() {}

	static void tick(Minecraft minecraft) {
		if (!ENABLED || done || minecraft.player == null || SkyModel.last() == null) {
			return;
		}
		ticks++;
		if (ticks == 100) {
			seed(minecraft);
			DeviceScreen.open(minecraft);
			page = 0;
			return;
		}
		if (findShotTick > 0 && ticks >= findShotTick && minecraft.gui.screen() == null) {
			Screenshot.grab(minecraft, false);
			RealNightSkyClient.LOGGER.info("[dev] done");
			done = true;
			return;
		}
		if (page < 0 || ticks < 120 || ticks % 15 != 0) {
			return;
		}
		if (!(minecraft.gui.screen() instanceof DeviceScreen screen)) {
			if (findShotTick > 0 && ticks >= findShotTick) {
				Screenshot.grab(minecraft, false);
				RealNightSkyClient.LOGGER.info("[dev] done");
				done = true;
			}
			return;
		}
		if (ticks % 30 == 0) {
			Screenshot.grab(minecraft, false);
			return;
		}
		page++;
		if (page >= screen.devPages()) {
			screen.onClose();
			for (String id : new String[] {"con:Lyr", "dso:m31", "star:hip91262", "planet:jupiter"}) {
				RealNightSkyClient.LOGGER.info("[dev] find {} -> {}", id, SkyFinder.findId(id) == null ? "null" : SkyFinder.findId(id).getString());
			}
			findShotTick = ticks + 40; // the locator bar, pointing at Jupiter
			return;
		}
		screen.devShow(page);
	}

	private static void seed(Minecraft minecraft) {
		Progress progress = Journal.progress();
		String world = Journal.worldName(minecraft);
		double jd = SkyModel.last().julianDay();
		// Phase 16 pages need these found, even in a world that already has a journal.
		for (String id : new String[] {"dso:c46", "dso:c91", "dso:c99", "dso:c63", "dso:c1", "dso:ngc4762", "dso:c60", "star:hip32349", "star:hip27989"}) {
			if (!progress.has(id)) {
				progress.record(id, world, 14, jd, 120);
			}
		}
		Journal.save();
		if (progress.sightings().size() > 9) {
			return;
		}
		String[][] nights = {
			{"con:UMa", "con:Cas", "star:hip11767"},
			{"planet:jupiter", "moon:io", "moon:europa", "star:hip65378", "con:UMa"},
			{"con:Lyr", "star:hip91262", "star:hip92420", "star:hip93194", "dso:m31", "dso:m45", "planet:saturn"},
		};
		for (int n = 0; n < nights.length; n++) {
			for (String id : nights[n]) {
				if (SkyIds.kind(id) != null) {
					progress.record(id, world, 11 + n, jd - (nights.length - 1 - n) * 3.8, 64 + 30 * n);
				}
			}
		}
		Journal.save();
	}
}
