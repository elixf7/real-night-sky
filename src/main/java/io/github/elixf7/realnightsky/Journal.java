package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.config.OldNames;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.hud.SkyAchievements;
import io.github.elixf7.realnightsky.learn.Progress;
import io.github.elixf7.realnightsky.learn.ProgressJson;
import io.github.elixf7.realnightsky.learn.SkyIds;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import org.jspecify.annotations.Nullable;

/**
 * Glue between the game and {@link Progress} (Phase 10): turns "this card just opened" into a sighting with the
 * world, night, sky date and your height, and keeps the journal file saved.
 *
 * Plain idea: the journal belongs to you, not to a world, so it's one file, {@code config/realnightsky/progress.json}.
 * Each sighting remembers which world it was in. Saving happens on a helper thread so the game never stutters.
 */
public final class Journal {
	private static final ExecutorService SAVER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Real Night Sky journal saver");
		t.setDaemon(true);
		return t;
	});

	private static Progress progress = new Progress();
	private static boolean loaded;

	private Journal() {}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("realnightsky").resolve("progress.json");
	}

	/** Reads the journal file (once, at startup). A broken file is set aside as {@code progress.json.bad}. */
	public static void load() {
		Path file = path();
		OldNames.adopt(file.getParent().resolveSibling(OldNames.OLD_ID).resolve("progress.json"), file);
		loaded = true;
		if (!Files.exists(file)) {
			return;
		}
		try {
			progress = ProgressJson.read(Files.readString(file, StandardCharsets.UTF_8));
			RealNightSkyClient.LOGGER.info("Real Night Sky journal: {} sightings", progress.sightings().size());
		} catch (IOException e) {
			RealNightSkyClient.LOGGER.warn("Couldn't read the Real Night Sky journal ({}); starting a new one and keeping the old file as progress.json.bad",
				e.getMessage());
			try {
				Files.move(file, file.resolveSibling("progress.json.bad"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException moveError) {
				RealNightSkyClient.LOGGER.warn("Couldn't set the old journal aside", moveError);
			}
			progress = new Progress();
		}
	}

	public static Progress progress() {
		return progress;
	}

	/** Saves on the helper thread: the JSON is made here, written there (temp file, then a move). */
	public static void save() {
		if (!loaded) {
			return;
		}
		String json = ProgressJson.write(progress);
		Path file = path();
		SAVER.execute(() -> {
			try {
				Files.createDirectories(file.getParent());
				Path temp = file.resolveSibling("progress.json.tmp");
				Files.writeString(temp, json, StandardCharsets.UTF_8);
				try {
					Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (IOException e) {
				RealNightSkyClient.LOGGER.warn("Couldn't save the Real Night Sky journal", e);
			}
		});
	}

	/** The id for a pickable thing (a star index, planet, moon, deep-sky entry, or constellation abbreviation), or null. */
	public static @Nullable String idOf(Object what) {
		if (what instanceof Integer star) {
			StarCatalog catalog = SkyData.catalog();
			int hip = catalog == null || star < 0 || star >= catalog.count ? 0 : catalog.hip[star];
			return hip == 0 ? null : SkyIds.star(hip);
		}
		if (what instanceof SolarSystem.Planet planet) {
			return SkyIds.planet(planet.id);
		}
		if (what instanceof SolarSystem.Moon moon) {
			return SkyIds.moon(moon.id);
		}
		if (what instanceof DeepSkyCatalog.Entry entry) {
			return SkyIds.deepSky(entry.id());
		}
		if (what instanceof String abbreviation) {
			return SkyIds.constellation(abbreviation);
		}
		if (what instanceof io.github.elixf7.realnightsky.astro.SmallBody body) {
			return body.skyId(); // Phase 17: asteroid:vesta, comet:encke, craft:voyager1
		}
		return null;
	}

	/** Its info card just opened: note a sighting (once per night). */
	public static void found(Minecraft minecraft, Object what) {
		String id = idOf(what);
		Night night = night(minecraft);
		if (id == null || night == null) {
			return;
		}
		int y = minecraft.player == null ? 0 : (int) Math.floor(minecraft.player.getEyeY());
		if (progress.record(id, night.world(), night.index(), night.julianDay(), y) != null) {
			save();
		}
	}

	/** Find in sky is pointing at it: tonight's sighting won't count as "known by heart". */
	public static void aided(Minecraft minecraft, Object what) {
		String id = idOf(what);
		Night night = night(minecraft);
		if (id != null && night != null) {
			progress.markAided(id, night.world(), night.index());
		}
	}

	/** Forgets everything and saves (the settings screen's reset, after its confirmation). */
	public static void reset() {
		progress.clear();
		SkyAchievements.resetSession();
		save();
	}

	/** The world, the night (noon-to-noon day index) and the sky date right now. */
	public record Night(String world, long index, double julianDay) {}

	public static @Nullable Night night(Minecraft minecraft) {
		SkyModel.Sky sky = SkyModel.last();
		if (sky == null || minecraft.level == null) {
			return null;
		}
		return new Night(worldName(minecraft), SkyClock.dayIndex(sky.clockTicks()), sky.julianDay());
	}

	/** The single-player world's name, or the server's name in the server list. */
	public static String worldName(Minecraft minecraft) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			return server.getWorldData().getLevelName();
		}
		ServerData data = minecraft.getCurrentServer();
		if (data != null) {
			return data.name;
		}
		return "?";
	}
}
