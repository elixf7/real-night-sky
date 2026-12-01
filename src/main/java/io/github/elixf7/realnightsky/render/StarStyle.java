package io.github.elixf7.realnightsky.render;

/**
 * How a star of a given magnitude and color is drawn (D-011, revised 2026-11-23: "Complementary-style").
 * No Minecraft imports on purpose.
 *
 * Plain idea: every star is a solid, sharp-edged square, bigger and brighter for brighter stars, each turned at its
 * own random angle like vanilla's stars. The handful of major stars are a solid cross (a square core plus two
 * bars) so they stand out as landmarks. All sizes are in screen pixels at 1440p and scale with resolution.
 */
public final class StarStyle {
	/**
	 * How far star colors are blended toward white. Our eyes see stars as much less saturated than their blackbody
	 * color (and Complementary's color grading saturates further), so real colors need this to look real.
	 */
	private static final float WHITE_MIX = 0.40F;

	/** Typical B-V per spectral class B, A, F, G, K, M (calibration block). */
	private static final float[] CLASS_BV = {-0.20F, 0.00F, 0.40F, 0.65F, 1.10F, 1.60F};
	/** Class colors in order B, A, F, G, K, M, from the same physical conversion as real stars. */
	static final int[] CLASS_COLORS = classColors();
	public static final int COLOR_F = CLASS_COLORS[2];

	private static int[] classColors() {
		int[] colors = new int[CLASS_BV.length];
		for (int i = 0; i < colors.length; i++) {
			colors[i] = colorForBv(CLASS_BV[i]);
		}
		return colors;
	}

	/** Stars brighter than this get the animated (per-star twinkle, and glint for crosses) treatment. */
	public static final float BRIGHT_LIMIT = 2.8F;
	/** Stars brighter than this are drawn as a cross: the sky's landmarks (~13 stars). */
	public static final float MAJOR_LIMIT = 0.8F;
	private static final float HUGE_LIMIT = -0.5F;

	/**
	 * Default faintest star shown. 5.5 (~2,800 stars) reads like a dark rural sky and keeps constellations legible;
	 * the bundled catalog goes to 6.5 (~8,900) for a future "pristine sky" setting.
	 */
	public static final float DEFAULT_MAX_MAGNITUDE = 5.5F;

	/** Thickness of a cross bar, in pixels at 1440p. */
	public static final float BAR_PIXELS = 2.0F;

	private StarStyle() {}

	public static boolean isMajor(float magnitude) {
		return magnitude < MAJOR_LIMIT;
	}

	/** Side of the star's square (or of a major star's core), in pixels at 1440p. */
	public static float squarePixels(float magnitude) {
		if (magnitude < HUGE_LIMIT) {
			return 7.0F;
		}
		if (magnitude < MAJOR_LIMIT) {
			return 6.0F;
		}
		if (magnitude < 1.8F) {
			return 6.0F;
		}
		if (magnitude < 2.8F) {
			return 5.0F;
		}
		if (magnitude < 4.0F) {
			return 4.0F;
		}
		return 3.0F;
	}

	/** Length of a major star's cross bars, in pixels at 1440p (0 for non-major stars). */
	public static float barPixels(float magnitude) {
		if (magnitude < HUGE_LIMIT) {
			return 17.0F;
		}
		return magnitude < MAJOR_LIMIT ? 13.0F : 0.0F;
	}

	/** Quads one star needs: 3 for a cross (core + 2 bars), 1 for a square. */
	public static int quadsFor(float magnitude) {
		return isMajor(magnitude) ? 3 : 1;
	}

	/**
	 * Intensity 0..1, multiplied into the star's RGB (never alpha: packs may ignore vertex alpha).
	 * Compressed power law (~1.5x per magnitude instead of the physical 2.512x): faint stars are small but still
	 * clearly lit. mag <= 2.0 → 1.0 (brighter stars get bigger shapes instead), mag 3 → 0.66, mag 4 → 0.44,
	 * mag 5 → 0.30 (floor 0.30).
	 */
	public static float intensityFor(float magnitude) {
		float flux = (float) Math.pow(10.0, -0.4 * (magnitude - 2.0));
		return Math.max(0.30F, Math.min(1.0F, (float) Math.pow(flux, 0.45)));
	}

	/** Below the floor of {@link #intensityFor}, the deeper stars (Phase 13) dim further: full at mag 9, this much at 10.5. */
	static final float DEEPEST_DIM = 0.6F;

	/**
	 * Brightness of a deeper star (Phase 13): {@link #intensityFor}, then dimmed past magnitude 9 so the new layer
	 * reads as fainter than the stars you already see (0.30 at mag 9 down to 0.18 at 10.5).
	 */
	public static float deepIntensityFor(float magnitude) {
		float t = Math.max(0.0F, Math.min(1.0F, (magnitude - 9.0F) / 1.5F));
		return intensityFor(magnitude) * (1.0F - t * (1.0F - DEEPEST_DIM));
	}

	/**
	 * Star color from its measured B-V color index, physically: B-V → surface temperature (Ballesteros 2012),
	 * temperature → blackbody color (Tanner Helland's fit), then blended {@link #WHITE_MIX} toward white for how
	 * the eye perceives stars. Unknown (NaN) B-V is treated as sun-like (0.65). Brightness comes from
	 * {@link #intensityFor}.
	 */
	public static int colorForBv(float bv) {
		float b = Float.isNaN(bv) ? 0.65F : Math.max(-0.4F, Math.min(2.0F, bv));
		double kelvin = 4600.0 * (1.0 / (0.92 * b + 1.7) + 1.0 / (0.92 * b + 0.62));
		double t = kelvin / 100.0;
		double r = t <= 66 ? 255 : 329.698727446 * Math.pow(t - 60, -0.1332047592);
		double g = t <= 66 ? 99.4708025861 * Math.log(t) - 161.1195681661 : 288.1221695283 * Math.pow(t - 60, -0.0755148492);
		double bl = t >= 66 ? 255 : t <= 19 ? 0 : 138.5177312231 * Math.log(t - 10) - 305.0447927307;
		return (towardWhite(r) << 16) | (towardWhite(g) << 8) | towardWhite(bl);
	}

	private static int towardWhite(double channel) {
		double c = Math.max(0, Math.min(255, channel));
		return (int) Math.round(c + (255 - c) * WHITE_MIX);
	}

	public static int argb(int rgb, float alpha) {
		return (Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
	}
}
