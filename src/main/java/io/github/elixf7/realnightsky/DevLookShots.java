package io.github.elixf7.realnightsky;

import io.github.elixf7.realnightsky.render.LookProfile;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;

/**
 * Development aid only (Phase 11): with {@code SKYWATCH_DEV_LOOKS=1}, a dev run freezes a clear new-moon midnight,
 * then screenshots the same three views (the Milky Way's center, straight up, low over the horizon) once for each
 * candidate look, into {@code run/screenshots}, and closes the client. Each shot is logged as
 * {@code [dev] shot <candidate> <view>} so the files can be matched up afterwards. Without candidates, only the look in use is shot.
 *
 * {@code SKYWATCH_DEV_LOOK_CANDIDATES} can replace the built-in vanilla candidates:
 * {@code name:starLevel:planetBoost:faintLift:glowGain:dustGain:deepSkyGain:artGain:lineGain:horizonFade(0|1)},
 * separated by {@code ;}.
 * Does nothing in normal play.
 */
final class DevLookShots {
	private static final boolean ENABLED = "1".equals(System.getenv("SKYWATCH_DEV_LOOKS"));
	/** Day 4 of the moon cycle (new moon), midnight. */
	private static final int NEW_MOON_MIDNIGHT = 4 * 24000 + 18000;
	private static final int SETTLE_TICKS = 40;
	private static final String[] VIEWS = {"milkyway", "zenith", "horizon"};

	private record Candidate(String name, LookProfile profile) {}

	private static int ticks;
	private static boolean done;
	private static List<Candidate> candidates = List.of();
	private static int step = -1;
	private static int stepTick;

	private DevLookShots() {}

	static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		SkyModel.Sky sky = SkyModel.last();
		if (!ENABLED || done || player == null || sky == null) {
			return;
		}
		ticks++;
		if (ticks == 60) {
			player.connection.sendCommand("weather clear");
			player.connection.sendCommand("time set " + NEW_MOON_MIDNIGHT);
			player.connection.sendCommand("tick freeze"); // hold the sky still between shots
			// An empty hand: a held spyglass would draw the constellation under the crosshair.
			for (int slot = 0; slot < 9; slot++) {
				if (player.getInventory().getItem(slot).isEmpty()) {
					player.getInventory().setSelectedSlot(slot);
					break;
				}
			}
			candidates = candidates();
			RealNightSkyClient.LOGGER.info("[dev] look in use: {}; eye Y {}; {} candidate(s)", SkySpriteRenderer.look(),
				String.format("%.0f", player.getEyeY()), candidates.size());
			return;
		}
		if (ticks < 160) {
			return; // let the time change, chunks and the pack settle
		}
		if (step < 0 || ticks - stepTick >= SETTLE_TICKS) {
			if (step >= 0) {
				Screenshot.grab(minecraft, false);
				RealNightSkyClient.LOGGER.info("[dev] shot {} {}", candidates.get(step / VIEWS.length).name(), VIEWS[step % VIEWS.length]);
			}
			step++;
			stepTick = ticks;
			if (step >= candidates.size() * VIEWS.length) {
				SkySpriteRenderer.devProfile = null;
				player.connection.sendCommand("tick unfreeze");
				RealNightSkyClient.LOGGER.info("[dev] done");
				done = true;
				minecraft.stop();
				return;
			}
			SkySpriteRenderer.devProfile = candidates.get(step / VIEWS.length).profile();
			aim(player, sky, VIEWS[step % VIEWS.length]);
		}
	}

	private static List<Candidate> candidates() {
		List<Candidate> list = new ArrayList<>();
		boolean pack = SkySpriteRenderer.look() != io.github.elixf7.realnightsky.config.SkyLook.VANILLA;
		String custom = System.getenv("SKYWATCH_DEV_LOOK_CANDIDATES");
		if (custom == null || custom.isBlank()) {
			list.add(new Candidate(pack ? "reference" : "current", null));
			return list;
		}
		for (String entry : custom.split(";")) {
			String[] p = entry.trim().split(":");
			float[] v = new float[8];
			for (int i = 0; i < 8; i++) {
				v[i] = Float.parseFloat(p[i + 1]);
			}
			list.add(new Candidate(p[0], new LookProfile(pack, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], "1".equals(p[9]))));
		}
		return list;
	}

	/** Galactic center (RA 266.4°, Dec −29.0°): the brightest stretch of the Milky Way. */
	private static void aim(LocalPlayer player, SkyModel.Sky sky, String view) {
		double ra = Math.toRadians(266.4), dec = Math.toRadians(-29.0);
		double[] w = sky.equatorialToWorld().apply(Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec));
		float yaw = (float) Math.toDegrees(Math.atan2(-w[0], w[2]));
		float altitude = (float) Math.toDegrees(Math.asin(w[1]));
		float pitch = switch (view) {
			case "zenith" -> -89.0F;
			case "horizon" -> -14.0F;
			default -> -altitude;
		};
		if (view.equals("milkyway")) {
			RealNightSkyClient.LOGGER.info("[dev] galactic center altitude {}°", String.format("%.1f", altitude));
		}
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.yRotO = yaw;
		player.xRotO = pitch;
	}
}
