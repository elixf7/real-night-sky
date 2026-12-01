package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.data.StarCatalog;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;

/**
 * The spyglass-only stars (Phase 7): the 74,559 stars from mag 6.5 to 9.0 that a small telescope shows but your
 * eyes don't.
 *
 * Plain idea: these stars are only drawn while you look through the spyglass. Their shapes are sized for the
 * zoomed-in view, so they're rebuilt as the zoom changes, on a helper thread (it takes a moment and must never stall
 * a frame), then handed to the GPU. While a rebuild for a new zoom is cooking, the old one keeps showing. The catalog is sorted by magnitude, so each brightness band is
 * a simple range of stars.
 */
final class DeepStarField {
	/** Magnitude bands of 0.5 from the naked-eye limit to the catalog's end (5 bands: 6.5–7.0 … 8.5–9.0). */
	static final float BAND_WIDTH = 0.5F;
	static final int BANDS = 5;
	/** A rebuild is requested once the on-screen star size is this far off what's built. */
	private static final float REBUILD_TOLERANCE = 1.03F;
	private static final int VERTEX_SIZE = 24;

	private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Real Night Sky spyglass stars");
		t.setDaemon(true);
		return t;
	});

	private final StarCatalog catalog;
	/** bandFirst[b] .. bandFirst[b + 1]: catalog indices of band b. */
	final int[] bandFirst = new int[BANDS + 1];
	private final float[] angle;

	private @Nullable GpuBuffer buffer;
	/** What the uploaded buffer was built for. */
	private float builtUnitsPerPixel;
	private float builtSizeScale;
	private boolean builtSqrt;
	private @Nullable CompletableFuture<Built> pending;

	private record Built(ByteBuffer vertices, float unitsPerPixel, float sizeScale, boolean sqrt) {}

	DeepStarField(StarCatalog catalog) {
		this.catalog = catalog;
		// Band b starts at the first star fainter than 6.5 + b·0.5 (sorted catalog, so one forward scan).
		int i = catalog.nakedEyeCount;
		for (int b = 0; b < BANDS; b++) {
			float limit = StarCatalog.NAKED_EYE_LIMIT + b * BAND_WIDTH;
			while (i < catalog.count && catalog.mag[i] <= limit) {
				i++;
			}
			bandFirst[b] = i;
		}
		bandFirst[BANDS] = catalog.count;
		angle = new float[catalog.count - catalog.nakedEyeCount];
		for (int k = 0; k < angle.length; k++) {
			int h = (k + 1) * 0x9E3779B1;
			h ^= h >>> 16;
			angle[k] = (h & 0xFFFF) / 65536.0F * (float) (Math.PI / 2);
		}
	}

	/** Middle magnitude of band b. */
	static float bandMiddle(int b) {
		return StarCatalog.NAKED_EYE_LIMIT + (b + 0.5F) * BAND_WIDTH;
	}

	/**
	 * Once per frame, before the sky pass: uploads a finished build, and starts a new one whenever the current build
	 * no longer fits the zoom. While the zoom animates, builds follow it one after another (each takes a few frames),
	 * and the last finished build keeps drawing meanwhile, so the stars never blink out (playtest, 2026-11-24: they
	 * vanished and came back when zooming further). Render thread only.
	 */
	void prepare(boolean wanted, float unitsPerPixel, float sizeScale, boolean sqrt) {
		CompletableFuture<Built> job = pending;
		if (job != null && job.isDone()) {
			pending = null;
			Built built = job.getNow(null);
			if (built != null) {
				close();
				buffer = RenderSystem.getDevice().createBuffer(() -> "Real Night Sky spyglass stars", GpuBuffer.USAGE_VERTEX, built.vertices);
				builtUnitsPerPixel = built.unitsPerPixel;
				builtSizeScale = built.sizeScale;
				builtSqrt = built.sqrt;
			}
		}
		if (!wanted || pending != null) {
			return;
		}
		if (buffer == null || builtSqrt != sqrt || mismatch(unitsPerPixel, sizeScale) > REBUILD_TOLERANCE) {
			pending = CompletableFuture.supplyAsync(() -> build(unitsPerPixel, sizeScale, sqrt), BUILDER)
				.exceptionally(e -> {
					RealNightSkyClient.LOGGER.error("Couldn't build the spyglass stars", e);
					return null;
				});
		}
	}

	/**
	 * Whether there's a build to draw. Its star sizes may lag the zoom by a few frames while a newer build cooks;
	 * that's invisible next to hiding the stars.
	 */
	boolean usable(boolean sqrt) {
		return buffer != null && builtSqrt == sqrt;
	}

	/** How far (as a ratio ≥ 1) the on-screen star size of the build is from what it should be now. */
	private float mismatch(float unitsPerPixel, float sizeScale) {
		float built = builtUnitsPerPixel * builtSizeScale;
		float now = unitsPerPixel * sizeScale;
		if (built <= 0.0F || now <= 0.0F) {
			return Float.POSITIVE_INFINITY;
		}
		return Math.max(built / now, now / built);
	}

	@Nullable GpuBuffer buffer() {
		return buffer;
	}

	/** Quads in the buffer before band b starts. */
	int firstQuad(int b) {
		return bandFirst[b] - catalog.nakedEyeCount;
	}

	int quads() {
		return catalog.count - catalog.nakedEyeCount;
	}

	/** Helper thread: writes one square per star into a plain direct buffer (POSITION_TEX_COLOR layout). */
	private Built build(float unitsPerPixel, float sizeScale, boolean sqrt) {
		int quads = quads();
		ByteBuffer bytes = ByteBuffer.allocateDirect(quads * 4 * VERTEX_SIZE).order(ByteOrder.LITTLE_ENDIAN);
		SpriteWriter writer = new SpriteWriter((x, y, z, u, v, argb) -> {
			bytes.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
			bytes.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
		}, sqrt, unitsPerPixel, sizeScale);
		int base = catalog.nakedEyeCount;
		for (int i = base; i < catalog.count; i++) {
			float magnitude = catalog.mag[i];
			writer.star(catalog.x[i], catalog.y[i], catalog.z[i], magnitude, StarStyle.colorForBv(catalog.bv[i]),
				StarStyle.intensityFor(magnitude), angle[i - base], 1.0F);
		}
		bytes.flip();
		return new Built(bytes, unitsPerPixel, sizeScale, sqrt);
	}

	void close() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
		builtUnitsPerPixel = 0.0F;
	}
}
