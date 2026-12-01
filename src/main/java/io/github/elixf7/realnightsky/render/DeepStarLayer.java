package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.StarIndex;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;

/**
 * The deeper spyglass stars (Phase 13, D-023): about 500,000 stars from AT-HYG that fill HYG's gaps (mag 6.5–9) and
 * add a fainter layer (9–10.5) that appears as you zoom in.
 *
 * Plain idea: far too many stars to build for the whole sky the way {@link DeepStarField} does, but the view through
 * the spyglass is small (under 1° at 80×). So only the stars in and around the view are built, on a helper thread,
 * using the sky grid to find them. When the view moves out of the built area, the zoom asks for fainter stars, or the
 * star size changes, a new build starts; the old one keeps drawing until it's ready. Stars are filed in quarter-
 * magnitude bands so the faintest ones can fade in as the zoom reaches them.
 */
final class DeepStarLayer {
	static final float FIRST_MAG = 6.0F;
	static final float BAND_WIDTH = 0.25F;
	/** Bands from {@link #FIRST_MAG} to past the catalog's end (10.5), plus one spare. */
	static final int BANDS = 19;
	/** Stars this far past the limit are built too, so they can fade in (half a magnitude around the limit). */
	static final float FADE_MAGNITUDES = 0.5F;
	/** The built area is this many times the view's radius, so panning doesn't rebuild every moment. */
	private static final double BUILD_RADIUS_FACTOR = 2.0;
	private static final float SIZE_TOLERANCE = 1.03F;
	private static final int VERTEX_SIZE = 24;

	private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Real Night Sky deeper stars");
		t.setDaemon(true);
		return t;
	});

	private @Nullable GpuBuffer buffer;
	/** bandFirst[b] .. bandFirst[b + 1]: quads of band b in the buffer. */
	private int[] bandFirst = new int[BANDS + 1];
	private @Nullable Built built;
	private @Nullable CompletableFuture<Built> pending;

	private record Built(@Nullable ByteBuffer vertices, int[] bandFirst, double[] center, double radius, float limit,
		float unitsPerPixel, float sizeScale, boolean sqrt) {}

	/** Middle magnitude of band b. */
	static float bandMiddle(int b) {
		return FIRST_MAG + (b + 0.5F) * BAND_WIDTH;
	}

	/**
	 * How much of band b shows when the zoom's limit is {@code limit}: in full when the whole band is brighter than the
	 * limit, fading out over {@link #FADE_MAGNITUDES} past it (so the next stars arrive gradually as you zoom).
	 */
	static float limitFade(int b, float limit) {
		float faintEdge = FIRST_MAG + (b + 1) * BAND_WIDTH;
		return Math.max(0.0F, Math.min(1.0F, (limit - faintEdge) / FADE_MAGNITUDES + 1.0F));
	}

	/**
	 * Once per frame (render thread): uploads a finished build, and starts a new one when the view, the zoom's
	 * magnitude limit or the star size no longer fit the current one.
	 *
	 * @param center     view direction (equatorial unit vector)
	 * @param viewRadius half the view's diagonal (radians)
	 * @param limit      faintest magnitude to show ({@link ScopeMagnification#deepLimit})
	 */
	void prepare(boolean wanted, DeepStarCatalog catalog, StarIndex index, double[] center, double viewRadius, float limit,
			float unitsPerPixel, float sizeScale, boolean sqrt) {
		CompletableFuture<Built> job = pending;
		if (job != null && job.isDone()) {
			pending = null;
			Built done = job.getNow(null);
			if (done != null) {
				closeBuffer();
				ByteBuffer vertices = done.vertices();
				if (vertices != null && vertices.remaining() > 0) {
					buffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky deeper stars", GpuBuffer.USAGE_VERTEX, vertices);
				}
				bandFirst = done.bandFirst();
				built = new Built(null, done.bandFirst(), done.center(), done.radius(), done.limit(), done.unitsPerPixel(),
					done.sizeScale(), done.sqrt()); // keep the description, drop the vertex bytes
			}
		}
		if (!wanted || pending != null || !needsBuild(center, viewRadius, limit, unitsPerPixel, sizeScale, sqrt)) {
			return;
		}
		double radius = viewRadius * BUILD_RADIUS_FACTOR;
		double[] c = center.clone();
		pending = CompletableFuture.supplyAsync(() -> build(catalog, index, c, radius, limit, unitsPerPixel, sizeScale, sqrt), BUILDER)
			.exceptionally(e -> {
				RealNightSkyClient.LOGGER.error("Couldn't build the deeper stars", e);
				return null;
			});
	}

	private boolean needsBuild(double[] center, double viewRadius, float limit, float unitsPerPixel, float sizeScale, boolean sqrt) {
		Built b = built;
		if (b == null || b.sqrt() != sqrt || limit > b.limit() + 0.01F) {
			return true;
		}
		float was = b.unitsPerPixel() * b.sizeScale(), now = unitsPerPixel * sizeScale;
		if (Math.max(was / now, now / was) > SIZE_TOLERANCE) {
			return true;
		}
		double[] c = b.center();
		double cos = Math.max(-1.0, Math.min(1.0, c[0] * center[0] + c[1] * center[1] + c[2] * center[2]));
		return Math.acos(cos) + viewRadius > b.radius();
	}

	/** Helper thread: one square per star near {@code center}, brightest first, with band offsets. */
	private static Built build(DeepStarCatalog catalog, StarIndex index, double[] center, double radius, float limit,
			float unitsPerPixel, float sizeScale, boolean sqrt) {
		int end = catalog.countBrighterThan(limit + FADE_MAGNITUDES);
		return write(catalog, collect(index, catalog, center, radius, end), center, radius, limit, unitsPerPixel, sizeScale, sqrt);
	}

	/** The stars within {@code radius} of {@code center} and before {@code end}, in catalog (brightness) order. */
	static int[] collect(StarIndex index, DeepStarCatalog catalog, double[] center, double radius, int end) {
		int[][] list = {new int[256]};
		int[] n = {0};
		double cosRadius = Math.cos(radius);
		index.near(center, radius, end, i -> {
			if (center[0] * catalog.x[i] + center[1] * catalog.y[i] + center[2] * catalog.z[i] < cosRadius) {
				return;
			}
			if (n[0] == list[0].length) {
				list[0] = Arrays.copyOf(list[0], n[0] * 2);
			}
			list[0][n[0]++] = i;
		});
		int[] stars = Arrays.copyOf(list[0], n[0]);
		Arrays.sort(stars);
		return stars;
	}

	private static Built write(DeepStarCatalog catalog, int[] stars, double[] center, double radius, float limit,
			float unitsPerPixel, float sizeScale, boolean sqrt) {
		ByteBuffer bytes = ByteBuffer.allocateDirect(Math.max(1, stars.length) * 4 * VERTEX_SIZE).order(ByteOrder.LITTLE_ENDIAN);
		SpriteWriter writer = new SpriteWriter((x, y, z, u, v, argb) -> {
			bytes.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
			bytes.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
		}, sqrt, unitsPerPixel, sizeScale);
		int[] bandFirst = new int[BANDS + 1];
		int band = 0;
		for (int k = 0; k < stars.length; k++) {
			int i = stars[k];
			float magnitude = catalog.mag[i];
			int b = Math.max(0, Math.min(BANDS - 1, (int) Math.floor((magnitude - FIRST_MAG) / BAND_WIDTH)));
			while (band < b) {
				bandFirst[++band] = k;
			}
			int h = (i + 1) * 0x9E3779B1;
			h ^= h >>> 16;
			float angle = (h & 0xFFFF) / 65536.0F * (float) (Math.PI / 2);
			writer.star(catalog.x[i], catalog.y[i], catalog.z[i], magnitude, StarStyle.colorForBv(catalog.bv[i]),
				StarStyle.deepIntensityFor(magnitude), angle, 1.0F);
		}
		while (band < BANDS) {
			bandFirst[++band] = stars.length;
		}
		bytes.flip();
		return new Built(bytes, bandFirst, center, radius, limit, unitsPerPixel, sizeScale, sqrt);
	}

	@Nullable GpuBuffer buffer() {
		return buffer;
	}

	/** Whether there's a build to draw, made for this color handling (shader pack or not). */
	boolean usable(boolean sqrt) {
		Built b = built;
		return buffer != null && b != null && b.sqrt() == sqrt;
	}

	int firstQuad(int b) {
		return bandFirst[b];
	}

	int bandQuads(int b) {
		return bandFirst[b + 1] - bandFirst[b];
	}

	int quads() {
		return bandFirst[BANDS];
	}

	private void closeBuffer() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
	}

	void close() {
		closeBuffer();
		built = null;
		bandFirst = new int[BANDS + 1];
	}
}
