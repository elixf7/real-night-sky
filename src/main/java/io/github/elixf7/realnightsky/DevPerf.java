package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.SkyLook;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.hud.DeviceScreen;
import io.github.elixf7.realnightsky.render.SkyPerf;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Development aid only (Phase 11 performance pass): with {@code SKYWATCH_DEV_PERF=1}, a dev run walks through a fixed
 * list of views (naked eye, spyglass in hand, scoped at each zoom, panning, zooming in and out, daytime) on a clear
 * new-moon night. Each view is measured twice, once with Real Night Sky's sky and once with vanilla's stars, and the
 * numbers from {@link SkyPerf} are logged as {@code [perf] <view> <sky>: ...}. Then the client closes.
 * The frame-rate cap, vsync, pause-on-lost-focus and the idle frame limit are lifted for the run and put back (never saved).
 * Does nothing in normal play.
 */
final class DevPerf {
	private static final int NEW_MOON_MIDNIGHT = 4 * 24000 + 18000;
	private static final int START_TICK = 160;
	private static final int SETTLE_TICKS = 50;
	private static final int MEASURE_TICKS = 100;
	private static final int SWITCH_TICKS = 20;

	private enum Hand { EMPTY, HOLDING, SCOPED }

	private enum Motion { STILL, PAN, ZOOM_CYCLE }

	/** A view to measure. {@code target}: zenith, milkyway, nebula or horizon. */
	private record View(String name, boolean night, Hand hand, int zoomStep, String target, Motion motion, boolean running, int skip, int y) {
		View(String name, boolean night, Hand hand, int zoomStep, String target, Motion motion) {
			this(name, night, hand, zoomStep, target, motion, false, 0, 0);
		}

		View(String name, boolean night, Hand hand, int zoomStep, String target, Motion motion, boolean running) {
			this(name, night, hand, zoomStep, target, motion, running, 0, 0);
		}

		View(String name, boolean night, Hand hand, int zoomStep, String target, Motion motion, boolean running, int skip) {
			this(name, night, hand, zoomStep, target, motion, running, skip, 0);
		}
	}

	/**
	 * {@code SKYWATCH_DEV_PERF_PARTS=1}: instead of the usual views, two views (naked eye and 40×) are measured again
	 * and again, each time with one part of the sky left out of the draw, to see what each part costs.
	 */
	private static final boolean PARTS = "1".equals(System.getenv("SKYWATCH_DEV_PERF_PARTS"));

	private static final View[] VIEWS = PARTS ? partViews() : new View[] {
		new View("night-zenith", true, Hand.EMPTY, 0, "zenith", Motion.STILL),
		new View("night-milkyway", true, Hand.EMPTY, 0, "milkyway", Motion.STILL),
		new View("night-horizon", true, Hand.EMPTY, 0, "horizon", Motion.STILL),
		new View("night-pan", true, Hand.EMPTY, 0, "milkyway", Motion.PAN),
		new View("holding-spyglass", true, Hand.HOLDING, 0, "nebula", Motion.STILL),
		new View("scoped-10x", true, Hand.SCOPED, 0, "nebula", Motion.STILL),
		new View("scoped-40x", true, Hand.SCOPED, 3, "nebula", Motion.STILL),
		new View("scoped-80x", true, Hand.SCOPED, 5, "nebula", Motion.STILL),
		new View("scoped-80x-milkyway", true, Hand.SCOPED, 5, "milkyway", Motion.STILL),
		new View("scoped-10x-pan", true, Hand.SCOPED, 0, "milkyway", Motion.PAN),
		new View("scoped-80x-pan", true, Hand.SCOPED, 5, "milkyway", Motion.PAN),
		new View("scoped-zoom-cycle", true, Hand.SCOPED, 0, "nebula", Motion.ZOOM_CYCLE),
		new View("mountain-milkyway", true, Hand.EMPTY, 0, "milkyway", Motion.STILL, false, 0, 230),
		new View("mountain-scoped-40x", true, Hand.SCOPED, 3, "nebula", Motion.STILL, false, 0, 230),
		// From here the clock runs (the frozen views above hide whatever is recomputed as the date moves).
		new View("night-running", true, Hand.EMPTY, 0, "milkyway", Motion.STILL, true),
		new View("scoped-10x-running", true, Hand.SCOPED, 0, "nebula", Motion.STILL, true),
		new View("scoped-80x-running", true, Hand.SCOPED, 5, "nebula", Motion.STILL, true),
		new View("day", false, Hand.EMPTY, 0, "zenith", Motion.STILL, true),
	};

	private static View[] partViews() {
		java.util.List<View> list = new java.util.ArrayList<>();
		for (boolean scoped : new boolean[] {false, true}) {
			String base = scoped ? "parts-40x" : "parts-eye";
			Hand hand = scoped ? Hand.SCOPED : Hand.HOLDING;
			int zoom = scoped ? 3 : 0;
			String target = scoped ? "nebula" : "milkyway";
			list.add(new View(base + " all", true, hand, zoom, target, Motion.STILL, false, 0));
			for (int bit = 0; bit < SkyPerf.PART_NAMES.length; bit++) {
				list.add(new View(base + " without-" + SkyPerf.PART_NAMES[bit], true, hand, zoom, target, Motion.STILL, false, 1 << bit));
			}
			list.add(new View(base + " nothing-drawn", true, hand, zoom, target, Motion.STILL, false, 0xFF));
		}
		return list.toArray(View[]::new);
	}

	/** Bright Milky Way fields and showpiece objects (RA, Dec in degrees); the highest one in the sky is used. */
	private static final double[][] MILKY_WAY = {{266.4, -29.0}, {305.0, 40.0}, {161.3, -59.7}, {98.0, 5.0}};
	private static final double[][] NEBULAE = {{83.82, -5.39}, {270.9, -24.4}, {10.68, 41.27}, {161.3, -59.9}, {56.75, 24.1}};

	private static int ticks;
	private static boolean done;
	private static int view = -1;
	private static int viewTick;
	private static boolean scoping;
	private static boolean frozen;
	private static int zoomDirection = 1;
	private static int zoomAt;
	private static int endingTick;
	private static boolean high;
	private static double[] home = new double[3];
	private static int savedFps;
	private static boolean savedVsync;
	private static boolean savedPause;
	private static InactivityFpsLimit savedInactivity;
	private static SkyLook savedLook;

	private DevPerf() {}

	static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		SkyModel.Sky sky = SkyModel.last();
		if (!SkyPerf.ENABLED || done || player == null || sky == null || minecraft.gameMode == null) {
			return;
		}
		ticks++;
		if (ticks == 60) {
			Options options = minecraft.options;
			savedFps = options.framerateLimit().get();
			savedVsync = options.enableVsync().get();
			savedPause = options.pauseOnLostFocus;
			savedInactivity = options.inactivityFpsLimit().get();
			options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
			options.enableVsync().set(false);
			options.pauseOnLostFocus = false;
			options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
			player.connection.sendCommand("weather clear");
			player.connection.sendCommand("time set " + NEW_MOON_MIDNIGHT);
			player.connection.sendCommand("tick freeze");
			frozen = true;
			if (player.getInventory().findSlotMatchingItem(new ItemStack(Items.SPYGLASS)) < 0) {
				player.connection.sendCommand("give @s minecraft:spyglass");
			}
			// One-off tidy-up: SKYWATCH_DEV_PERF_CLEAR_SPYGLASSES=N removes N spyglasses that earlier runs handed out.
			String clear = System.getenv("SKYWATCH_DEV_PERF_CLEAR_SPYGLASSES");
			if (clear != null && !clear.isBlank()) {
				player.connection.sendCommand("clear @s minecraft:spyglass " + Integer.parseInt(clear.trim()));
			}
			// SKYWATCH_DEV_PERF_LOOK=AUTO|VANILLA|COMPLEMENTARY|OTHER_SHADERS: the Sky look for this run (not saved).
			String look = System.getenv("SKYWATCH_DEV_PERF_LOOK");
			if (look != null && !look.isBlank()) {
				savedLook = RealNightSkyConfig.get().skyLook;
				RealNightSkyConfig.get().skyLook = SkyLook.valueOf(look.trim());
			}
			Runtime runtime = Runtime.getRuntime();
			RealNightSkyClient.LOGGER.info("[perf] start: look {}, pack '{}', window {}x{}, eye Y {}, render distance {}, heap used {} MB of {} MB",
				SkySpriteRenderer.look(), IrisCompat.packName(), minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(),
				String.format(Locale.ROOT, "%.0f", player.getEyeY()), options.getEffectiveRenderDistance(),
				(runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.maxMemory() >> 20);
			return;
		}
		if (ticks == START_TICK - 20) {
			RealNightSkyClient.LOGGER.info("[perf] look in use: {}", SkySpriteRenderer.look());
		}
		if (ticks < START_TICK) {
			return;
		}
		if (view < 0) {
			begin(minecraft, player, sky, 0);
			return;
		}
		if (endingTick > 0) {
			end(minecraft, player, ticks - endingTick);
			return;
		}
		View current = VIEWS[view];
		int t = ticks - viewTick;
		move(minecraft, player, current, t);
		int vanillaFrom = SETTLE_TICKS + MEASURE_TICKS;
		if (t == 10 && current.hand() == Hand.SCOPED) {
			for (int i = 0; i < current.zoomStep(); i++) {
				Spyglass.onScroll(minecraft, 1.0);
			}
			if (current.motion() == Motion.STILL) {
				aim(player, sky, current.target());
			}
		} else if (t == SETTLE_TICKS - 14) {
			SkyPerf.still = true; // hold the twinkle for the picture, so two runs' pictures can be compared
		} else if (t == SETTLE_TICKS - 8) {
			shot(minecraft, current.name().replace(' ', '_'));
		} else if (t == SETTLE_TICKS - 4) {
			SkyPerf.still = false;
		} else if (t == SETTLE_TICKS) {
			SkyPerf.reset();
		} else if (t == vanillaFrom) {
			log(minecraft, player, current, "skywatch");
			RealNightSkyClient.skyMode = RealNightSkyClient.SkyMode.VANILLA;
		} else if (t == vanillaFrom + SWITCH_TICKS) {
			SkyPerf.reset();
		} else if (t == vanillaFrom + SWITCH_TICKS + MEASURE_TICKS) {
			log(minecraft, player, current, "vanilla");
			RealNightSkyClient.skyMode = RealNightSkyClient.SkyMode.SKYWATCH;
			if (view + 1 < VIEWS.length) {
				begin(minecraft, player, sky, view + 1);
			} else {
				endingTick = ticks;
			}
		}
	}

	private static void begin(Minecraft minecraft, LocalPlayer player, SkyModel.Sky sky, int index) {
		view = index;
		viewTick = ticks;
		View next = VIEWS[index];
		SkyPerf.skip = next.skip();
		// A view from high up (the mountaintop bonus): hang there, and come back down afterwards.
		if (next.y() > 0 && !high) {
			home = new double[] {player.getX(), player.getY(), player.getZ()};
			player.connection.sendCommand("effect give @s minecraft:levitation 600 255 true"); // level 255 holds you in place
			player.connection.sendCommand(String.format(Locale.ROOT, "tp @s %.2f %d %.2f", home[0], next.y(), home[2]));
			high = true;
		} else if (next.y() == 0 && high) {
			comeDown(player);
		}
		if (next.running() && frozen) {
			player.connection.sendCommand("tick unfreeze");
			frozen = false;
		}
		if (!next.night()) {
			player.connection.sendCommand("time set 6000");
		}
		// A spyglass in hand, or anything else (switching away from the spyglass also lowers it for good, toggle zoom or not).
		boolean wantSpyglass = next.hand() != Hand.EMPTY;
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < 9; slot++) {
			if (inventory.getItem(slot).is(Items.SPYGLASS) == wantSpyglass) {
				inventory.setSelectedSlot(slot);
				break;
			}
		}
		boolean wantScope = next.hand() == Hand.SCOPED;
		if (wantScope && !scoping) {
			minecraft.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		} else if (!wantScope && scoping) {
			minecraft.gameMode.releaseUsingItem(player);
		}
		scoping = wantScope;
		if (wantScope) {
			for (int i = 0; i < 8; i++) {
				Spyglass.onScroll(minecraft, -1.0); // back to 10× before this view's own zoom
			}
		}
		zoomDirection = 1;
		zoomAt = 0;
		aim(player, sky, next.target());
	}

	/** Per-tick motion while a view runs: a steady pan (new sky every frame), or stepping the zoom up and down. */
	private static void move(Minecraft minecraft, LocalPlayer player, View current, int t) {
		if (current.motion() == Motion.PAN && t > 10) {
			// About a tenth of the view's height per second, as when following something by hand.
			float step = current.hand() == Hand.SCOPED ? 7.0F / (10.0F * Spyglass.ZOOM_STEPS[current.zoomStep()]) / 20.0F * 2.0F : 0.5F;
			player.yRotO = player.getYRot();
			player.setYRot(player.getYRot() + step);
		} else if (current.motion() == Motion.ZOOM_CYCLE && t > 10 && t % 8 == 0) {
			if (zoomAt + zoomDirection < 0 || zoomAt + zoomDirection >= Spyglass.ZOOM_STEPS.length) {
				zoomDirection = -zoomDirection;
			}
			zoomAt += zoomDirection;
			Spyglass.onScroll(minecraft, zoomDirection);
		}
	}

	private static void log(Minecraft minecraft, LocalPlayer player, View current, String mode) {
		RealNightSkyClient.LOGGER.info("[perf] {} {}: {} | game_fps {} scoping {} zoom {} fov {} eye_y {} height {}", current.name(), mode, SkyPerf.report(),
			minecraft.getFps(), player.isScoping(), String.format(Locale.ROOT, "%.1f", SkySpriteRenderer.zoom()),
			String.format(Locale.ROOT, "%.2f", minecraft.gameRenderer.mainCamera().getFov()), String.format(Locale.ROOT, "%.1f", player.getEyeY()),
			String.format(Locale.ROOT, "%.2f", SkySpriteRenderer.heightFactor()));
		if (mode.equals("skywatch")) {
			RealNightSkyClient.LOGGER.info("[perf] {} steps: {}", current.name(), SkyPerf.sections());
		}
	}

	/** After the views: open the journal and the settings screen once each (with a screenshot), to prove they open here. */
	private static void end(Minecraft minecraft, LocalPlayer player, int t) {
		boolean yacl = FabricLoader.getInstance().isModLoaded("yet_another_config_lib_v3");
		switch (t) {
			case 5 -> {
				if (scoping) {
					minecraft.gameMode.releaseUsingItem(player);
					scoping = false;
				}
			}
			case 15 -> DeviceScreen.open(minecraft);
			case 45 -> {
				RealNightSkyClient.LOGGER.info("[perf] journal screen: {}", minecraft.gui.screen());
				shot(minecraft, "journal");
			}
			case 55 -> minecraft.gui.setScreen(null);
			case 60 -> {
				if (yacl) {
					minecraft.gui.setScreen(io.github.elixf7.realnightsky.compat.yacl.RealNightSkyConfigScreen.create(null));
				} else {
					RealNightSkyClient.LOGGER.info("[perf] no YACL: settings screen skipped");
				}
			}
			case 90 -> {
				if (yacl) {
					RealNightSkyClient.LOGGER.info("[perf] settings screen: {}", minecraft.gui.screen());
					shot(minecraft, "settings");
				}
			}
			case 100 -> minecraft.gui.setScreen(null);
			// Back to night, then the things that throw our GPU buffers away: a resource reload (F3+T), and with Iris
			// the shader pack switched off and on again. After each, the sky must still be drawn.
			case 110 -> {
				player.connection.sendCommand("time set " + NEW_MOON_MIDNIGHT);
				player.connection.sendCommand("tick freeze");
				frozen = true;
				SkyModel.Sky sky = SkyModel.last();
				if (sky != null) {
					aim(player, sky, "milkyway");
				}
			}
			case 150 -> check(minecraft, "before-reload");
			case 160 -> minecraft.reloadResourcePacks();
			case 420 -> check(minecraft, "after-reload");
			case 430 -> {
				if (FabricLoader.getInstance().isModLoaded("iris")) {
					shadersWereOn = IrisToggle.enabled();
					IrisToggle.set(!shadersWereOn);
				}
			}
			case 630 -> {
				if (FabricLoader.getInstance().isModLoaded("iris")) {
					check(minecraft, shadersWereOn ? "shaders-switched-off" : "shaders-switched-on");
					IrisToggle.set(shadersWereOn);
				}
			}
			case 830 -> {
				if (FabricLoader.getInstance().isModLoaded("iris")) {
					check(minecraft, "shaders-switched-back");
				}
			}
			case 840 -> finish(minecraft, player);
			default -> {
			}
		}
		if (t == 140 || t == 410 || t == 620 || t == 820) {
			SkyPerf.still = true;
			SkyPerf.reset();
		}
	}

	private static boolean shadersWereOn;

	/** Only loaded when Iris is present. */
	private static final class IrisToggle {
		static boolean enabled() {
			return net.irisshaders.iris.api.v0.IrisApi.getInstance().getConfig().areShadersEnabled();
		}

		static void set(boolean on) {
			net.irisshaders.iris.api.v0.IrisApi.getInstance().getConfig().setShadersEnabledAndApply(on);
		}
	}

	/** A picture and a line saying whether the sky is being drawn (draw calls per frame over the last half second). */
	private static void check(Minecraft minecraft, String name) {
		RealNightSkyClient.LOGGER.info("[perf] check {}: look {}, pack '{}', {}", name, SkySpriteRenderer.look(), IrisCompat.packName(), SkyPerf.report());
		shot(minecraft, name);
		SkyPerf.still = false;
	}

	/** Saves {@code run/screenshots/perf-<name>.png}. */
	private static void shot(Minecraft minecraft, String name) {
		Screenshot.grab(minecraft.gameDirectory, "perf-" + name + ".png", minecraft.gameRenderer.mainRenderTarget(), 1, message -> {});
		RealNightSkyClient.LOGGER.info("[perf] shot {}", name);
	}

	private static void comeDown(LocalPlayer player) {
		player.connection.sendCommand("effect clear @s minecraft:levitation");
		player.connection.sendCommand(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", home[0], home[1], home[2]));
		high = false;
	}

	private static void finish(Minecraft minecraft, LocalPlayer player) {
		if (high) {
			comeDown(player);
		}
		Options options = minecraft.options;
		options.framerateLimit().set(savedFps);
		options.enableVsync().set(savedVsync);
		options.pauseOnLostFocus = savedPause;
		options.inactivityFpsLimit().set(savedInactivity);
		if (savedLook != null) {
			RealNightSkyConfig.get().skyLook = savedLook;
		}
		if (frozen) {
			player.connection.sendCommand("tick unfreeze");
		}
		Runtime runtime = Runtime.getRuntime();
		RealNightSkyClient.LOGGER.info("[perf] done: heap used {} MB; slowest prepare since launch {}", (runtime.totalMemory() - runtime.freeMemory()) >> 20,
			SkyPerf.worstPrepare());
		done = true;
		minecraft.stop();
	}

	private static void aim(LocalPlayer player, SkyModel.Sky sky, String target) {
		float yaw = player.getYRot();
		float pitch;
		switch (target) {
			case "zenith" -> pitch = -89.0F;
			case "horizon" -> pitch = -12.0F;
			default -> {
				double[] best = null;
				for (double[] place : target.equals("milkyway") ? MILKY_WAY : NEBULAE) {
					double ra = Math.toRadians(place[0]), dec = Math.toRadians(place[1]);
					double[] w = sky.equatorialToWorld().apply(Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec));
					if (best == null || w[1] > best[1]) {
						best = w;
					}
				}
				yaw = (float) Math.toDegrees(Math.atan2(-best[0], best[2]));
				pitch = (float) -Math.toDegrees(Math.asin(best[1]));
				RealNightSkyClient.LOGGER.info("[perf] aim {}: altitude {}°", target, String.format(Locale.ROOT, "%.1f", -pitch));
			}
		}
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.yRotO = yaw;
		player.xRotO = pitch;
	}
}
