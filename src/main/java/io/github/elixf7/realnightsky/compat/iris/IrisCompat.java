package io.github.elixf7.realnightsky.compat.iris;

import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.render.SkyPipelines;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Everything Iris-specific lives in this package, so the rest of the mod never touches Iris classes.
 *
 * Plain idea: with a shader pack on, Iris decides which pack program draws each thing, and tells the pack
 * *what* is being drawn right now (sky, sun, moon, stars...). We (1) register our pipeline as a textured sky
 * object and (2) label our draw as "custom sky", so Complementary uses its custom-skybox path for our stars
 * instead of treating them as the moon.
 */
public final class IrisCompat {
	/** Which Iris render phase our sky sprites are drawn under. Debug-cycled with F8 during Phase 2. */
	public enum PhaseMode {
		/** Don't touch the phase: whatever Iris set last (MOON or STARS). Phase 1 behavior. */
		INHERIT,
		/** WorldRenderingPhase.NONE, as SkyAesthetics does. */
		NONE,
		/** WorldRenderingPhase.CUSTOM_SKY: the stage meant for mod/resource-pack skies. */
		CUSTOM_SKY;

		public PhaseMode next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	public static PhaseMode phaseMode = PhaseMode.CUSTOM_SKY;

	private static boolean irisPresent;
	private static boolean phaseApiBroken;
	private static boolean packNameBroken;
	/** Debug: log the Iris phase seen at our draw once after each mode change (Phase 2 diagnostics). */
	private static @org.jspecify.annotations.Nullable PhaseMode loggedMode;

	private IrisCompat() {}

	public static void init() {
		irisPresent = FabricLoader.getInstance().isModLoaded("iris");
		if (!irisPresent) {
			return;
		}
		try {
			Impl.assignPipelines();
			RealNightSkyClient.LOGGER.info("Registered sky pipeline with Iris as SKY_TEXTURED");
		} catch (LinkageError | RuntimeException e) {
			irisPresent = false;
			RealNightSkyClient.LOGGER.warn("Couldn't register with Iris; sky sprites may be invisible under shader packs", e);
		}
	}

	/** True when Iris is loaded and a shader pack is active. */
	public static boolean isShaderPackInUse() {
		if (!irisPresent) {
			return false;
		}
		try {
			return Impl.isShaderPackInUse();
		} catch (LinkageError | RuntimeException e) {
			return false;
		}
	}

	/** The shader pack's sun-path tilt in degrees (0 without a pack). Equivalent to latitude −tilt (Phase 4 research §3). */
	public static float getSunPathRotation() {
		if (!irisPresent) {
			return 0.0F;
		}
		try {
			return Impl.getSunPathRotation();
		} catch (LinkageError | RuntimeException e) {
			return 0.0F;
		}
	}

	/**
	 * The active shader pack's name (for example "ComplementaryReimagined_r5.9.3.zip"), or "" when there's none or
	 * Iris won't say. Uses an Iris internal ({@code Iris.getCurrentPackName()}, read in the 26.3 jar on 2026-11-28),
	 * so any failure just means "unknown".
	 */
	public static String packName() {
		if (!irisPresent || packNameBroken) {
			return "";
		}
		try {
			String name = Impl.packName();
			return name == null ? "" : name;
		} catch (LinkageError | RuntimeException e) {
			packNameBroken = true;
			RealNightSkyClient.LOGGER.warn("Couldn't read the shader pack's name (Iris internals changed?); treating it as unknown", e);
			return "";
		}
	}

	/**
	 * Runs {@code draw} with the Iris render phase set according to {@link #phaseMode}, then restores the
	 * previous phase. Uses Iris internals (not the public API), so any failure falls back to a plain draw.
	 */
	public static void runWithPhase(Runnable draw) {
		if (irisPresent && !phaseApiBroken && loggedMode != phaseMode) {
			loggedMode = phaseMode;
			try {
				RealNightSkyClient.LOGGER.info("[debug] Iris phase at our draw before override: {} (mode {})", Impl.currentPhase(), phaseMode);
			} catch (LinkageError | RuntimeException ignored) {
				// diagnostics only
			}
		}
		if (!irisPresent || phaseApiBroken || phaseMode == PhaseMode.INHERIT) {
			draw.run();
			return;
		}
		Object restore;
		try {
			restore = Impl.setPhase(phaseMode);
		} catch (LinkageError | RuntimeException e) {
			phaseApiBroken = true;
			RealNightSkyClient.LOGGER.warn("Iris phase control unavailable (Iris internals changed?); drawing without it", e);
			draw.run();
			return;
		}
		try {
			draw.run();
		} finally {
			if (restore != null) {
				Impl.restorePhase(restore);
			}
		}
	}

	/** Only loaded when Iris is present, so a missing Iris never causes a class-loading crash. */
	private static final class Impl {
		static void assignPipelines() {
			net.irisshaders.iris.api.v0.IrisApi.getInstance()
				.assignPipeline(SkyPipelines.SKY_SPRITES, net.irisshaders.iris.api.v0.IrisProgram.SKY_TEXTURED);
		}

		static boolean isShaderPackInUse() {
			return net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse();
		}

		static String packName() {
			return net.irisshaders.iris.Iris.getCurrentPackName();
		}

		static float getSunPathRotation() {
			return net.irisshaders.iris.api.v0.IrisApi.getInstance().getSunPathRotation();
		}

		/** Sets our phase; returns a token for {@link #restorePhase}, or null if there's no active pipeline. */
		static Object setPhase(PhaseMode mode) {
			var pipeline = net.irisshaders.iris.Iris.getPipelineManager().getPipelineNullable();
			if (pipeline == null) {
				return null;
			}
			var previous = pipeline.getPhase();
			pipeline.setPhase(switch (mode) {
				case NONE -> net.irisshaders.iris.pipeline.WorldRenderingPhase.NONE;
				case CUSTOM_SKY -> net.irisshaders.iris.pipeline.WorldRenderingPhase.CUSTOM_SKY;
				case INHERIT -> previous;
			});
			return new Object[] {pipeline, previous};
		}

		static String currentPhase() {
			var pipeline = net.irisshaders.iris.Iris.getPipelineManager().getPipelineNullable();
			return pipeline == null ? "<no pipeline>" : String.valueOf(pipeline.getPhase());
		}

		static void restorePhase(Object token) {
			Object[] parts = (Object[]) token;
			((net.irisshaders.iris.pipeline.WorldRenderingPipeline) parts[0])
				.setPhase((net.irisshaders.iris.pipeline.WorldRenderingPhase) parts[1]);
		}
	}
}
