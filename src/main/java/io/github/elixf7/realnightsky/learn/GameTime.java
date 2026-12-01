package io.github.elixf7.realnightsky.learn;

import net.minecraft.network.chat.Component;

/**
 * How long in-game sky time takes in real life (playtest, 2026-11-26: say "in 7 min" or "in 3 Minecraft days", never "in 3
 * hours" of sky time, which only pass in about 2½ real minutes).
 */
public final class GameTime {
	/** Real seconds per in-game hour: a Minecraft day (24 in-game hours) lasts 20 real minutes. */
	public static final double REAL_SECONDS_PER_GAME_HOUR = 50.0;

	private GameTime() {}

	/** Real time for in-game hours: "<1 min", "7 min", "3 h". */
	public static Component realTime(double gameHours) {
		double minutes = gameHours * REAL_SECONDS_PER_GAME_HOUR / 60.0;
		if (minutes < 1.0) {
			return Component.translatable("realnightsky.device.under_a_minute");
		}
		if (minutes < 90.0) {
			return Component.translatable("realnightsky.device.minutes", Math.round(minutes));
		}
		return Component.translatable("realnightsky.device.hours", Math.round(minutes / 60.0));
	}
}
