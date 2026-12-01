package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.astro.ImageProjection;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;

/**
 * Constellation geometry (Phase 6).
 *
 * Lines: rewritten every frame for the figures that are showing, one thin quad per (partly) drawn segment, with
 * each figure's fade, draw-in progress and click highlight baked into the vertices. Usually that's one figure
 * (~10–30 quads); with "All" it's at most the 695 segments, still cheap.
 *
 * Art: each picture is a grid of {@link #ART_GRID}×{@link #ART_GRID} cells laid on the sky (so big pictures follow the
 * sphere's curve), built once; figure c's cells are quads {@code c·ART_GRID²} onward. Brightness and fades come from
 * the per-draw modulator.
 *
 * Look (playtest, 2026-11-23/24: "thin and subtle", lines + pixel art): lines about 1.5 px wide at 1440p in a muted
 * blue-grey, each end stopping a few pixels short of its star (Stellarium style), sized in screen pixels so they're
 * the same at any zoom. Art: Stellarium's illustrations as pixel art, faint and tinted like the lines.
 */
final class ConstellationMesh {
	/** Line width in pixels at 1440p. */
	static final float LINE_PIXELS = 1.5F;
	/** Muted blue-grey. */
	static final int LINE_RGB = 0x86A2D0;
	/** Base intensity at full night and 100% brightness: well below the stars (mag 4 stars are 0.44). */
	static final float LINE_INTENSITY = 0.40F;
	/** Clear space between a star's drawn edge and the line's end, pixels at 1440p. */
	static final float GAP_PIXELS = 3.0F;
	/** Extra brightness on a clicked figure's lines at full highlight (+150%). */
	static final float HIGHLIGHT_BOOST = 1.5F;

	/** Art tint (a little bluer than the lines) and base intensity, multiplied by the picture's grey. 0.30 was too faint; 140% of 0.60 was picked as the default (2026-11-24). */
	static final int ART_RGB = 0x9DB4DE;
	static final float ART_INTENSITY = 0.84F;
	/** Cells per side of each picture's grid on the sky. */
	static final int ART_GRID = 8;
	static final int ART_QUADS_PER_FIGURE = ART_GRID * ART_GRID;

	private ConstellationMesh() {}

	/** Most line quads one frame can need. */
	static int maxLineQuads(ConstellationCatalog catalog) {
		return catalog.segments;
	}

	/**
	 * Writes this frame's lines for every figure that's showing.
	 *
	 * @return quads written
	 */
	static int writeLines(ConstellationCatalog catalog, BufferBuilder builder, boolean sqrtColors, float unitsPerPixel, float sizeScale) {
		SpriteWriter w = HorizonFade.catalog(new SpriteWriter(builder, sqrtColors, unitsPerPixel, sizeScale));
		int picked = Constellations.picked();
		float highlight = Constellations.highlight();
		int quads = 0;
		for (int c = 0; c < catalog.count(); c++) {
			float fade = Constellations.fade(c);
			if (fade <= 0.001F) {
				continue;
			}
			float intensity = LINE_INTENSITY * fade * (c == picked ? 1.0F + HIGHLIGHT_BOOST * highlight : 1.0F);
			for (int s = catalog.first[c]; s < catalog.first[c + 1]; s++) {
				if (w.line(catalog.ax[s], catalog.ay[s], catalog.az[s], catalog.bx[s], catalog.by[s], catalog.bz[s],
					LINE_PIXELS, gapPixels(catalog.amag[s]), gapPixels(catalog.bmag[s]),
					Constellations.lineProgress(c, s), Constellations.lineFromB(s), intensity, LINE_RGB)) {
					quads++;
				}
			}
		}
		return quads;
	}

	/** Art quads for all figures (figures without art get empty cells, so ranges stay simple). */
	static int artQuads(ConstellationCatalog catalog) {
		return catalog.count() * ART_QUADS_PER_FIGURE;
	}

	/** Writes every figure's picture grid ({@link #artQuads} quads). Unit-sized directions, no screen-size dependence. */
	static void buildArt(ConstellationCatalog catalog, BufferBuilder builder, boolean sqrtColors) {
		SpriteWriter w = new SpriteWriter(builder, sqrtColors, 1.0F, 1.0F);
		double[][] row0 = new double[ART_GRID + 1][3];
		double[][] row1 = new double[ART_GRID + 1][3];
		double[] zero = {1, 0, 0};
		for (int c = 0; c < catalog.count(); c++) {
			ImageProjection projection = Constellations.artProjection(c);
			for (int j = 0; j < ART_GRID; j++) {
				for (int i = 0; i <= ART_GRID; i++) {
					if (projection != null) {
						projection.toSky((double) i / ART_GRID, (double) j / ART_GRID, row0[i]);
						projection.toSky((double) i / ART_GRID, (double) (j + 1) / ART_GRID, row1[i]);
					}
				}
				for (int i = 0; i < ART_GRID; i++) {
					if (projection == null) {
						w.skyQuad(zero, zero, zero, zero, 0, 0, 0, 0, 0.0F, 0);
					} else {
						w.skyQuad(row0[i], row0[i + 1], row1[i + 1], row1[i],
							(float) i / ART_GRID, (float) j / ART_GRID, (float) (i + 1) / ART_GRID, (float) (j + 1) / ART_GRID,
							ART_INTENSITY, ART_RGB);
					}
				}
			}
		}
	}

	/**
	 * How far a line stops from a star's center: past the star's drawn shape at any rotation (half the square's
	 * diagonal, or half a cross bar), plus {@link #GAP_PIXELS}.
	 */
	static float gapPixels(float magnitude) {
		float reach = StarStyle.isMajor(magnitude)
			? 0.5F * StarStyle.barPixels(magnitude)
			: 0.7071F * StarStyle.squarePixels(magnitude);
		return reach + GAP_PIXELS;
	}
}
