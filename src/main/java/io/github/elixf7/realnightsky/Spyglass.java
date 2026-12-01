package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SkyTracking;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.astro.StarIndex;
import io.github.elixf7.realnightsky.astro.StarPicker;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.hud.VisitorMarkers;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.DarkNebulaCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.render.DeepSkyRenderer;
import io.github.elixf7.realnightsky.render.PlanetRenderer;
import io.github.elixf7.realnightsky.render.ScopeMagnification;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.time.Year;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Glue for "click a star through the spyglass" (Phase 7).
 *
 * Plain idea: nothing is labeled until you ask. A left-click while looking through the spyglass picks the star
 * nearest the crosshair (bright stars win ties, see {@link StarPicker}); it gets a marker and an info card, and a
 * soft chime if it has a name. Clicking empty sky clears it, clicking another star switches, and lowering the
 * spyglass closes it (playtest, 2026-11-24: one label and one card at a time). Vanilla throws away left-clicks while
 * scoped, so this takes nothing from normal play.
 */
public final class Spyglass {
	/** Stars only count as clickable once the sky is dark enough to show them. */
	private static final float MIN_NIGHT = 0.2F;

	private static int selected = -1;
	/** The picked deeper star (Phase 13: index into {@link SkyData#deepStars()}), or -1. */
	private static int selectedDeeper = -1;
	private static StarDescriber.@Nullable Card card;
	/**
	 * Planet mode (playtest, 2026-11-24: "planets are so hard to find"): clicking any planet selects them all. Every
	 * planet in view gets brackets and its name; the card and path follow the one nearest the crosshair
	 * ({@link #selectedPlanet}, updated every tick).
	 */
	private static boolean planetMode;
	private static SolarSystem.@Nullable Planet selectedPlanet;
	/** Planets closer than this count as a conjunction (they get their own card). */
	public static final double CONJUNCTION_RADIANS = Math.toRadians(3.0);
	private static SolarSystem.@Nullable Moon selectedMoon;
	/**
	 * The selected nebula, cluster or galaxy (Phase 9). Naked-eye ones behave like planets (stay selected while the
	 * spyglass is in hand); the rest like stars (lowering the spyglass clears them). One at a time (playtest, 2026-11-25).
	 */
	private static DeepSkyCatalog.@Nullable Entry selectedDeepSky;
	/** An asteroid, comet or spacecraft (Phase 17): picked through the spyglass only, like a moon. */
	private static io.github.elixf7.realnightsky.astro.@Nullable SmallBody selectedVisitor;
	/** A click must land within this many screen pixels (1440p) of a small deep-sky picture's center. */
	private static final double DEEP_SKY_PICK_PIXELS = 14.0;

	/** Scroll zoom on top of vanilla's 10× (D2; 60× and 80× added in Phase 13, D-023): 10×, 15×, 25×, 40×, 60×, 80×. */
	static final float[] ZOOM_STEPS = {1.0F, 1.5F, 2.5F, 4.0F, 6.0F, 8.0F};
	/** Extra zoom above which the sky is tracked while something is selected (40× in all). */
	static final float AUTO_TRACK_ABOVE = 4.05F;
	/** Seconds for the zoom to ease most of the way to a new step. */
	private static final float ZOOM_EASE_SECONDS = 0.08F;
	/** Zoom mods also take the scroll wheel and FOV; when one is loaded, Real Night Sky's scroll zoom stays out of the way. */
	private static final boolean OTHER_ZOOM_MOD = java.util.stream.Stream.of(
			"zoomify", "ok_zoomer", "spyglass_improvements", "spyglass-improvements", "logical_zoom", "wi_zoom")
		.anyMatch(net.fabricmc.loader.api.FabricLoader.getInstance()::isModLoaded);
	private static int zoomStep;
	private static float extraZoom = 1.0F;
	private static double scrollAccumulator;
	private static long lastZoomNanos;

	private Spyglass() {}

	/**
	 * Scroll while scoped (D2): steps the extra zoom instead of switching hotbar slots.
	 *
	 * @return true if the scroll was used (vanilla shouldn't also change the slot)
	 */
	public static boolean onScroll(Minecraft minecraft, double amount) {
		LocalPlayer player = minecraft.player;
		if (!RealNightSkyConfig.get().scrollZoom || OTHER_ZOOM_MOD || player == null || !player.isScoping() || player.isSpectator()) {
			return false;
		}
		scrollAccumulator += amount;
		int top = topZoomStep(RealNightSkyConfig.get().maxZoom);
		while (scrollAccumulator >= 1.0) {
			zoomStep = Math.min(top, zoomStep + 1);
			scrollAccumulator -= 1.0;
		}
		while (scrollAccumulator <= -1.0) {
			zoomStep = Math.max(0, zoomStep - 1);
			scrollAccumulator += 1.0;
		}
		return true;
	}

	/**
	 * The extra zoom right now (≥ 1), eased toward the current step; back to 1 when not scoped. Called once per
	 * frame from the camera's FOV calculation.
	 */
	public static float extraZoom(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		boolean scoping = player != null && player.isScoping() && RealNightSkyConfig.get().scrollZoom;
		if (!scoping) {
			zoomStep = 0;
			scrollAccumulator = 0.0;
		}
		zoomStep = Math.min(zoomStep, topZoomStep(RealNightSkyConfig.get().maxZoom)); // the setting may have been lowered
		long now = System.nanoTime();
		float dt = lastZoomNanos == 0 ? 0.0F : Math.min(0.25F, (now - lastZoomNanos) / 1.0e9F);
		lastZoomNanos = now;
		float target = ZOOM_STEPS[zoomStep];
		extraZoom += (target - extraZoom) * (1.0F - (float) Math.exp(-dt / ZOOM_EASE_SECONDS));
		if (Math.abs(target - extraZoom) < 0.001F) {
			extraZoom = target;
		}
		return extraZoom;
	}

	/** Index of the highest zoom step allowed by the "Maximum zoom" setting (40, 60 or 80 ×). */
	static int topZoomStep(int maxZoom) {
		float extra = maxZoom / ScopeMagnification.SPYGLASS_ZOOM;
		int top = 0;
		while (top + 1 < ZOOM_STEPS.length && ZOOM_STEPS[top + 1] <= extra + 0.001F) {
			top++;
		}
		return top;
	}

	/** The extra zoom as last computed (for mouse speed). */
	public static float currentExtraZoom() {
		return extraZoom;
	}

	/** The picked star's catalog index, or -1. */
	public static int selected() {
		return selected;
	}

	/** The picked star's card, or null. */
	public static StarDescriber.@Nullable Card card() {
		return card;
	}

	/** The selected deep-sky object (Phase 9), or null. */
	public static DeepSkyCatalog.@Nullable Entry selectedDeepSky() {
		return selectedDeepSky;
	}

	/** The selected planet (Phase 8), or null. */
	public static SolarSystem.@Nullable Planet selectedPlanet() {
		return selectedPlanet;
	}

	/** The selected moon (Phase 8), or null. */
	/** The selected asteroid, comet or spacecraft (Phase 17), or null. */
	public static io.github.elixf7.realnightsky.astro.@Nullable SmallBody selectedVisitor() {
		return selectedVisitor;
	}

	public static SolarSystem.@Nullable Moon selectedMoon() {
		return selectedMoon;
	}

	// ---------------------------------------------------------------- toggle zoom

	/** The spyglass is raised by a toggle: keep it up after the right button is released. */
	private static boolean toggleHeld;
	/** After a toggle lowers the spyglass, ignore the use button until it's let go (else it raises again at once). */
	private static boolean waitForRelease;
	private static net.minecraft.world.InteractionHand toggleHand = net.minecraft.world.InteractionHand.MAIN_HAND;

	/**
	 * Toggle zoom (playtest, 2026-11-25): right-click raises the spyglass and it stays up; the next right-click lowers it.
	 * Runs at the start of vanilla's keybind handling, every tick. Vanilla keeps "using" the spyglass only while the use
	 * key is down, so while toggled we report the key as held ({@link #holdUseKey}). Vanilla also stops any spyglass use
	 * after 60 seconds; while toggled we raise it again straight away.
	 */
	public static void onKeybinds(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.gameMode == null || !RealNightSkyConfig.get().toggleZoom) {
			toggleHeld = false;
			waitForRelease = false;
			return;
		}
		if (waitForRelease) {
			while (minecraft.options.keyUse.consumeClick()) {
				// the lowering click (and any repeats) must not raise it again
			}
			if (!minecraft.options.keyUse.isDown()) {
				waitForRelease = false;
			}
			return;
		}
		if (player.isScoping()) {
			if (!toggleHeld) {
				toggleHeld = true;
				toggleHand = player.getUsedItemHand();
			} else if (minecraft.options.keyUse.consumeClick()) {
				while (minecraft.options.keyUse.consumeClick()) {
					// drain extra clicks
				}
				toggleHeld = false;
				waitForRelease = true;
				minecraft.gameMode.releaseUsingItem(player);
			}
		} else if (toggleHeld) {
			// Stopped without our second click: the 60-second limit (raise it again) or a slot switch (give up).
			if (player.getItemInHand(toggleHand).is(Items.SPYGLASS) && minecraft.gui.screen() == null) {
				minecraft.gameMode.useItem(player, toggleHand);
			} else {
				toggleHeld = false;
			}
		}
	}

	/** Whether vanilla should see the use key as held right now (toggle zoom). */
	public static boolean holdUseKey(Minecraft minecraft) {
		return toggleHeld && minecraft.player != null && minecraft.player.isScoping();
	}

	/** Whether vanilla should see the use key as up right now (just lowered by a toggle, button still down). */
	public static boolean suppressUseKey() {
		return waitForRelease;
	}

	// ---------------------------------------------------------------- lock-on (follow)

	/**
	 * Lock-on (playtest, 2026-11-25): middle-click while scoped locks onto an object. The view swings to center it, then
	 * turns along with the sky (like a telescope's motor drive), so the sky holds still in the scope. The mouse still
	 * turns the view as usual and the vanilla crosshair in the middle is the pointer (playtest, 2026-11-25: the separate
	 * aqua cursor got in the way and was too twitchy). Middle-click on another object to lock onto that one, or on
	 * empty sky to let go. Lowering the spyglass also lets go.
	 */
	private static boolean following;
	/**
	 * The view is still swinging onto a newly locked object. Small mouse jitter is ignored so the click doesn't knock
	 * it off; a real mouse movement ends the swing at once and you're in control (playtest, 2026-11-25: it felt sticky).
	 */
	private static boolean centering;
	private static long centeringStartNanos;
	private static double centeringMouseDegrees;
	/** Seconds for the view to swing most of the way onto a newly locked object. */
	private static final double LOCK_EASE_SECONDS = 0.07;
	/** The swing ends when this close (degrees, or this fraction of the view), or after {@link #CENTERING_MAX_SECONDS}. */
	private static final double CENTERED_DEGREES = 0.002;
	private static final double CENTERED_FRACTION = 0.002;
	private static final double CENTERING_MAX_SECONDS = 0.4;
	/** Mouse movement during the swing (fraction of the view) that hands control back to the mouse. */
	private static final double MOUSE_TAKEOVER_FRACTION = 0.01;
	private static long lastFollowNanos;
	/** Tracking the sky because of the zoom (above 40× with a selection), not a middle-click lock. */
	private static boolean autoTracking;
	/** Last frame's tracking reference: the locked object, where it was, and the sky's orientation. */
	private static @Nullable Object trackedTarget;
	private static double @Nullable [] trackedDirection;
	private static @Nullable Mat3 trackedSky;

	public static boolean following() {
		return following;
	}

	/**
	 * Mouse turning this frame, in degrees (from the mouse handler). During the swing, tiny movements are held back;
	 * once they add up to a real movement the swing ends and the mouse turns the view as usual.
	 *
	 * @return the degrees to actually turn
	 */
	public static double mouseTurn(Minecraft minecraft, double degrees) {
		if (!following || !centering || degrees == 0.0) {
			return degrees;
		}
		centeringMouseDegrees += Math.abs(degrees);
		if (centeringMouseDegrees > minecraft.gameRenderer.mainCamera().getFov() * MOUSE_TAKEOVER_FRACTION) {
			centering = false;
			return degrees;
		}
		return 0.0;
	}

	/** Where clicks aim: the middle of the view (world axes, unit). */
	static Vector3f aimDirection(Minecraft minecraft) {
		return new Vector3f(minecraft.gameRenderer.mainCamera().forwardVector());
	}

	private static void lock() {
		following = true;
		centering = true;
		centeringStartNanos = System.nanoTime();
		centeringMouseDegrees = 0.0;
		trackedTarget = null;
		trackedDirection = null;
		trackedSky = null;
	}

	private static void unlock() {
		following = false;
		centering = false;
		trackedTarget = null;
		trackedDirection = null;
		trackedSky = null;
	}

	/**
	 * Middle-click while scoped. Locks onto the object at the crosshair; on empty sky it lets go if locked, else
	 * locks onto the current selection.
	 *
	 * @return false if there was nothing to do (the click then does nothing)
	 */
	public static boolean onMiddleClick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (player == null || !player.isScoping()) {
			return false;
		}
		Object before = currentTarget();
		boolean picked = pickAt(minecraft, aimDirection(minecraft), false);
		Object after = currentTarget();
		if (picked && !(following && after != null && after.equals(before))) {
			lock();
			player.sendOverlayMessage(Component.translatable("realnightsky.follow.on", selectedName()).withStyle(net.minecraft.ChatFormatting.AQUA));
			return true;
		}
		if (following) {
			release(player);
			return true;
		}
		if (selectedWorldDirection() != null) {
			lock();
			player.sendOverlayMessage(Component.translatable("realnightsky.follow.on", selectedName()).withStyle(net.minecraft.ChatFormatting.AQUA));
			return true;
		}
		return false;
	}

	private static void release(LocalPlayer player) {
		unlock();
		player.sendOverlayMessage(Component.translatable("realnightsky.follow.off").withStyle(net.minecraft.ChatFormatting.GRAY));
	}

	/** The selection as one value (planet, moon or star index), for "is it the same one" checks. */
	/** The object whose card the spyglass currently shows. */
	public static @Nullable Object currentTarget() {
		return selectedPlanet != null ? selectedPlanet : selectedMoon != null ? selectedMoon : selectedDeepSky != null ? selectedDeepSky
			: selectedVisitor != null ? selectedVisitor : selectedDeeper >= 0 ? new DeepStarCatalog.Ref(selectedDeeper) : selected >= 0 ? Integer.valueOf(selected) : null;
	}

	/**
	 * Every frame, from the mouse handler (after the mouse has turned the view): while locked, first swing the view
	 * onto the locked object, then keep turning it with the sky.
	 */
	public static void applyFollow(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		long now = System.nanoTime();
		double dt = lastFollowNanos == 0 ? 0.0 : Math.min(0.25, (now - lastFollowNanos) / 1.0e9);
		lastFollowNanos = now;
		if (!following) {
			// Above 40× the sky drifts out of view in seconds, so a selected object is tracked without any lock
			// (Phase 13, D-023): the same turn-with-the-sky as lock-on, but no swing onto the object.
			boolean track = RealNightSkyConfig.get().autoTrack && extraZoom > AUTO_TRACK_ABOVE && player != null && player.isScoping()
				&& currentTarget() != null;
			if (!track) {
				if (autoTracking) {
					autoTracking = false;
					unlock();
				}
				return;
			}
			if (!autoTracking) {
				autoTracking = true;
				player.sendOverlayMessage(Component.translatable("realnightsky.track.on", selectedName()).withStyle(net.minecraft.ChatFormatting.AQUA));
			}
		} else {
			autoTracking = false;
		}
		// Where the target is drawn this frame: its direction as last drawn, carried onto this frame's sky (the sky
		// hasn't been drawn yet; see SkyModel.predict). Aiming with last frame's sky made the view shake at high zoom.
		double[] d = selectedWorldDirection();
		SkyModel.Sky drawn = SkyModel.last();
		SkyModel.Sky sky = SkyModel.predict(minecraft);
		if (player == null || !player.isScoping() || d == null || sky == null || drawn == null) {
			unlock();
			return;
		}
		double[] catalog = drawn.equatorialToWorld().transpose().apply(d[0], d[1], d[2]);
		d = unit(sky.equatorialToWorld().apply(catalog[0], catalog[1], catalog[2]));
		Object target = currentTarget();
		// Turn with the sky first, during the swing too, so the swing isn't always chasing a moving target.
		// equals, not ==: a star is a boxed Integer index, and only small ones are the same object frame to frame.
		if (java.util.Objects.equals(target, trackedTarget) && trackedDirection != null && trackedSky != null) {
			double[] view = viewOf(player.getYRot(), player.getXRot());
			double[] tracked = SkyTracking.track(view, trackedSky, sky.equatorialToWorld(), trackedDirection, d);
			setView(player, player.getYRot() + wrap(yawOf(tracked) - player.getYRot()), pitchOf(tracked));
		}
		if (centering) {
			float k = (float) (1.0 - Math.exp(-dt / LOCK_EASE_SECONDS));
			float dyaw = wrap(yawOf(d) - player.getYRot());
			float dpitch = pitchOf(d) - player.getXRot();
			setView(player, player.getYRot() + dyaw * k, player.getXRot() + dpitch * k);
			double[] view = viewOf(player.getYRot(), player.getXRot());
			double off = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, view[0] * d[0] + view[1] * d[1] + view[2] * d[2]))));
			double close = Math.max(CENTERED_DEGREES, minecraft.gameRenderer.mainCamera().getFov() * CENTERED_FRACTION);
			if (off < close) {
				// Snap the last bit so the object ends up exactly under the crosshair.
				setView(player, player.getYRot() + wrap(yawOf(d) - player.getYRot()), pitchOf(d));
				centering = false;
			} else if ((now - centeringStartNanos) / 1.0e9 > CENTERING_MAX_SECONDS) {
				centering = false;
			}
		}
		// A new selection under the lock (left-click on another star) starts tracking from where it is, no jump.
		trackedTarget = target;
		trackedDirection = d;
		trackedSky = sky.equatorialToWorld();
	}

	private static void setView(LocalPlayer player, float yaw, float pitch) {
		pitch = Math.max(-90.0F, Math.min(90.0F, pitch));
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.yRotO = yaw;
		player.xRotO = pitch;
	}

	/** Minecraft yaw (degrees) for a world direction (+X east, +Y up, +Z south). */
	private static float yawOf(double[] d) {
		return (float) Math.toDegrees(Math.atan2(-d[0], d[2]));
	}

	private static float pitchOf(double[] d) {
		return (float) Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, -d[1]))));
	}

	/** The world direction for a Minecraft yaw and pitch (degrees). */
	private static double[] viewOf(float yaw, float pitch) {
		double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
		return new double[] {-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
	}

	private static float wrap(float degrees) {
		return ((degrees % 360.0F) + 540.0F) % 360.0F - 180.0F;
	}

	private static double[] unit(double[] v) {
		double length = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new double[] {v[0] / length, v[1] / length, v[2] / length};
	}

	/** The selection's name, for messages. */
	private static Component selectedName() {
		if (selectedPlanet != null) {
			return Component.translatable("realnightsky.planet." + selectedPlanet.id);
		}
		if (selectedMoon != null) {
			return Component.translatable("realnightsky.moon." + selectedMoon.id);
		}
		if (selectedDeepSky != null) {
			return Component.translatable("realnightsky.dso." + selectedDeepSky.id());
		}
		if (selectedVisitor != null) {
			return Component.translatable("realnightsky.body." + selectedVisitor.id);
		}
		StarDescriber.Text name = card == null ? null : card.name();
		if (name == null) {
			return Component.empty();
		}
		return name.key() == null ? Component.literal(name.literal()) : Component.translatable(name.key(), name.args());
	}

	public static void clear() {
		selected = -1;
		selectedDeeper = -1;
		card = null;
		planetMode = false;
		selectedPlanet = null;
		selectedMoon = null;
		selectedDeepSky = null;
		selectedVisitor = null;
	}

	/** Whether all planets are selected (planet mode). */
	public static boolean planetMode() {
		return planetMode;
	}

	/** Another planet in view within {@link #CONJUNCTION_RADIANS} of the focused one (the nearest), or null. */
	public static SolarSystem.@Nullable Planet conjunctionPartner() {
		SolarSystem.Snapshot snapshot = Planetarium.snapshot();
		if (!planetMode || selectedPlanet == null || snapshot == null) {
			return null;
		}
		double[] a = snapshot.planet(selectedPlanet).direction();
		SolarSystem.Planet best = null;
		double bestAngle = CONJUNCTION_RADIANS;
		for (SolarSystem.PlanetView other : snapshot.planets()) {
			if (other.planet() == selectedPlanet || PlanetRenderer.shown(other.planet()) == null) {
				continue;
			}
			double[] b = other.direction();
			double angle = Math.acos(Math.max(-1.0, Math.min(1.0, a[0] * b[0] + a[1] * b[1] + a[2] * b[2])));
			if (angle < bestAngle) {
				bestAngle = angle;
				best = other.planet();
			}
		}
		return best;
	}

	/**
	 * Every client tick. Stars and moons belong to the scope view, so lowering the spyglass closes them (D4); a
	 * planet stays selected while the spyglass is in hand, scoped or not (playtest, 2026-11-24), and its card switches
	 * between the holding and zoomed fact sets.
	 */
	public static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		boolean scoping = player != null && player.isScoping();
		boolean holding = player != null && player.isHolding(Items.SPYGLASS);
		if (!scoping) {
			selected = -1;
			card = null;
			selectedMoon = null;
			selectedVisitor = null;
			if (selectedDeepSky != null && !selectedDeepSky.nakedEye()) {
				selectedDeepSky = null;
			}
			unlock();
		}
		if (!holding) {
			planetMode = false;
			selectedPlanet = null;
			selectedDeepSky = null;
		}
		if (planetMode) {
			// The card and the path follow the planet nearest the crosshair.
			Object nearest = pickShown(minecraft.gameRenderer.mainCamera().forwardVector(), 0.0, Math.PI, true);
			if (nearest instanceof SolarSystem.Planet planet) {
				if (planet != selectedPlanet) {
					Journal.found(minecraft, planet); // its card is showing now (Phase 10)
				}
				selectedPlanet = planet;
			}
		}
		if (selectedVisitor != null && !Planetarium.shows(selectedVisitor)) {
			selectedVisitor = null; // its kind was just switched off in the settings
		}
		Planetarium.updatePath(selectedPlanet);
		Planetarium.updateVisitorPath(selectedVisitor);
	}

	/**
	 * A left-click while looking through the spyglass (from the keybind hook; vanilla ignores these clicks): a planet
	 * or moon if the crosshair is on one as drawn, else the nearest star (see {@link StarPicker}), else nothing.
	 */
	public static void onScopedClick(Minecraft minecraft) {
		// While locked, a pick keeps the lock (now on the new object); empty sky clears and lets go.
		pickAt(minecraft, aimDirection(minecraft), true);
	}

	/**
	 * Picks what's at {@code look}: a planet or moon as drawn, else the nearest star, else nothing.
	 *
	 * @param clearOnMiss clear the selection when nothing is there (left-click); a middle-click keeps it
	 * @return whether something is selected at the aim now
	 */
	private static boolean pickAt(Minecraft minecraft, Vector3fc look, boolean clearOnMiss) {
		StarIndex index = SkyData.index();
		SkyModel.Sky sky = SkyModel.last();
		boolean nightSky = index != null && sky != null && SkySpriteRenderer.nightLevel() >= MIN_NIGHT;
		double radius = Math.toRadians(minecraft.gameRenderer.mainCamera().getFov()) * StarPicker.RADIUS_OF_VIEW;
		Object body = nightSky ? pickShown(look, radius * 0.4, 0.0, false) : null;
		SmallBody craft = VisitorMarkers.pickCraft(minecraft, look, body == null ? null : PlanetRenderer.shown(body));
		boolean keepLock = following;
		if (craft != null) {
			select(minecraft, craft);
			following = keepLock;
			return true;
		}
		if (!nightSky) {
			if (clearOnMiss) {
				clear();
			}
			return false;
		}
		if (body == null) {
			body = VisitorMarkers.pickFaint(minecraft, look);
		}
		if (body == null) {
			body = pickDeepSky(minecraft, look, false);
		}
		if (body != null) {
			select(minecraft, body);
			following = keepLock;
			return true;
		}
		StarCatalog catalog = index.catalog();
		Mat3 toCatalog = sky.equatorialToWorld().transpose();
		double[] direction = toCatalog.apply(look.x(), look.y(), look.z());
		double[] up = toCatalog.apply(0.0, 1.0, 0.0);
		double[] hyg = StarPicker.pickScored(index, direction, up, radius, SkySpriteRenderer.faintestVisible());
		int star = (int) hyg[1];
		// Phase 13: the deeper stars compete on the same score (distance from the crosshair plus faintness).
		DeepStarCatalog deep = SkyData.deepStars();
		StarIndex deepIndex = SkyData.deepIndex();
		float deepFaintest = SkySpriteRenderer.faintestDeeperVisible();
		if (deep != null && deepIndex != null && deepFaintest > 0.0F) {
			double[] deeper = StarPicker.pickScored(deepIndex, direction, up, radius, deepFaintest);
			if (deeper[1] >= 0 && deeper[0] < hyg[0]) {
				int i = (int) deeper[1];
				if (i == selectedDeeper) {
					return true;
				}
				clear();
				following = keepLock;
				selectedDeeper = i;
				card = StarDescriber.describeDeep(deep, i, Year.now().getValue(), io.github.elixf7.realnightsky.hud.Nightly.night());
				return true;
			}
		}
		if (star < 0) {
			DeepSkyCatalog.Entry cloud = pickDarkNebula(look);
			if (cloud != null) {
				select(minecraft, cloud);
				following = keepLock;
				return true;
			}
			if (clearOnMiss) {
				boolean lock = following;
				clear();
				unlock();
				if (lock && minecraft.player != null) {
					release(minecraft.player);
				}
			}
			return false;
		}
		if (star == selected) {
			return true; // same star again: keep the card, no second chime
		}
		clear();
		following = keepLock;
		selected = star;
		card = StarDescriber.describe(catalog, star, SkyData.names(), Year.now().getValue(), io.github.elixf7.realnightsky.hud.Nightly.night());
		Journal.found(minecraft, Integer.valueOf(star));
		if (card.named()) {
			chime(minecraft, card.bv());
		}
		return true;
	}

	/**
	 * Which dark nebula's outline should show (Phase 16): the selected one, else the one under the crosshair while
	 * looking through the spyglass, or while just holding it (they're all naked-eye clouds). Null otherwise.
	 */
	public static DarkNebulaCatalog.@Nullable Outline darkNebulaToOutline(Minecraft minecraft, double[] lookCatalog, boolean scoped) {
		DarkNebulaCatalog dark = SkyData.darkNebulae();
		if (dark == null || SkySpriteRenderer.nightLevel() < MIN_NIGHT) {
			return null;
		}
		if (selectedDeepSky != null && selectedDeepSky.kind() == DeepSkyCatalog.Kind.DARK_NEBULA) {
			return dark.byId(selectedDeepSky.id());
		}
		boolean holding = minecraft.player != null && minecraft.player.isHolding(Items.SPYGLASS);
		DarkNebulaCatalog.Outline o = scoped || holding ? dark.containing(lookCatalog) : null;
		return o != null && (scoped || holdingSized(o)) ? o : null;
	}

	/**
	 * While just holding the spyglass only the smaller clouds (the Coalsack, the Pipe) answer: the Great Rift covers
	 * Aquila and Cygnus, and clicks there should still name those constellations. It answers through the spyglass.
	 */
	private static boolean holdingSized(DarkNebulaCatalog.Outline o) {
		DeepSkyCatalog deepSky = SkyData.deepSky();
		DeepSkyCatalog.Entry e = deepSky == null ? null : deepSky.byId(o.id());
		return e != null && e.major() <= HOLDING_DARK_MAX_ARCMIN;
	}

	/** Dark nebulae up to this size (arcminutes) answer while just holding the spyglass. */
	private static final float HOLDING_DARK_MAX_ARCMIN = 900.0F;

	/** The dark nebula under the crosshair as a catalog entry (Phase 16), for clicks; null if none or not naked-eye while holding. */
	private static DeepSkyCatalog.@Nullable Entry pickDarkNebula(Vector3fc look) {
		DarkNebulaCatalog dark = SkyData.darkNebulae();
		DeepSkyCatalog deepSky = SkyData.deepSky();
		SkyModel.Sky sky = SkyModel.last();
		if (dark == null || deepSky == null || sky == null) {
			return null;
		}
		double[] d = sky.equatorialToWorld().transpose().apply(look.x(), look.y(), look.z());
		DarkNebulaCatalog.Outline o = dark.containing(d);
		return o == null ? null : deepSky.byId(o.id());
	}

	/** How close (radians) a click must be to a planet's disc while just holding the spyglass. */
	private static final double HOLDING_PICK_RADIANS = Math.toRadians(2.5);

	/**
	 * A left-click at open sky while holding the spyglass, not looking through it (from the constellation click
	 * hook). Selects a planet near the crosshair and returns true (the constellation isn't named then); otherwise
	 * clears any planet and returns false, so the click names the constellation as before.
	 */
	public static boolean onHoldingClick(Minecraft minecraft) {
		Vector3fc look = minecraft.gameRenderer.mainCamera().forwardVector();
		Object body = pickShown(look, 0.0, HOLDING_PICK_RADIANS, true);
		if (body == null) {
			body = pickDeepSky(minecraft, look, true);
		}
		if (body == null) {
			DeepSkyCatalog.Entry cloud = pickDarkNebula(look); // Phase 16: the Coalsack and the Pipe
			body = cloud != null && cloud.major() <= HOLDING_DARK_MAX_ARCMIN ? cloud : null;
		}
		if (body instanceof SolarSystem.Planet || body instanceof DeepSkyCatalog.Entry) {
			select(minecraft, body);
			return true;
		}
		planetMode = false;
		selectedPlanet = null;
		selectedDeepSky = null;
		return false;
	}

	/**
	 * The planet or moon drawn nearest the crosshair, if the crosshair is on it: within its drawn radius plus
	 * {@code margin}, or within {@code atLeast} of its center, whichever is bigger.
	 */
	private static @Nullable Object pickShown(Vector3fc look, double margin, double atLeast, boolean planetsOnly) {
		Object best = null;
		double bestScore = Double.POSITIVE_INFINITY;
		for (PlanetRenderer.Shown shown : PlanetRenderer.shown()) {
			if (planetsOnly && !(shown.target() instanceof SolarSystem.Planet)) {
				continue;
			}
			double[] d = shown.worldDir();
			double cos = (look.x() * d[0] + look.y() * d[1] + look.z() * d[2]) / Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
			double angle = Math.acos(Math.max(-1.0, Math.min(1.0, cos)));
			double reach = Math.max(shown.radiusRadians() + margin, atLeast);
			if (angle <= reach && angle / reach < bestScore) {
				bestScore = angle / reach;
				best = shown.target();
			}
		}
		return best;
	}

	/**
	 * The deep-sky object drawn under the crosshair. Holding (not scoped): naked-eye objects within
	 * {@link #HOLDING_PICK_RADIANS}, like planets. Scoped: the crosshair must be on the picture's middle (half its drawn
	 * radius, at least a few pixels), so stars around and inside a big galaxy can still be clicked.
	 */
	private static DeepSkyCatalog.@Nullable Entry pickDeepSky(Minecraft minecraft, Vector3fc look, boolean holding) {
		double fov = Math.toRadians(minecraft.gameRenderer.mainCamera().getFov());
		double pixel = fov / Math.max(1, minecraft.getWindow().getHeight()) * Math.max(1, minecraft.getWindow().getHeight()) / 1440.0;
		DeepSkyCatalog.Entry best = null;
		double bestScore = Double.POSITIVE_INFINITY;
		for (DeepSkyRenderer.Shown shown : DeepSkyRenderer.shown()) {
			if (holding && !shown.entry().nakedEye()) {
				continue;
			}
			double[] d = shown.worldDir();
			double angle = Math.acos(Math.max(-1.0, Math.min(1.0, look.x() * d[0] + look.y() * d[1] + look.z() * d[2])));
			double reach = holding ? Math.max(HOLDING_PICK_RADIANS, shown.radiusRadians() * 0.6)
				: Math.max(shown.radiusRadians() * 0.5, DEEP_SKY_PICK_PIXELS * pixel);
			if (angle <= reach && angle / reach < bestScore) {
				bestScore = angle / reach;
				best = shown.entry();
			}
		}
		return best;
	}

	private static void select(Minecraft minecraft, Object body) {
		if (body == selectedDeepSky || body == selectedVisitor) {
			return; // already selected: no second chime
		}
		if ((planetMode && body instanceof SolarSystem.Planet) || body == selectedMoon) {
			if (body instanceof SolarSystem.Planet planet) {
				selectedPlanet = planet;
				Journal.found(minecraft, planet);
			}
			return; // already selected: no second chime
		}
		clear();
		if (body instanceof SolarSystem.Planet planet) {
			planetMode = true;
			selectedPlanet = planet;
		} else if (body instanceof SolarSystem.Moon moon) {
			selectedMoon = moon;
		} else if (body instanceof DeepSkyCatalog.Entry entry) {
			selectedDeepSky = entry;
		} else if (body instanceof io.github.elixf7.realnightsky.astro.SmallBody visitor) {
			selectedVisitor = visitor;
		}
		chime(minecraft, 0.65F);
		Journal.found(minecraft, body);
		Planetarium.updatePath(selectedPlanet);
		Planetarium.updateVisitorPath(selectedVisitor);
	}

	/**
	 * Where the selection is drawn this frame (unit, world axes), or null: stars through the sky matrix, planets and
	 * moons exactly where the planet renderer put them.
	 */
	public static double @Nullable [] selectedWorldDirection() {
		if (selectedDeepSky != null) {
			SkyModel.Sky sky = SkyModel.last();
			double[] d = selectedDeepSky.direction();
			return sky == null ? null : sky.equatorialToWorld().apply(d[0], d[1], d[2]);
		}
		if (selectedPlanet != null || selectedMoon != null) {
			PlanetRenderer.Shown shown = PlanetRenderer.shown(selectedPlanet != null ? selectedPlanet : selectedMoon);
			return shown == null ? null : shown.worldDir();
		}
		if (selectedVisitor != null) {
			// Drawn as a dot (bright enough), else at its true place (a marker).
			PlanetRenderer.Shown shown = PlanetRenderer.shown(selectedVisitor);
			if (shown != null) {
				return shown.worldDir();
			}
			io.github.elixf7.realnightsky.astro.SmallBodies.View view = Planetarium.visitor(selectedVisitor);
			SkyModel.Sky sky = SkyModel.last();
			return view == null || sky == null ? null : sky.equatorialToWorld().apply(view.direction()[0], view.direction()[1], view.direction()[2]);
		}
		double[] star = selectedDirection();
		SkyModel.Sky sky = SkyModel.last();
		return star == null || sky == null ? null : sky.equatorialToWorld().apply(star[0], star[1], star[2]);
	}

	/** How big the selection is drawn (radius, radians; 0 for stars). */
	public static double selectedRadius() {
		if (selectedDeepSky != null) {
			DeepSkyRenderer.Shown drawn = DeepSkyRenderer.shown(selectedDeepSky);
			// Brackets hug the picture's middle (half its size, capped) so a huge galaxy's brackets stay on screen.
			return drawn == null ? 0.0 : Math.min(drawn.radiusRadians() * 0.5, Math.toRadians(4.0));
		}
		Object body = selectedPlanet != null ? selectedPlanet : selectedMoon != null ? selectedMoon : selectedVisitor;
		PlanetRenderer.Shown shown = body == null ? null : PlanetRenderer.shown(body);
		return shown == null ? 0.0 : shown.radiusRadians();
	}

	/** The soft amethyst chime (playtest: "should be subtle"), a little higher for blue stars and lower for red ones. */
	private static void chime(Minecraft minecraft, float bv) {
		float volume = RealNightSkyConfig.get().chimeVolume / 100.0F;
		if (volume <= 0.0F) {
			return;
		}
		float colorIndex = Float.isNaN(bv) ? 0.65F : bv;
		float pitch = Math.max(0.8F, Math.min(1.3F, 1.15F - 0.2F * colorIndex));
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, volume));
	}

	/** The picked star's direction in catalog coordinates, or null. */
	public static double @Nullable [] selectedDirection() {
		DeepStarCatalog deep = SkyData.deepStars();
		if (selectedDeeper >= 0 && deep != null) {
			return new double[] {deep.x[selectedDeeper], deep.y[selectedDeeper], deep.z[selectedDeeper]};
		}
		StarCatalog catalog = SkyData.catalog();
		if (selected < 0 || catalog == null) {
			return null;
		}
		return new double[] {catalog.x[selected], catalog.y[selected], catalog.z[selected]};
	}
}
