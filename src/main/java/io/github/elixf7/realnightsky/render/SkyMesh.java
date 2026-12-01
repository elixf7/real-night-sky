package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.util.Random;

/**
 * What Real Night Sky draws in the sky, and how it animates.
 *
 * Two vertex buffers:
 * <pre>
 *   static : [ debug world markers | debug sky markers + calibration | faint stars, by twinkle group, then magnitude band ]
 *   dynamic: [ bright stars (mag < BRIGHT_LIMIT), rewritten every frame with per-star twinkle and glint ]
 * </pre>
 * Faint stars go down to mag 6.5; magnitude bands let the renderer fade them in brightest-first at dusk and reveal the
 * fainter ones on mountains (Phase 5, {@link StarVisibility}). At ground level the same stars as before are shown.
 * Faint stars shimmer gently per group (one brightness value per group per frame). Bright stars twinkle
 * individually, more strongly near the horizon, and major stars' cross bars occasionally glint longer.
 * Every star has its own fixed rotation. Everything goes through vertex data and per-draw brightness, which
 * shader packs keep (D-013).
 *
 * Stars are written in catalog coordinates (equatorial J2000 unit vectors); the renderer turns the whole sky into
 * place with one matrix per frame from {@code astro.SkyOrientation} (Phase 4).
 */
final class SkyMesh {
	static final int TWINKLE_GROUPS = 6;
	static final int WORLD_DEBUG_FIRST_QUAD = 0;
	static final int SKY_DEBUG_FIRST_QUAD = TestPattern.WORLD_QUADS;
	static final int FAINT_FIRST_QUAD = TestPattern.WORLD_QUADS + TestPattern.SKY_QUADS;

	/** Faintest star drawn at all (the whole bundled catalog); which of them show depends on {@link StarVisibility}. */
	static final float MAX_MAGNITUDE = 6.5F;
	/** Faint-star magnitude bands: band b holds mags in (BAND_START + b·BAND_WIDTH, BAND_START + (b+1)·BAND_WIDTH]. */
	static final float BAND_START = 2.75F;
	static final float BAND_WIDTH = 0.25F;
	static final int BANDS = 15;

	/** Twinkle strength: gentle overhead, stronger near the horizon (more air), per the D-011 effect budget. */
	private static final float TWINKLE_ZENITH = 0.08F;
	private static final float TWINKLE_HORIZON = 0.40F;
	private static final float FAINT_TWINKLE = 0.10F;

	final StarCatalog catalog;
	/** Catalog indices of faint stars, in (band, group) order. */
	final int[] faint;
	/**
	 * rangeFirst[g·BANDS + b] .. rangeFirst[g·BANDS + b + 1] = quads of twinkle group g, band b, relative to
	 * FAINT_FIRST_QUAD (faint stars are 1 quad). Group first, so that one draw call can cover several bands in a row
	 * when they share a brightness factor (Phase 11 performance pass: 6 draws on a normal night instead of 66).
	 */
	final int[] rangeFirst = new int[BANDS * TWINKLE_GROUPS + 1];
	/** The brightest faint star's intensity in each band, for {@link #bakeScale}. */
	private final float[] bandMaxIntensity = new float[BANDS];
	/** Faint stars shown at ground level in full darkness (mag ≤ 5.5), for the log. */
	final int groundFaintCount;
	/** Catalog indices of bright stars. */
	final int[] bright;
	/** Quads the bright stars need (crosses take 3). */
	final int brightQuads;
	/** Fixed rotation of every catalog star (radians, 0..pi/2: squares repeat every quarter turn). */
	private final float[] angle;

	private final float[] groupFreq = new float[TWINKLE_GROUPS];
	private final float[] groupPhase = new float[TWINKLE_GROUPS];
	private final float[] f1, f2, f3, p1, p2, p3;
	/** Each bright star's color (fixed), and its intensity for the spyglass gain it was last worked out for. */
	private final int[] brightColor;
	private final float[] brightIntensity;
	private float brightIntensityGain = Float.NaN;

	SkyMesh(StarCatalog catalog) {
		this.catalog = catalog;
		// The random draws for ground-level stars (≤ 5.5) happen in exactly the same order as before Phase 5, so every
		// star keeps its rotation, twinkle group and rhythm. Stars added for mountaintops use a second generator.
		Random random = new Random(20_261_123L);
		int ground = 0;
		int brightCount = 0;
		int quads = 0;
		while (ground < catalog.count && catalog.mag[ground] <= StarStyle.DEFAULT_MAX_MAGNITUDE) {
			if (catalog.mag[ground] < StarStyle.BRIGHT_LIMIT) {
				brightCount++;
				quads += StarStyle.quadsFor(catalog.mag[ground]);
			}
			ground++;
		}
		int all = ground;
		while (all < catalog.count && catalog.mag[all] <= MAX_MAGNITUDE) {
			all++;
		}
		brightQuads = quads;
		bright = new int[brightCount];
		faint = new int[all - brightCount];
		groundFaintCount = ground - brightCount;
		angle = new float[all];

		int b = 0;
		int[] groupOf = new int[all];
		for (int i = 0; i < ground; i++) {
			angle[i] = random.nextFloat() * (float) (Math.PI / 2);
			if (catalog.mag[i] < StarStyle.BRIGHT_LIMIT) {
				bright[b++] = i;
			} else {
				groupOf[i] = random.nextInt(TWINKLE_GROUPS);
			}
		}
		for (int g = 0; g < TWINKLE_GROUPS; g++) {
			groupFreq[g] = 0.6F + 0.7F * random.nextFloat();
			groupPhase[g] = random.nextFloat() * 6.2832F;
		}
		Random extra = new Random(20_261_124L);
		for (int i = ground; i < all; i++) {
			angle[i] = extra.nextFloat() * (float) (Math.PI / 2);
			groupOf[i] = extra.nextInt(TWINKLE_GROUPS);
		}

		// Sort faint stars into (group, band) ranges, keeping catalog (brightest-first) order inside each range.
		int[] rangeSize = new int[BANDS * TWINKLE_GROUPS];
		for (int i = brightCount; i < all; i++) {
			rangeSize[range(i, groupOf[i])]++;
		}
		for (int r = 0; r < rangeSize.length; r++) {
			rangeFirst[r + 1] = rangeFirst[r] + rangeSize[r];
		}
		int[] fill = new int[rangeSize.length];
		for (int i = 0; i < all; i++) {
			if (catalog.mag[i] >= StarStyle.BRIGHT_LIMIT) {
				int r = range(i, groupOf[i]);
				faint[rangeFirst[r] + fill[r]++] = i;
				int band = band(catalog.mag[i]);
				bandMaxIntensity[band] = Math.max(bandMaxIntensity[band], StarStyle.intensityFor(catalog.mag[i]));
			}
		}

		f1 = new float[brightCount];
		f2 = new float[brightCount];
		f3 = new float[brightCount];
		p1 = new float[brightCount];
		p2 = new float[brightCount];
		p3 = new float[brightCount];
		brightColor = new int[brightCount];
		brightIntensity = new float[brightCount];
		for (int k = 0; k < brightCount; k++) {
			brightColor[k] = StarStyle.colorForBv(catalog.bv[bright[k]]);
		}
		for (int i = 0; i < brightCount; i++) {
			f1[i] = 0.6F + 0.4F * random.nextFloat();   // main flicker, Hz
			f2[i] = 1.5F + 1.0F * random.nextFloat();   // faster ripple, Hz
			f3[i] = 2.5F + 3.5F * random.nextFloat();   // glint rhythm: one chance every 2.5-6 s
			p1[i] = random.nextFloat() * 6.2832F;
			p2[i] = random.nextFloat() * 6.2832F;
			p3[i] = random.nextFloat() * f3[i];         // offset into that rhythm
		}
	}

	private int range(int star, int group) {
		return group * BANDS + band(catalog.mag[star]);
	}

	/** First quad (relative to FAINT_FIRST_QUAD) of twinkle group g's band b; {@code band} may be BANDS (the group's end). */
	int rangeFirst(int group, int band) {
		return rangeFirst[group * BANDS + band];
	}

	/** How many faint stars are in a band (all twinkle groups). */
	int bandStars(int band) {
		int stars = 0;
		for (int g = 0; g < TWINKLE_GROUPS; g++) {
			stars += rangeFirst(g, band + 1) - rangeFirst(g, band);
		}
		return stars;
	}

	/** Magnitude band of a faint star; a band's upper edge is inclusive, so mag 5.5 ends band 10. */
	static int band(float magnitude) {
		int b = (int) Math.ceil((magnitude - BAND_START) / BAND_WIDTH) - 1;
		return Math.max(0, Math.min(BANDS - 1, b));
	}

	/**
	 * Brightness factor for a whole faint band this frame: dusk visibility (at the band's middle) × mountain
	 * visibility (at its faintest edge, so nothing past 5.5 shows at ground level) × mountain brightness boost ×
	 * the spyglass's light gain (Phase 7: through the scope a star looks as bright as one {@code gain} magnitudes
	 * brighter, so it also comes out earlier at dusk).
	 */
	static float bandFactor(int band, float duskLimit, float heightFactor, float gain) {
		float middle = BAND_START + (band + 0.5F) * BAND_WIDTH;
		float faintest = BAND_START + (band + 1) * BAND_WIDTH;
		return StarVisibility.duskVisibility(middle - gain, duskLimit)
			* StarVisibility.mountainVisibility(faintest, heightFactor)
			* StarVisibility.brightnessBoost(middle, heightFactor)
			* gainFactor(middle, gain);
	}

	/**
	 * The part of {@link #bandFactor} that depends only on height and the spyglass (the mountain boost and the light
	 * gain), not on the time of night. It changes rarely, so it can be written into the star buffer ("baked") instead
	 * of needing a draw call per band.
	 */
	static float bakedFactor(int band, float heightFactor, float gain) {
		float middle = BAND_START + (band + 0.5F) * BAND_WIDTH;
		return StarVisibility.brightnessBoost(middle, heightFactor) * gainFactor(middle, gain);
	}

	/**
	 * Baked intensities are divided by this so none passes 1 (a vertex color can't hold more); the renderer multiplies
	 * it back in each draw. 1 when nothing is boosted.
	 */
	float bakeScale(float[] bake) {
		float most = 1.0F;
		for (int b = 0; b < BANDS; b++) {
			most = Math.max(most, bandMaxIntensity[b] * bake[b]);
		}
		return most;
	}

	/** How much brighter a star of this magnitude is drawn through a lens with this gain (1 = no gain). */
	static float gainFactor(float magnitude, float gain) {
		return gain <= 0.0F ? 1.0F : StarStyle.intensityFor(magnitude - gain) / StarStyle.intensityFor(magnitude);
	}

	int staticQuads() {
		return FAINT_FIRST_QUAD + faint.length;
	}

	/**
	 * @param up   "up" in catalog coordinates when the stars should fade toward the horizon (the Vanilla look), else null.
	 *             The sky turns, so a faded buffer has to be rebuilt every so often.
	 * @param bake each band's {@link #bakedFactor} to write into the stars' brightness (all 1 = none), divided by
	 *             {@link #bakeScale}
	 */
	void buildStatic(BufferBuilder builder, boolean sqrtColors, float unitsPerPixel, float sizeScale, float @org.jspecify.annotations.Nullable [] up,
			float[] bake) {
		float scale = bakeScale(bake);
		SpriteWriter w = new SpriteWriter(builder, sqrtColors, unitsPerPixel, sizeScale);
		TestPattern.writeWorld(w);
		TestPattern.writeSky(w);
		if (up != null) {
			w.fadeTowardHorizon(up[0], up[1], up[2]);
		}
		for (int i : faint) {
			float magnitude = catalog.mag[i];
			w.star(catalog.x[i], catalog.y[i], catalog.z[i], magnitude, StarStyle.colorForBv(catalog.bv[i]),
				StarStyle.intensityFor(magnitude) * bake[band(magnitude)] / scale, angle[i], 1.0F);
		}
	}

	/**
	 * Writes the bright stars for this frame ({@link #brightQuads} quads).
	 *
	 * @param seconds animation clock
	 * @param upX          the "up" row of this frame's sky matrix: {@code up · star} = sine of the star's altitude
	 * @param duskLimit    {@link StarVisibility#duskLimit} this frame (+∞ when dusk order is off)
	 * @param heightFactor {@link StarVisibility#heightFactor} this frame (0 when the mountaintop bonus is off)
	 * @param gain         the spyglass's light gain in magnitudes ({@link ScopeMagnification#gain}; 0 naked-eye)
	 */
	void buildBright(BufferBuilder builder, boolean sqrtColors, float unitsPerPixel, float sizeScale, float seconds,
			float upX, float upY, float upZ, float duskLimit, float heightFactor, float gain, boolean horizonFade) {
		SpriteWriter w = new SpriteWriter(builder, sqrtColors, unitsPerPixel, sizeScale);
		if (gain != brightIntensityGain) {
			for (int k = 0; k < bright.length; k++) {
				brightIntensity[k] = StarStyle.intensityFor(catalog.mag[bright[k]] - gain);
			}
			brightIntensityGain = gain;
		}
		for (int k = 0; k < bright.length; k++) {
			int i = bright[k];
			float lx = catalog.x[i];
			float ly = catalog.y[i];
			float lz = catalog.z[i];
			// Height above the horizon (sine of altitude) in this frame's sky.
			float up = Math.max(0.0F, upX * lx + upY * ly + upZ * lz);
			float low = (1.0F - up) * (1.0F - up);
			float amp = TWINKLE_ZENITH + (TWINKLE_HORIZON - TWINKLE_ZENITH) * low;

			float n = 0.65F * (float) Math.sin(6.2832F * f1[k] * seconds + p1[k])
				+ 0.35F * (float) Math.sin(6.2832F * f2[k] * seconds + p2[k]);    // -1..1, irregular
			float flicker = 1.0F - amp * (0.5F + 0.5F * n);                          // 1-amp .. 1

			float barScale = glint(k, seconds);

			float magnitude = catalog.mag[i];
			float shown = StarVisibility.duskVisibility(magnitude - gain, duskLimit) * StarVisibility.brightnessBoost(magnitude, heightFactor);
			if (horizonFade) {
				shown *= StarVisibility.extinction(upX * lx + upY * ly + upZ * lz);
			}
			w.star(lx, ly, lz, magnitude, brightColor[k], brightIntensity[k] * flicker * shown, angle[i], barScale);
		}
	}

	/**
	 * Cross-bar stretch for bright star k at this time. Each star has its own random rhythm (f3 = period in seconds,
	 * p3 = offset); in each period a hash decides whether it glints (bars x1.3 for 0.45 s), dims (x0.8 for 0.6 s),
	 * or rests. Random events, not a smooth wave, so stars with similar rhythms still don't glint together.
	 */
	private float glint(int k, float seconds) {
		float t = seconds + p3[k];
		int slot = (int) Math.floor(t / f3[k]);
		float local = t - slot * f3[k];
		int h = (k * 0x9E3779B1) ^ (slot * 0x85EBCA6B);
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		float roll = (h & 0xFFFF) / 65536.0F;
		if (roll < 0.35F && local < 0.45F) {
			return 1.3F;
		}
		if (roll >= 0.35F && roll < 0.55F && local < 0.6F) {
			return 0.8F;
		}
		return 1.0F;
	}

	/** Gentle per-group shimmer for faint stars: 1 - FAINT_TWINKLE .. 1. */
	float groupFactor(int g, float seconds) {
		float s = (float) Math.sin(6.2832F * groupFreq[g] * seconds + groupPhase[g]);
		return 1.0F - FAINT_TWINKLE * (0.5F + 0.5F * s);
	}
}
