package io.github.elixf7.realnightsky.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OldNamesTest {
	@Test
	void movesTheOldFileWhenThereIsNoNewOne(@TempDir Path config) throws IOException {
		Path old = config.resolve("skywatch").resolve("progress.json");
		Path now = config.resolve("realnightsky").resolve("progress.json");
		Files.createDirectories(old.getParent());
		Files.writeString(old, "old journal");

		assertTrue(OldNames.moveOnce(old, now));
		assertEquals("old journal", Files.readString(now));
		assertFalse(Files.exists(old));
	}

	@Test
	void neverReplacesANewFile(@TempDir Path config) throws IOException {
		Path old = config.resolve("skywatch.json");
		Path now = config.resolve("realnightsky.json");
		Files.writeString(old, "old");
		Files.writeString(now, "new");

		assertFalse(OldNames.moveOnce(old, now));
		assertEquals("new", Files.readString(now));
		assertEquals("old", Files.readString(old));
	}

	@Test
	void doesNothingWithoutAnOldFile(@TempDir Path config) throws IOException {
		assertFalse(OldNames.moveOnce(config.resolve("skywatch.json"), config.resolve("realnightsky.json")));
		assertFalse(Files.exists(config.resolve("realnightsky.json")));
	}
}
