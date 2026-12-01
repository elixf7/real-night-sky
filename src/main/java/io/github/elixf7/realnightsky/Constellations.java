package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.ConstellationPicker;
import io.github.elixf7.realnightsky.astro.ImageProjection;
import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.config.ConstellationScope;
import io.github.elixf7.realnightsky.config.ConstellationStyle;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.ConstellationArt;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import io.github.elixf7.realnightsky.render.ConstellationDrawIn;
import io.github.elixf7.realnightsky.render.ConstellationVisibility;
import java.io.IOException;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Glue between the game and the constellation code (Phase 6): the figures and their art, which ones are showing,
 * their animations, and click-to-name.
 *
 * Plain idea: every frame we check the player's hands and where the crosshair points. By default only the
 * constellation nearest the crosshair shows (playtest, 2026-11-24); each figure fades on its own, its lines draw
 * themselves in from the star nearest the crosshair, and its pixel art follows. A left-click at open sky with a
 * spyglass in hand names the figure and brightens it for a moment. Names never float on the sky, and nothing is
 * named through the scope (vanilla ignores left-clicks while scoped).
 */
public final class Constellations {
	/** Constellations count as "showing" for clicks once the frame's sky level passes this (night and dusk). */
	private static final float CLICKABLE_LEVEL = 0.25F;
	/** A figure counts as showing for a click once its own fade passes this. */
	private static final float CLICKABLE_FADE = 0.5F;
	/** The sky level is only trusted this long after the sky last drew (e.g. not after leaving the Overworld). */
	private static final long FRESH_NANOS = 250_000_000L;
	/** Crosshair must be at least this high (sine of altitude): no naming while staring at the ground. */
	private static final double MIN_LOOK_UP = Math.sin(Math.toRadians(-5.0));

	private static @Nullable ConstellationCatalog catalog;
	private static boolean catalogFailed;
	/** Art per constellation (null where there's none), loaded with the catalog. */
	private static ConstellationArt.@Nullable Entry[] art = new ConstellationArt.Entry[0];
	private static @Nullable ImageProjection[] artProjection = new ImageProjection[0];

	/** Per-figure state: show/hide fade, seconds since it started appearing, length of its draw-in. */
	private static float[] fade = new float[0];
	private static float[] age = new float[0];
	private static float[] drawSeconds = new float[0];
	private static @Nullable ConstellationDrawIn drawIn;
	private static double[] angles = new double[0];
	/** The figure near the crosshair, or -1. */
	private static int focused = -1;
	/** Whether any figure was showing or fading after the last update. */
	private static boolean fading;
	private static long lastUpdateNanos;
	private static float skyLevel;
	private static long skyLevelNanos;
	private static int picked = -1;
	private static long pickedNanos;
	/** Two clicks on the same figure this close together open its card (Phase 7). */
	private static final long DOUBLE_CLICK_NANOS = 350_000_000L;
	private static int lastClickFigure = -1;
	private static long lastClickNanos;
	/** The figure whose constellation card is open, or -1. */
	private static int openCard = -1;

	private Constellations() {}

	/** The figures, loaded on first use; null (logged once) if they can't load. */
	public static @Nullable ConstellationCatalog catalog() {
		if (catalog == null && !catalogFailed) {
			try {
				ConstellationCatalog figures = ConstellationCatalog.loadBundled();
				int count = figures.count();
				fade = new float[count];
				age = new float[count];
				drawSeconds = new float[count];
				angles = new double[count];
				drawIn = new ConstellationDrawIn(figures.segments);
				art = new ConstellationArt.Entry[count];
				artProjection = new ImageProjection[count];
				int illustrated = 0;
				try {
					for (ConstellationArt.Entry entry : ConstellationArt.loadBundled().entries) {
						int c = figures.indexOf(entry.abbreviation());
						if (c >= 0) {
							art[c] = entry;
							artProjection[c] = new ImageProjection(entry.u(), entry.v(), entry.stars());
							illustrated++;
						}
					}
				} catch (IOException | RuntimeException e) {
					RealNightSkyClient.LOGGER.error("Couldn't load the constellation art; drawing lines only", e);
				}
				catalog = figures;
				RealNightSkyClient.LOGGER.info("Loaded {} constellations ({} lines, {} with art)", count, figures.segments, illustrated);
			} catch (IOException | RuntimeException e) {
				catalogFailed = true;
				RealNightSkyClient.LOGGER.error("Couldn't load the constellation figures; Real Night Sky will draw no constellations", e);
			}
		}
		return catalog;
	}

	/**
	 * Once per frame, before drawing: works out which figures should show, moves each one's fade, and starts
	 * draw-in animations for figures that are appearing.
	 *
	 * @param equatorialToWorld this frame's sky orientation
	 */
	public static void update(Minecraft minecraft, Mat3 equatorialToWorld) {
		ConstellationCatalog figures = catalog();
		long now = System.nanoTime();
		float dt = lastUpdateNanos == 0 ? 0.0F : Math.min(0.25F, (now - lastUpdateNanos) / 1.0e9F);
		lastUpdateNanos = now;
		if (figures == null || drawIn == null) {
			return;
		}
		RealNightSkyConfig config = RealNightSkyConfig.get();
		LocalPlayer player = minecraft.player;
		boolean holding = player != null && player.isHolding(Items.SPYGLASS);
		boolean scoping = player != null && player.isScoping();
		boolean wanted = ConstellationVisibility.wanted(config.constellationStyle, holding, scoping,
			config.constellationsWithoutSpyglass, config.constellationsInSpyglass);
		if (!wanted && !fading) {
			// Nothing is showing and nothing can start to (no spyglass in hand, say): skip working out which figure is
			// nearest the crosshair. The next time one is wanted, the nearest is picked afresh.
			focused = -1;
			return;
		}

		// Crosshair and "up" in the catalog frame (world axes: +X east, +Y up, +Z south).
		Vector3fc look = minecraft.gameRenderer.mainCamera().forwardVector();
		Mat3 toCatalog = equatorialToWorld.transpose();
		double[] direction = toCatalog.apply(look.x(), look.y(), look.z());
		double[] up = toCatalog.apply(0.0, 1.0, 0.0);
		ConstellationPicker.angles(figures, direction, up, angles);
		focused = ConstellationVisibility.focus(focused, angles, radius(), Math.toRadians(ConstellationVisibility.FOCUS_MARGIN_DEGREES));

		boolean all = config.constellationScope == ConstellationScope.ALL;
		fading = false;
		for (int c = 0; c < figures.count(); c++) {
			boolean target = wanted && (all || c == focused);
			if (target && fade[c] == 0.0F) {
				drawSeconds[c] = drawIn.plan(figures, c, nearestStar(figures, c, direction));
				age[c] = 0.0F;
			}
			if (target || fade[c] > 0.0F) {
				age[c] += dt;
			}
			fade[c] = ConstellationVisibility.approach(fade[c], target, dt);
			fading |= fade[c] > 0.0F;
		}
	}

	/** Show/pick radius, radians. */
	private static double radius() {
		return Math.toRadians(ConstellationPicker.DEFAULT_RADIUS_DEGREES);
	}

	/** The figure's star nearest direction d (its draw-in starts there). */
	private static int nearestStar(ConstellationCatalog figures, int c, double[] d) {
		int best = figures.ahip[figures.first[c]];
		double bestDot = -2;
		for (int s = figures.first[c]; s < figures.first[c + 1]; s++) {
			double da = d[0] * figures.ax[s] + d[1] * figures.ay[s] + d[2] * figures.az[s];
			double db = d[0] * figures.bx[s] + d[1] * figures.by[s] + d[2] * figures.bz[s];
			if (da > bestDot) {
				bestDot = da;
				best = figures.ahip[s];
			}
			if (db > bestDot) {
				bestDot = db;
				best = figures.bhip[s];
			}
		}
		return best;
	}

	/** Figure c's show/hide fade, 0..1. */
	public static float fade(int c) {
		return c < fade.length ? fade[c] : 0.0F;
	}

	/** How much of segment s (of figure c) is drawn right now, 0..1. */
	public static float lineProgress(int c, int s) {
		return drawIn == null ? 1.0F : drawIn.progress(s, age[c]);
	}

	/** Whether segment s grows from its B end. */
	public static boolean lineFromB(int s) {
		return drawIn != null && drawIn.fromB[s];
	}

	/** How much of figure c's art shows right now, 0..1 (0 if it has none or the style has no art). */
	public static float artFactor(int c) {
		ConstellationStyle style = RealNightSkyConfig.get().constellationStyle;
		if (c >= art.length || art[c] == null || !style.art()) {
			return 0.0F;
		}
		return ConstellationVisibility.artFactor(fade[c], age[c], drawSeconds[c], style.lines());
	}

	/** Figure c's art, or null. */
	public static ConstellationArt.@Nullable Entry art(int c) {
		return c < art.length ? art[c] : null;
	}

	/** Figure c's art placement on the sky, or null. */
	public static @Nullable ImageProjection artProjection(int c) {
		return c < artProjection.length ? artProjection[c] : null;
	}

	/** Called by the renderer with this frame's sky level for constellations (night × dusk). */
	public static void drewSky(float level) {
		skyLevel = level;
		skyLevelNanos = System.nanoTime();
	}

	/** The figure named by the last click, or -1. */
	public static int picked() {
		return picked;
	}

	/** Strength of the click highlight right now, 0..1. */
	public static float highlight() {
		return picked < 0 ? 0.0F : ConstellationVisibility.highlight((System.nanoTime() - pickedNanos) / 1.0e9F);
	}

	/**
	 * Left-click hook (start of vanilla's attack). Names a figure if a spyglass is in either hand, constellations
	 * are showing, and the crosshair hits nothing in reach: the one showing near the crosshair, or (showing all)
	 * the nearest within the pick radius. Never interferes with the attack itself.
	 */
	public static void onAttack(Minecraft minecraft) {
		openCard = -1; // any click closes an open constellation card
		LocalPlayer player = minecraft.player;
		HitResult hit = minecraft.hitResult;
		ConstellationCatalog figures = catalog;
		SkyModel.Sky sky = SkyModel.last();
		if (player == null || figures == null || sky == null || player.isSpectator() || !player.isHolding(Items.SPYGLASS)
			|| hit == null || hit.getType() != HitResult.Type.MISS
			|| skyLevel < CLICKABLE_LEVEL || System.nanoTime() - skyLevelNanos > FRESH_NANOS) {
			return;
		}
		Vector3fc look = minecraft.gameRenderer.mainCamera().forwardVector();
		if (look.y() < MIN_LOOK_UP) {
			return;
		}
		// Phase 8: a click on a planet selects it instead of naming the constellation behind it.
		if (Spyglass.onHoldingClick(minecraft)) {
			lastClickFigure = -1;
			return;
		}
		int c;
		if (RealNightSkyConfig.get().constellationScope == ConstellationScope.NEAR_CROSSHAIR) {
			c = focused;
		} else {
			Mat3 toCatalog = sky.equatorialToWorld().transpose();
			c = ConstellationPicker.pick(figures, toCatalog.apply(look.x(), look.y(), look.z()), toCatalog.apply(0.0, 1.0, 0.0), radius());
		}
		if (c < 0 || fade[c] < CLICKABLE_FADE) {
			lastClickFigure = -1;
			return;
		}
		long now = System.nanoTime();
		picked = c;
		pickedNanos = now;
		player.sendOverlayMessage(Component.translatable("realnightsky.constellation." + figures.abbreviation[c]).withStyle(ChatFormatting.AQUA));
		Journal.found(minecraft, figures.abbreviation[c]); // named: it goes in the journal (Phase 10)
		if (c == lastClickFigure && now - lastClickNanos <= DOUBLE_CLICK_NANOS) {
			openCard = c;
			lastClickFigure = -1;
		} else {
			lastClickFigure = c;
			lastClickNanos = now;
		}
	}

	/** The open constellation card's abbreviation ("Ori"), or null. */
	public static @Nullable String openCard() {
		ConstellationCatalog figures = catalog;
		return openCard < 0 || figures == null ? null : figures.abbreviation[openCard];
	}

	/** Every client tick: the card belongs to the spyglass in hand, so raising it to your eye or putting it away closes it. */
	public static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (openCard >= 0 && (player == null || !player.isHolding(Items.SPYGLASS) || player.isScoping())) {
			openCard = -1;
		}
	}

	/** How many figures have at least one star above the horizon (for /nightsky). */
	public static int aboveHorizon(Mat3 equatorialToWorld) {
		ConstellationCatalog figures = catalog();
		if (figures == null) {
			return 0;
		}
		int count = 0;
		for (int c = 0; c < figures.count(); c++) {
			for (int s = figures.first[c]; s < figures.first[c + 1]; s++) {
				if (equatorialToWorld.apply(1, figures.ax[s], figures.ay[s], figures.az[s]) > 0
					|| equatorialToWorld.apply(1, figures.bx[s], figures.by[s], figures.bz[s]) > 0) {
					count++;
					break;
				}
			}
		}
		return count;
	}
}
