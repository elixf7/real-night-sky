package io.github.elixf7.realnightsky.config;

/**
 * What the Real Night Sky scope writes on the lens (Phase 11; playtest, 2026-11-29): small chips in the top corners.
 * ALL = date and latitude on the left, zoom on the right; ZOOM = the zoom chip only; NONE = a clean lens.
 */
public enum ScopeReadout {
	ALL,
	ZOOM,
	NONE
}
