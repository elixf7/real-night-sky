package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.config.ConstellationStyle;

/**
 * When constellations show, and how they fade (Phase 6). Pure functions, unit-tested.
 *
 * Plain idea (playtest, 2026-11-23/24): with a spyglass in hand, the constellation nearest the crosshair fades in (or all
 * of them, with a setting); looking through the spyglass hides them unless a setting keeps them. Each figure fades on
 * its own, its lines draw themselves in, and its art follows once the lines are mostly drawn. Everything follows the
 * night like the stars, coming out at dusk once the figures' stars are out.
 */
public final class ConstellationVisibility {
	/** Time for a full fade in or out, seconds. */
	public static final float FADE_SECONDS = 0.3F;
	/** How much closer (degrees) another figure must be before "near the crosshair" switches to it, so it doesn't flicker. */
	public static final double FOCUS_MARGIN_DEGREES = 2.0;
	/** Lines come out at dusk as the dusk limit (Phase 5) passes this range of magnitudes: most figure stars are mag 2–4. */
	private static final float DUSK_START = 2.5F;
	private static final float DUSK_FULL = 3.5F;
	/** After a click names a figure: its lines stay brightened this long, then fade over HIGHLIGHT_FADE. Matches the action-bar text (~3 s). */
	public static final float HIGHLIGHT_HOLD = 2.0F;
	public static final float HIGHLIGHT_FADE = 1.0F;
	/** Art fades in over this long, starting halfway through the lines' draw-in. */
	public static final float ART_FADE_SECONDS = 0.5F;

	private ConstellationVisibility() {}

	/**
	 * Whether constellations should be showing at all right now.
	 *
	 * @param holding          a spyglass is in the main hand or offhand
	 * @param scoping          the player is looking through a spyglass
	 * @param withoutSpyglass  the "Show without a spyglass" setting
	 * @param inSpyglass       the "Show in spyglass view" setting
	 */
	public static boolean wanted(ConstellationStyle style, boolean holding, boolean scoping, boolean withoutSpyglass, boolean inSpyglass) {
		if (style == ConstellationStyle.OFF) {
			return false;
		}
		if (scoping) {
			return inSpyglass;
		}
		return holding || withoutSpyglass;
	}

	/**
	 * The figure "near the crosshair": the nearest one within {@code radius}, but the current one stays while it's
	 * within {@code radius + margin} and no other is more than {@code margin} closer.
	 *
	 * @param current figure shown last frame, or -1
	 * @param angles  angle from the crosshair to each figure (radians; +∞ if out of view)
	 * @return the figure to show, or -1
	 */
	public static int focus(int current, double[] angles, double radius, double margin) {
		int best = -1;
		double bestAngle = radius;
		for (int c = 0; c < angles.length; c++) {
			if (angles[c] <= bestAngle) {
				bestAngle = angles[c];
				best = c;
			}
		}
		if (current >= 0 && current < angles.length && angles[current] <= radius + margin
			&& (best < 0 || angles[current] <= angles[best] + margin)) {
			return current;
		}
		return best;
	}

	/** Moves a fade (0..1) toward the target, at full range per {@link #FADE_SECONDS}. */
	public static float approach(float current, boolean target, float dtSeconds) {
		float step = Math.max(0.0F, dtSeconds) / FADE_SECONDS;
		return target ? Math.min(1.0F, current + step) : Math.max(0.0F, current - step);
	}

	/** 0 → 1 as the dusk limit passes the figures' typical star brightness; 1 when dusk order is off (+∞). */
	public static float duskFactor(float duskLimit) {
		float t = (duskLimit - DUSK_START) / (DUSK_FULL - DUSK_START);
		t = Math.max(0.0F, Math.min(1.0F, t));
		return t * t * (3.0F - 2.0F * t);
	}

	/**
	 * How much of a figure's art shows: its fade, times a ramp that starts halfway through the lines' draw-in (right
	 * away when lines are off).
	 *
	 * @param age          seconds since the figure started appearing
	 * @param drawSeconds  length of its lines' draw-in
	 */
	public static float artFactor(float fade, float age, float drawSeconds, boolean lines) {
		float delay = lines ? 0.5F * drawSeconds : 0.0F;
		float ramp = Math.max(0.0F, Math.min(1.0F, (age - delay) / ART_FADE_SECONDS));
		return fade * ramp;
	}

	/** Strength of the click highlight (0..1), {@code seconds} after the click. */
	public static float highlight(float seconds) {
		if (seconds < 0.0F || seconds >= HIGHLIGHT_HOLD + HIGHLIGHT_FADE) {
			return 0.0F;
		}
		if (seconds <= HIGHLIGHT_HOLD) {
			return 1.0F;
		}
		return 1.0F - (seconds - HIGHLIGHT_HOLD) / HIGHLIGHT_FADE;
	}
}
