package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Journal;
import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.SolarSystem.Moon;
import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.learn.ObservingNight;
import io.github.elixf7.realnightsky.learn.ObservingNight.Phase;
import io.github.elixf7.realnightsky.learn.Progress;
import io.github.elixf7.realnightsky.learn.SkyAchievement;
import io.github.elixf7.realnightsky.learn.SkyIds;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.render.DeepSkyRenderer;
import io.github.elixf7.realnightsky.render.PlanetRenderer;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** Awards challenges from the objects the player is actually observing. */
public final class SkyAchievements {
	private static final List<Moon> JUPITER_MOONS = moonsOf(Planet.JUPITER);
	private static final List<Moon> SATURN_MOONS = moonsOf(Planet.SATURN);
	private static final List<Planet> PLANETS = List.of(Planet.MERCURY, Planet.VENUS, Planet.MARS,
		Planet.JUPITER, Planet.SATURN, Planet.URANUS, Planet.NEPTUNE);
	private static final int SHELIAK = 92420, SULAFAT = 93194;
	private static final long HOP_TICKS = 600;
	private static final double CLOSE_PASS_COS = Math.cos(Math.toRadians(3));
	private static @Nullable ClientLevel session;
	private static @Nullable Progress sessionProgress;
	private static ObservingNight night = new ObservingNight();
	private static long hopSheliak = Long.MIN_VALUE, hopSulafat = Long.MIN_VALUE;
	private static long priorJupiterTick = Long.MIN_VALUE;
	private static final EnumSet<Moon> hidden = EnumSet.noneOf(Moon.class);

	private SkyAchievements() {}

	public static void resetSession() {
		session = null;
		sessionProgress = null;
		night = new ObservingNight();
		hopSheliak = hopSulafat = Long.MIN_VALUE;
		clearJupiterWatch();
	}

	public static void tick(Minecraft minecraft) {
		var config = RealNightSkyConfig.get();
		var progress = Journal.progress();
		if (!config.achievementsEnabled || minecraft.level == null) {
			if (session != null) {
				resetSession();
			}
			return;
		}
		if (minecraft.level != session || progress != sessionProgress) {
			resetSession();
			session = minecraft.level;
			sessionProgress = progress;
		}
		var player = minecraft.player;
		var sky = SkyModel.last();
		Object target = Spyglass.currentTarget();
		if (player == null || !player.isScoping() || sky == null || target == null
			|| !minecraft.options.getCameraType().isFirstPerson() || minecraft.gui.screen() != null) {
			clearJupiterWatch();
			return;
		}
		var lens = new Lens(minecraft);
		if (!lens.shows(target)) {
			clearJupiterWatch();
			return;
		}
		long ticks = sky.clockTicks();
		if (night.advance(ticks, sky.julianDay())) {
			hopSheliak = hopSulafat = Long.MIN_VALUE;
			clearJupiterWatch();
		}
		String id = Journal.idOf(target);
		if (id != null) {
			night.observe(id, ObservingNight.phase(sky.sunAngle()));
		}
		if (target instanceof Integer && id != null) {
			if (SkyIds.hip(id) == SHELIAK) {
				hopSheliak = ticks;
			} else if (SkyIds.hip(id) == SULAFAT) {
				hopSulafat = ticks;
			}
		}
		var solar = Planetarium.snapshot();
		boolean reappeared = watchJupiter(lens, target, solar, ticks);
		var zoom = SkySpriteRenderer.zoom();
		for (SkyAchievement badge : SkyAchievement.ACTIVE) {
			if (!progress.unlocked(badge.id) && qualifies(badge, target, lens, solar, ticks, zoom, reappeared)) {
				award(minecraft, badge, config);
			}
		}
	}

	private static boolean qualifies(SkyAchievement badge, Object target, Lens lens, SolarSystem.@Nullable Snapshot solar,
			long ticks, float zoom, boolean reappeared) {
		return switch (badge) {
			case ICE_AND_FIRE -> (target == Moon.IO || target == Moon.EUROPA) && lens.shows(Moon.IO) && lens.shows(Moon.EUROPA);
			case JUPITER_AND_COMPANY -> target == Planet.JUPITER && framedOnBothSides(lens, Planet.JUPITER, JUPITER_MOONS, true);
			case OUT_OF_THE_SHADOWS -> reappeared;
			case DOUBLE_FEATURE -> target == Planet.JUPITER && zoom >= 39.9F && PlanetRenderer.showsPicture(Planet.JUPITER)
				&& solar != null && SkyAchievement.doubleShadow(solar);
			case A_MOON_ON_EITHER_SIDE -> target == Planet.SATURN && framedOnBothSides(lens, Planet.SATURN, SATURN_MOONS, false);
			case THE_PLANET_THAT_WASNT -> (target == Planet.SATURN || isDeep(target, "c55"))
				&& night.seen("planet:saturn") && night.seen("dso:c55");
			case SIX_AROUND_SATURN -> target instanceof Moon moon && moon.planet == Planet.SATURN
				&& SATURN_MOONS.stream().allMatch(m -> night.seen(SkyIds.moon(m.id)));
			case THE_BACKWARD_MOON -> target == Moon.TRITON;
			case THE_MORNING_AFTER -> (target == Planet.VENUS || target == Planet.MERCURY)
				&& (seenTwilight(Planet.VENUS, Planet.MERCURY) || seenTwilight(Planet.MERCURY, Planet.VENUS));
			case A_PLANET_CRASHES_THE_PARTY -> solar != null && closeToPleiades(lens, target, solar);
			case TALE_OF_A_TAIL -> {
				var comet = target instanceof SmallBody body && body.kind == SmallBody.Kind.COMET ? PlanetRenderer.shown(body) : null;
				yield comet != null && comet.tailWorldDir() != null && Double.isFinite(lens.x(comet.tailWorldDir()));
			}
			case DUSK_TILL_DAWN -> target instanceof Planet && PLANETS.stream().allMatch(p -> night.seen(SkyIds.planet(p.id)));
			case SMOKE_SIGNALS -> isDeep(target, "m57") && recentHop(hopSheliak, ticks) && recentHop(hopSulafat, ticks);
			case AN_OWL_ON_A_SURFBOARD -> (isDeep(target, "m97") || isDeep(target, "m108"))
				&& lens.showsDeep("m97") && lens.showsDeep("m108");
			case ANDROMEDA_AND_GUESTS -> (isDeep(target, "m31") || isDeep(target, "m32") || isDeep(target, "m110"))
				&& lens.showsDeep("m31") && lens.showsDeep("m32") && lens.showsDeep("m110");
			case THROUGH_THE_VEIL -> isDeep(target, "c33");
			default -> false;
		};
	}

	private static boolean seenTwilight(Planet dusk, Planet dawn) {
		return night.seen(SkyIds.planet(dusk.id), Phase.DUSK) && night.seen(SkyIds.planet(dawn.id), Phase.DAWN);
	}

	private static boolean recentHop(long when, long now) {
		return when != Long.MIN_VALUE && now >= when && now - when <= HOP_TICKS;
	}

	private static boolean isDeep(Object target, String id) {
		return target instanceof DeepSkyCatalog.Entry entry && entry.id().equals(id);
	}

	private static boolean closeToPleiades(Lens lens, Object target, SolarSystem.Snapshot solar) {
		if (!(target instanceof Planet) && !isDeep(target, "m45")) {
			return false;
		}
		var catalog = SkyData.deepSky();
		var cluster = catalog == null ? null : catalog.byId("m45");
		if (cluster == null || !lens.shows(cluster)) {
			return false;
		}
		double[] direction = cluster.direction();
		for (var view : solar.planets()) {
			if ((target == view.planet() || target == cluster) && lens.shows(view.planet())) {
				var p = view.direction();
				if (p[0] * direction[0] + p[1] * direction[1] + p[2] * direction[2] >= CLOSE_PASS_COS) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean framedOnBothSides(Lens lens, Planet planet, List<Moon> moons, boolean all) {
		double center = lens.position(planet);
		boolean left = false, right = false;
		for (Moon moon : moons) {
			double x = lens.position(moon);
			if (all && !Double.isFinite(x)) {
				return false;
			}
			left |= x < center;
			right |= x > center;
		}
		return left && right;
	}

	private static List<Moon> moonsOf(Planet planet) {
		return java.util.Arrays.stream(Moon.values()).filter(moon -> moon.planet == planet).toList();
	}

	private static boolean watchJupiter(Lens lens, Object selected, SolarSystem.@Nullable Snapshot solar, long ticks) {
		if (solar == null || selected != Planet.JUPITER || !PlanetRenderer.showsPicture(Planet.JUPITER)) {
			clearJupiterWatch();
			return false;
		}
		boolean continuous = priorJupiterTick != Long.MIN_VALUE && ticks >= priorJupiterTick && ticks - priorJupiterTick < 100;
		boolean reappeared = false;
		for (var view : solar.moons()) {
			Moon moon = view.moon();
			if (moon.planet != Planet.JUPITER) {
				continue;
			}
			if (view.hidden()) {
				hidden.add(moon);
			} else if (hidden.contains(moon)) {
				if (continuous && lens.shows(moon)) {
					reappeared = true;
				}
				if (!continuous || PlanetRenderer.shown(moon) != null) {
					hidden.remove(moon);
				}
			}
		}
		priorJupiterTick = ticks;
		return reappeared;
	}

	private static void clearJupiterWatch() {
		hidden.clear();
		priorJupiterTick = Long.MIN_VALUE;
	}

	private record Lens(Minecraft minecraft, Matrix4f projection, int width, int height) {
		Lens(Minecraft minecraft) {
			this(minecraft, minecraft.gameRenderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f()),
				minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		}

		boolean showsDeep(String id) {
			var catalog = SkyData.deepSky();
			var entry = catalog == null ? null : catalog.byId(id);
			return entry != null && shows(entry);
		}

		boolean shows(Object target) {
			return Double.isFinite(position(target));
		}

		double position(Object target) {
			if (target instanceof DeepSkyCatalog.Entry entry) {
				var drawn = DeepSkyRenderer.shown(entry);
				return drawn == null ? Double.NaN : x(drawn.worldDir());
			}
			if (target instanceof Integer) {
				double[] star = Spyglass.selectedWorldDirection();
				return star == null ? Double.NaN : x(star);
			}
			if (target instanceof Planet planet && !PlanetRenderer.showsPicture(planet)) {
				return Double.NaN;
			}
			var drawn = PlanetRenderer.shown(target);
			return drawn == null ? Double.NaN : x(drawn.worldDir());
		}

		double x(double[] direction) {
			double[] world = SkyModel.toThisFrame(minecraft, direction);
			if (world[1] <= 0) {
				return Double.NaN;
			}
			Vector4f clip = projection.transform(new Vector4f((float) world[0], (float) world[1], (float) world[2], 1));
			if (clip.w <= 0) {
				return Double.NaN;
			}
			float x = (clip.x / clip.w + 1) * width / 2;
			float y = (1 - clip.y / clip.w) * height / 2;
			return ScopeOverlay.contains(width, height, x, y, 0) ? x : Double.NaN;
		}
	}

	private static void award(Minecraft minecraft, SkyAchievement achievement, RealNightSkyConfig config) {
		if (Journal.progress().unlock(achievement.id)) {
			Journal.save();
			if (config.achievementToasts) {
				minecraft.gui.toastManager().addToast(new ObservingToast(achievement, config.achievementFanfare));
			}
		}
	}

	/** Uses the game's normal toast queue, display multiplier and advancement background. */
	private static final class ObservingToast implements Toast {
		private final SkyAchievement achievement;
		private final boolean fanfare;
		private Visibility wanted = Visibility.SHOW;

		ObservingToast(SkyAchievement achievement, boolean fanfare) {
			this.achievement = achievement;
			this.fanfare = fanfare;
		}

		@Override
		public Visibility getWantedVisibility() {
			return wanted;
		}

		@Override
		public void update(ToastManager manager, long fullyVisibleForMs) {
			if (fullyVisibleForMs >= AdvancementToast.DISPLAY_TIME * manager.getNotificationDisplayTimeMultiplier()) {
				wanted = Visibility.HIDE;
			}
		}

		@Override
		public @Nullable SoundEvent getSoundEvent() {
			return !fanfare ? null : switch (achievement.tier) {
				case RARE -> SoundEvents.AMETHYST_BLOCK_CHIME;
				case EPIC -> SoundEvents.PLAYER_LEVELUP;
				case LEGENDARY -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
			};
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long fullyVisibleForMs) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("toast/advancement"), 0, 0, width(), height());
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RealNightSkyClient.id(achievement.sprite()), 8, 8, 16, 16);
			var label = Component.translatable("realnightsky.achievement.unlocked", Component.translatable(achievement.tier.nameKey()));
			graphics.text(font, label, 30, 7, achievement.tier.color, false);
			var lines = font.split(Component.translatable(achievement.titleKey()), width() - 34);
			int y = lines.size() > 1 ? 15 : 18;
			for (FormattedCharSequence line : lines.subList(0, Math.min(2, lines.size()))) {
				graphics.text(font, line, 30, y, 0xFFFFFFFF, false);
				y += 8;
			}
		}
	}
}
