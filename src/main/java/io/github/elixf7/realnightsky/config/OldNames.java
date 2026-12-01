package io.github.elixf7.realnightsky.config;

import io.github.elixf7.realnightsky.RealNightSkyClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The mod was called Skywatch until 2026-11-30 (D-037), and saved its settings and journal under that name. This moves
 * such a file to its new place the first time the renamed mod starts, so nothing is lost.
 */
public final class OldNames {
	/** The old mod ID: {@code config/skywatch.json} and {@code config/skywatch/progress.json}. */
	public static final String OLD_ID = "skywatch";

	private OldNames() {}

	/** {@link #moveOnce} for the game: says in the log what it did, and never fails. */
	public static void adopt(Path old, Path now) {
		try {
			if (moveOnce(old, now)) {
				RealNightSkyClient.LOGGER.info("Moved {} to {} (the mod was renamed from Skywatch)", old, now);
			}
		} catch (IOException e) {
			RealNightSkyClient.LOGGER.warn("Couldn't move {} to {}", old, now, e);
		}
	}

	/** Moves {@code old} to {@code now} if {@code now} doesn't exist yet and {@code old} does. True if it moved. */
	public static boolean moveOnce(Path old, Path now) throws IOException {
		if (Files.exists(now) || !Files.isRegularFile(old)) {
			return false;
		}
		Files.createDirectories(now.getParent());
		Files.move(old, now);
		return true;
	}
}
