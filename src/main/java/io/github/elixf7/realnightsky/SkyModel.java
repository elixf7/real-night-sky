package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.astro.Mat3;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SkyOrientation;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.jspecify.annotations.Nullable;

/**
 * Glue between the game and the astronomy code: reads Minecraft's clock and sun angle plus the settings, and
 * works out the sky for this frame. The renderer and the {@code /nightsky} command both read it.
 */
public final class SkyModel {
	/**
	 * The sky right now.
	 *
	 * @param clockTicks        the dimension clock's total ticks
	 * @param julianDay         virtual date and time (see {@link SkyClock})
	 * @param sunAngle          Minecraft's sun angle (radians; 0 = noon)
	 * @param latitude          observer latitude (radians)
	 * @param localSiderealTime radians
	 * @param equatorialToWorld catalog (equatorial J2000) → Minecraft world axes
	 */
	public record Sky(long clockTicks, double julianDay, double sunAngle, double latitude, double localSiderealTime, Mat3 equatorialToWorld) {}

	private static @Nullable Sky last;

	private SkyModel() {}

	/** Computes the sky for this frame. Called once per frame by the renderer, before vanilla's sky pass. */
	public static Sky update(float sunAngle) {
		Sky sky = compute(sunAngle);
		last = sky;
		return sky;
	}

	/**
	 * The sky this frame is about to be drawn with, worked out before drawing (Phase 13 fix).
	 *
	 * Plain idea: each frame Minecraft handles the mouse first and draws afterwards. Tracking turns the view during
	 * the mouse step, so it used to aim with the previous frame's sky while the stars were then drawn with this
	 * frame's. At 80× the sky drifts about 490 pixels a second, so the target sat 8–16 px off, changing with every
	 * frame's length: the shake seen in playtests, which shader-pack TAA blended into double images. Reading the sun angle
	 * exactly as the sky renderer will (same attribute, same partial tick, already set for this frame before the
	 * mouse step) gives the identical sky.
	 *
	 * @return this frame's sky, or {@link #last()} if it can't be worked out (no level)
	 */
	public static @Nullable Sky predict(Minecraft minecraft) {
		if (minecraft.level == null) {
			return last;
		}
		float partialTicks = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float sunAngle = minecraft.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partialTicks)
			* (float) (Math.PI / 180.0);
		return compute(sunAngle);
	}

	/**
	 * A direction on the sky as last drawn (world axes), carried onto the sky this frame is about to be drawn with.
	 * The HUD (selection brackets, the Find marker) is built before the sky is drawn, so without this it placed its
	 * marks with last frame's sky and this frame's camera: at 80× they jittered by a frame's worth of sky motion
	 * (playtest, 2026-11-26).
	 */
	public static double[] toThisFrame(Minecraft minecraft, double[] world) {
		Sky drawn = last;
		Sky now = predict(minecraft);
		if (drawn == null || now == null || drawn == now) {
			return world;
		}
		double[] catalog = drawn.equatorialToWorld().transpose().apply(world[0], world[1], world[2]);
		return now.equatorialToWorld().apply(catalog[0], catalog[1], catalog[2]);
	}

	private static Sky compute(float sunAngle) {
		ClientLevel level = Minecraft.getInstance().level;
		long ticks = level == null ? SkyClock.NOON_TICK : level.getDefaultClockTime();
		RealNightSkyConfig config = RealNightSkyConfig.get();
		double jd = SkyClock.virtualJulianDay(ticks, config.startDate(), config.dateOffsetDays, config.daysPerYear);
		// Latitude from where the camera is (Phase 11): the setting is the latitude where it was chosen.
		double degrees = level != null ? config.latitudeAt(world(), observerZ()) : config.latitude;
		double latitude = Math.toRadians(degrees);
		double lst = SkyOrientation.localSiderealTime(jd, sunAngle);
		return new Sky(ticks, jd, sunAngle, latitude, lst, SkyOrientation.equatorialToWorld(jd, lst, latitude));
	}

	/** The Z the sky is worked out for: the camera's (0 when there is no world). */
	public static double observerZ() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level == null ? 0.0 : minecraft.gameRenderer.mainCamera().position().z;
	}

	/** The name latitude is saved under for the world you are in (as the journal names worlds). */
	public static String world() {
		return Journal.worldName(Minecraft.getInstance());
	}

	/** The latitude the sky is drawn for right now, in degrees: where you stand if latitude follows position, else the setting. */
	public static double latitudeDegrees() {
		Sky sky = last;
		return sky == null ? RealNightSkyConfig.get().latitude : Math.toDegrees(sky.latitude());
	}

	/** The sky from the most recent frame, or null if no sky has been drawn yet. */
	public static @Nullable Sky last() {
		return last;
	}
}
