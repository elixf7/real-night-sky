package io.github.elixf7.realnightsky.render;

import org.jspecify.annotations.Nullable;

/**
 * This frame's fade toward the horizon (Phase 11), for the things rebuilt every frame on the render thread: planets,
 * deep-sky pictures, constellation lines.
 *
 * Plain idea: under a shader pack the pack dims the sky near the horizon; in vanilla nothing does, so the Vanilla
 * look does it itself ({@link StarVisibility#extinction}). The renderer sets this once per frame and each per-frame
 * builder wraps its {@link SpriteWriter} with {@link #world} or {@link #catalog}, depending on the frame its
 * directions are in. Buffers built off-thread or kept across frames (stars, Milky Way dust) get "up" passed in instead.
 */
final class HorizonFade {
	private static float @Nullable [] catalogUp;

	private HorizonFade() {}

	/** @param up "up" in catalog (equatorial) coordinates when the look fades the sky itself, else null */
	static void set(float @Nullable [] up) {
		catalogUp = up;
	}

	/** For a writer whose directions are in world coordinates (up is +Y). */
	static SpriteWriter world(SpriteWriter writer) {
		return catalogUp == null ? writer : writer.fadeTowardHorizon(0.0F, 1.0F, 0.0F);
	}

	/** For a writer whose directions are in catalog coordinates. */
	static SpriteWriter catalog(SpriteWriter writer) {
		float[] up = catalogUp;
		return up == null ? writer : writer.fadeTowardHorizon(up[0], up[1], up[2]);
	}
}
