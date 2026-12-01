package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.StarIndex;
import io.github.elixf7.realnightsky.data.DarkNebulaCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.SmallBodyTable;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.data.StarNames;
import org.jspecify.annotations.Nullable;

/**
 * The star data, loaded once in the background when the game starts (Phase 7: the catalog now holds 83,479 stars,
 * too many to parse on the render thread without a hitch).
 *
 * Plain idea: a helper thread reads the catalog, the star names and builds the lookup grid used for clicking on
 * stars. Until it's done, everything that needs them just waits (the sky draws nothing for that split second).
 */
public final class SkyData {
	private static volatile @Nullable StarCatalog catalog;
	private static volatile @Nullable StarNames names;
	private static volatile @Nullable StarIndex index;
	private static volatile @Nullable Planets planets;
	private static volatile @Nullable DeepSkyCatalog deepSky;
	private static volatile @Nullable DarkNebulaCatalog darkNebulae;
	private static volatile @Nullable SmallBodyTable smallBodies;
	private static volatile @Nullable DeepStarCatalog deepStars;
	private static volatile @Nullable StarIndex deepIndex;
	private static volatile boolean started;

	private SkyData() {}

	/** Starts loading (once). Called at client start. */
	public static synchronized void startLoading() {
		if (started) {
			return;
		}
		started = true;
		Thread loader = new Thread(SkyData::load, "Real Night Sky star loader");
		loader.setDaemon(true);
		loader.start();
	}

	private static void load() {
		long start = System.nanoTime();
		try {
			StarCatalog stars = StarCatalog.loadBundled();
			catalog = stars;
			RealNightSkyClient.LOGGER.info("Loaded {} stars ({} naked-eye, {} spyglass-only) in {} ms",
				stars.count, stars.nakedEyeCount, stars.count - stars.nakedEyeCount, (System.nanoTime() - start) / 1_000_000);
			index = new StarIndex(stars);
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the star catalog; Real Night Sky will draw no stars", e);
		}
		try {
			planets = Planets.loadBundled();
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the planet tables; Real Night Sky will draw no planets", e);
		}
		try {
			deepSky = DeepSkyCatalog.loadBundled();
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the deep-sky catalog; Real Night Sky will draw no nebulae or galaxies", e);
		}
		try {
			darkNebulae = DarkNebulaCatalog.loadBundled();
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the dark nebula outlines", e);
		}
		try {
			long smallStart = System.nanoTime();
			SmallBodyTable small = SmallBodyTable.loadBundled();
			smallBodies = small;
			RealNightSkyClient.LOGGER.info("Loaded {} asteroid, comet and spacecraft paths ({} KB) in {} ms", small.size(),
				small.bytes / 1024, (System.nanoTime() - smallStart) / 1_000_000);
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the asteroid and comet table; Real Night Sky will draw none (JWST still shows)", e);
		}
		try {
			names = StarNames.loadBundled();
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the star names; stars will show catalog numbers only", e);
		}
		// Last, since nothing waits on it: the deeper spyglass stars (Phase 13), about half a million.
		long deepStart = System.nanoTime();
		try {
			DeepStarCatalog deep = DeepStarCatalog.loadBundled();
			deepIndex = new StarIndex(deep.x, deep.y, deep.z, deep.mag, deep.count);
			deepStars = deep;
			RealNightSkyClient.LOGGER.info("Loaded {} deeper spyglass stars in {} ms", deep.count, (System.nanoTime() - deepStart) / 1_000_000);
		} catch (Exception e) {
			RealNightSkyClient.LOGGER.error("Couldn't load the deeper stars; the spyglass will show stars to magnitude 9 only", e);
		}
	}

	/** Dark nebula outlines (Phase 16), or null while loading (or if it failed). */
	public static @Nullable DarkNebulaCatalog darkNebulae() {
		return darkNebulae;
	}

	/** Asteroid, comet and spacecraft paths (Phase 17), or null while loading (or if it failed). */
	public static @Nullable SmallBodyTable smallBodies() {
		return smallBodies;
	}

	/** The deeper spyglass stars (Phase 13), or null while loading (or if it failed). */
	public static @Nullable DeepStarCatalog deepStars() {
		return deepStars;
	}

	/** The sky grid over {@link #deepStars()}, or null while loading. Set before {@link #deepStars()}. */
	public static @Nullable StarIndex deepIndex() {
		return deepIndex;
	}

	/** The catalog, or null while loading (or if it failed). */
	public static @Nullable StarCatalog catalog() {
		return catalog;
	}

	/** Proper and Bayer/Flamsteed names, or null while loading. */
	public static @Nullable StarNames names() {
		return names;
	}

	/** The planet and moon tables (Phase 8), or null while loading. */
	public static @Nullable Planets planets() {
		return planets;
	}

	/** Nebulae, clusters and galaxies (Phase 9), or null while loading. */
	public static @Nullable DeepSkyCatalog deepSky() {
		return deepSky;
	}

	/** The sky grid for picking, or null while loading. */
	public static @Nullable StarIndex index() {
		return index;
	}
}
