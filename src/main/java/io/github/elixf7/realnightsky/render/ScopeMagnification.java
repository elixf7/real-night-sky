package io.github.elixf7.realnightsky.render;

/**
 * How the sky changes when the view zooms in (Phase 7): through the spyglass, or with extra scroll zoom.
 * No Minecraft imports.
 *
 * Plain idea: a real telescope doesn't make stars bigger (they're points), but it gathers more light, so stars look
 * brighter and fainter ones appear. A game needs some visible growth to feel like magnification, so stars grow with
 * the zoom, but much less than the zoom: by default 2.5× at the spyglass's 10× (playtest, 2026-11-24: "the spyglass does
 * not actually make stars appear bigger"). Every factor is smooth in the zoom, so the zoom animation stays smooth.
 */
public final class ScopeMagnification {
	/** Vanilla's spyglass zoom (FOV × 0.1). */
	public static final float SPYGLASS_ZOOM = 10.0F;
	/** Default star size at {@link #SPYGLASS_ZOOM}, × the naked-eye size. */
	public static final float DEFAULT_SIZE_AT_SPYGLASS = 2.5F;
	/**
	 * Light-gathering gain at full spyglass zoom, in magnitudes: a star looks as bright as one this much brighter
	 * to the naked eye. 2.5 maps the spyglass tier's mag 9.0 onto the naked eye's 6.5 (research §4).
	 */
	public static final float GAIN_MAGNITUDES = 2.5F;
	/** Zoom below which nothing changes (sprinting, flying and potions change the FOV by up to ~1.5×). */
	private static final float START_ZOOM = 1.5F;
	/** Zoom at which the view counts as fully "scoped" (the spyglass reaches 10× within a few ticks). */
	private static final float FULL_ZOOM = 8.0F;

	private ScopeMagnification() {}

	/**
	 * How many times the view is zoomed compared with the player's normal FOV, measured the way Minecraft zooms
	 * (the spyglass multiplies the FOV angle by 0.1, so this is exactly 10 there). 1 when not zoomed; never below 1,
	 * so a wider-than-normal FOV (sprinting, flying) counts as no zoom.
	 */
	public static float zoom(float normalFovDegrees, float fovDegrees) {
		return Math.max(1.0F, normalFovDegrees / Math.max(0.01F, fovDegrees));
	}

	/** 0 = naked eye, 1 = looking through the spyglass; smooth in between (drives fades and the light gain). */
	public static float scopeLevel(float zoom) {
		float t = Math.max(0.0F, Math.min(1.0F, (zoom - START_ZOOM) / (FULL_ZOOM - START_ZOOM)));
		return t * t * (3.0F - 2.0F * t);
	}

	/** Stars stop growing past this zoom (Phase 13): further zoom makes objects bigger, but stars stay points. */
	public static final float SIZE_CAP_ZOOM = 40.0F;

	/**
	 * Star size multiplier: grows as a power of the zoom so it hits {@code sizeAtSpyglass} at 10× and keeps growing
	 * gently with extra zoom (×1.74 more at 40× with the default 2.5), then holds still above {@link #SIZE_CAP_ZOOM}.
	 * 1 when not zoomed.
	 */
	public static float sizeFactor(float zoom, float sizeAtSpyglass) {
		if (zoom <= 1.0F || sizeAtSpyglass <= 1.0F) {
			return 1.0F;
		}
		double exponent = Math.log(sizeAtSpyglass) / Math.log(SPYGLASS_ZOOM);
		return (float) Math.pow(Math.min(zoom, SIZE_CAP_ZOOM), exponent);
	}

	/** Zoom → faintest deeper star shown (Phase 13, D-023): more zoom, fainter stars. Points in between are on a log scale. */
	private static final float[] DEEP_ZOOMS = {15.0F, 25.0F, 40.0F, 60.0F, 80.0F};
	private static final float[] DEEP_LIMITS = {9.0F, 9.5F, 10.0F, 10.25F, 10.5F};

	/**
	 * The faintest magnitude of the deeper star layer at this zoom: 9.0 up to 15×, then fainter with each step, to
	 * the whole catalog (10.5) at 80×. Stars near the limit fade in over half a magnitude (see DeepStarLayer).
	 */
	public static float deepLimit(float zoom) {
		if (zoom <= DEEP_ZOOMS[0]) {
			return DEEP_LIMITS[0];
		}
		for (int k = 1; k < DEEP_ZOOMS.length; k++) {
			if (zoom <= DEEP_ZOOMS[k]) {
				double t = Math.log(zoom / DEEP_ZOOMS[k - 1]) / Math.log(DEEP_ZOOMS[k] / DEEP_ZOOMS[k - 1]);
				return (float) (DEEP_LIMITS[k - 1] + t * (DEEP_LIMITS[k] - DEEP_LIMITS[k - 1]));
			}
		}
		return DEEP_LIMITS[DEEP_LIMITS.length - 1];
	}

	/** Light-gathering gain in magnitudes right now: stars look this much brighter (0 to {@link #GAIN_MAGNITUDES}). */
	public static float gain(float zoom) {
		return GAIN_MAGNITUDES * scopeLevel(zoom);
	}
}
