package io.github.elixf7.realnightsky.config;

/** How constellations are drawn (Phase 6). Default: lines plus pixel art (playtest, 2026-11-24). */
public enum ConstellationStyle {
	LINES_AND_ART,
	LINES,
	ART,
	OFF;

	public boolean lines() {
		return this == LINES_AND_ART || this == LINES;
	}

	public boolean art() {
		return this == LINES_AND_ART || this == ART;
	}
}
