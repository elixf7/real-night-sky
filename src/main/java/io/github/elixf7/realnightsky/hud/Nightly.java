package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.SkyClock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Rotating texts (Phase 10 content, playtest 2026-11-26): a star, constellation or object can have several stories and
 * facts, and a different one shows each in-game night. The night changes at noon, so a text holds all night.
 *
 * Keys: {@code base} (the first, as before), then {@code base.2}, {@code base.3}, … (or {@code base.1}, {@code base.2},
 * … for lists that start at 1).
 */
public final class Nightly {
	private Nightly() {}

	/** Tonight's index (the world's noon-to-noon day). */
	public static long night() {
		SkyModel.Sky sky = SkyModel.last();
		return sky == null ? 0L : SkyClock.dayIndex(sky.clockTicks());
	}

	/** Every existing key in the list: {@code base} itself if it exists, then {@code base.1}/{@code base.2}… until one is missing. */
	public static List<String> keys(String base) {
		List<String> out = new ArrayList<>();
		Language language = Language.getInstance();
		if (language.has(base)) {
			out.add(base);
		}
		for (int n = 1; n <= 40; n++) {
			String key = base + "." + n;
			if (language.has(key)) {
				out.add(key);
			} else if (n > 1) {
				break;
			}
		}
		return out;
	}

	/** Tonight's pick from the list (offset spreads different objects across the list), or null if there's none. */
	public static @Nullable String pick(String base, long offset) {
		List<String> keys = keys(base);
		return keys.isEmpty() ? null : keys.get((int) Math.floorMod(night() + offset, (long) keys.size()));
	}

	/** All texts of the list as one, separated by blank space (the device's Story page). */
	public static @Nullable Component all(List<String> keys) {
		MutableComponent out = null;
		for (String key : keys) {
			if (out == null) {
				out = Component.translatable(key).copy();
			} else {
				out.append("\n\n").append(Component.translatable(key));
			}
		}
		return out;
	}
}
