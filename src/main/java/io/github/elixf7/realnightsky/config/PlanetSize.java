package io.github.elixf7.realnightsky.config;

/** How big planets are drawn through the spyglass (Phase 8, playtest 2026-11-24: matched by default). */
public enum PlanetSize {
	/** True angular size (Jupiter ≈ 10 px at 40× on a 1440p screen). */
	REAL,
	/** The same boost the stars get when zoomed (≈ 4.35× at 40×), so stars and planets keep their proportions. */
	MATCHED,
	/** Six times true size. */
	BIG
}
