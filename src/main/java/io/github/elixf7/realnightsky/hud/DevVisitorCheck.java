package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.render.PlanetRenderer;
import java.time.LocalDate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Development aid only (Phase 17): with {@code SKYWATCH_DEV_VISITORS=1}, a dev run sets midnight on 2029-07-14
 * (Vesta naked-eye), logs every visitor's place and brightness, Find's replies and each card's text, then (from Y 230)
 * looks at Vesta naked-eye and through the spyglass, clicks it, and looks away from Voyager 1 and then clicks its
 * marker, with a screenshot of each in {@code run/screenshots}. The date and the player's place are put back
 * afterwards (the date is never saved). Lets step 2 be checked without someone at the keyboard. Does nothing in normal
 * play.
 */
public final class DevVisitorCheck {
	private static final boolean ENABLED = "1".equals(System.getenv("SKYWATCH_DEV_VISITORS"));
	private static int ticks;
	private static boolean done;
	private static double savedOffset = Double.NaN;

	private DevVisitorCheck() {}

	public static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		SkyModel.Sky sky = SkyModel.last();
		if (!ENABLED || done || player == null || sky == null) {
			return;
		}
		ticks++;
		RealNightSkyConfig config = RealNightSkyConfig.get();
		switch (ticks) {
			case 40 -> {
				home = new double[] {player.getX(), player.getY(), player.getZ()};
				player.connection.sendCommand("time set 18000");
				player.connection.sendCommand("tick freeze"); // the sky turns ~0.3°/s: hold it still while we aim
				player.connection.sendCommand("give @s minecraft:spyglass");
				player.connection.sendCommand("effect give @s minecraft:slow_falling 60 0 true");
			}
			case 80 -> {
				savedOffset = config.dateOffsetDays;
				long noonTicks = SkyClock.dayIndex(sky.clockTicks()) * SkyClock.TICKS_PER_DAY + SkyClock.NOON_TICK;
				double currentNoon = SkyClock.virtualJulianDay(noonTicks, config.startDate(), config.dateOffsetDays, config.daysPerYear);
				config.dateOffsetDays += AstroTime.julianDay(LocalDate.of(2029, 7, 14), 12) - currentNoon;
				player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f 230 %.1f", home[0], home[2]));
			}
			case 120 -> logAll(sky);
			case 130 -> aim(player, sky, SmallBody.VESTA, 0.0);
			case 170 -> {
				RealNightSkyClient.LOGGER.info("[dev] eye Y {}; Vesta drawn naked-eye: {}", String.format("%.0f", player.getEyeY()),
					PlanetRenderer.shown(SmallBody.VESTA) != null);
				Screenshot.grab(minecraft, false);
			}
			case 180 -> {
				int slot = player.getInventory().findSlotMatchingItem(new ItemStack(Items.SPYGLASS));
				if (Inventory.isHotbarSlot(slot)) {
					player.getInventory().setSelectedSlot(slot);
				}
			}
			case 185 -> minecraft.gameMode.useItem(player, InteractionHand.MAIN_HAND);
			case 215 -> {
				aim(player, sky, SmallBody.VESTA, 0.0);
				RealNightSkyClient.LOGGER.info("[dev] scoping {}; Vesta drawn scoped: {}", player.isScoping(), PlanetRenderer.shown(SmallBody.VESTA) != null);
			}
			case 220 -> Spyglass.onScopedClick(minecraft);
			case 240 -> {
				RealNightSkyClient.LOGGER.info("[dev] selected after click on Vesta: {}", Spyglass.selectedVisitor());
				Screenshot.grab(minecraft, false);
			}
			case 250 -> aim(player, sky, SmallBody.VOYAGER1, 1.5);
			case 280 -> {
				RealNightSkyClient.LOGGER.info("[dev] off-crosshair spacecraft icons: {}", VisitorMarkers.showing(minecraft).stream().map(m -> m.body().id).toList());
				Screenshot.grab(minecraft, false);
			}
			case 285 -> aim(player, sky, SmallBody.VOYAGER1, 0.0);
			case 295 -> Spyglass.onScopedClick(minecraft);
			case 310 -> {
				RealNightSkyClient.LOGGER.info("[dev] selected after click near Voyager 1: {}", Spyglass.selectedVisitor());
				Screenshot.grab(minecraft, false);
			}
			case 320 -> {
				minecraft.gameMode.releaseUsingItem(player);
				player.connection.sendCommand("tick unfreeze");
				config.dateOffsetDays = savedOffset;
				player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f", home[0], home[1], home[2]));
				RealNightSkyClient.LOGGER.info("[dev] done");
			}
			case 330 -> RealNightSkyClient.LOGGER.info("[dev] icons after lowering spyglass: {}", VisitorMarkers.showing(minecraft).size());
			case 360 -> {
				done = true;
				minecraft.stop(); // close the dev client, so a later run can open the world
			}
			default -> {
			}
		}
	}

	private static double[] home = new double[3];

	/** Turns the view to a visitor, {@code offsetDegrees} above it. */
	private static void aim(LocalPlayer player, SkyModel.Sky sky, SmallBody body, double offsetDegrees) {
		SmallBodies.View view = Planetarium.visitor(body);
		if (view == null) {
			return;
		}
		double[] d = view.direction();
		double[] w = sky.equatorialToWorld().apply(d[0], d[1], d[2]);
		float yaw = (float) Math.toDegrees(Math.atan2(-w[0], w[2]));
		float pitch = (float) (Math.toDegrees(Math.asin(-w[1])) - offsetDegrees);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.yRotO = yaw;
		player.xRotO = pitch;
	}

	private static void logAll(SkyModel.Sky sky) {
		RealNightSkyClient.LOGGER.info("[dev] sky JD {} ({})", sky.julianDay(), AstroTime.dateTime(sky.julianDay()));
		SmallBodies.Snapshot visitors = Planetarium.visitors();
		if (visitors != null) {
			for (SmallBodies.View v : visitors.views().values()) {
				double[] d = v.direction();
				double[] w = sky.equatorialToWorld().apply(d[0], d[1], d[2]);
				RealNightSkyClient.LOGGER.info("[dev] {}: mag {} alt {}° dist {} AU tail {}°", v.body().id,
					String.format("%.2f", v.magnitude()), String.format("%.1f", Math.toDegrees(Math.asin(w[1]))),
					String.format("%.3f", v.distanceAu()), String.format("%.2f", v.tailLengthDeg()));
				StarCard.Content card = VisitorCards.card(v);
				StringBuilder text = new StringBuilder(card.name().getString()).append(" | ").append(card.subtitle().getString());
				for (Component row : card.rows()) {
					text.append(" | ").append(row.getString());
				}
				RealNightSkyClient.LOGGER.info("[dev]   card: {}", text);
			}
		}
		for (String q : new String[] {"vesta", "voyager 1", "jwst", "encke", "halley", "tempel-tuttle", "ceres"}) {
			RealNightSkyClient.LOGGER.info("[dev] find {} -> {}", q, SkyFinder.find(q).getString());
		}
		SkyFinder.clear();
	}
}
