package io.github.elixf7.realnightsky.command;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SkyOrientation;
import io.github.elixf7.realnightsky.astro.SkyText;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import io.github.elixf7.realnightsky.render.StarVisibility;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/**
 * {@code /nightsky} client commands (work on any server; nothing is sent to it):
 * <ul>
 *   <li>{@code /nightsky}: what the sky is set to right now, plus the matching Stellarium settings</li>
 *   <li>{@code /nightsky latitude <degrees>}</li>
 *   <li>{@code /nightsky year <days>}: Minecraft days per year of seasons</li>
 *   <li>{@code /nightsky date <yyyy-mm-dd>}: make tonight that date; {@code /nightsky date +<days>}: jump ahead that
 *       many Minecraft days of the calendar (e.g. +48 = half a 96-day year)</li>
 * </ul>
 */
public final class RealNightSkyCommands {
	private RealNightSkyCommands() {}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("nightsky")
			.executes(RealNightSkyCommands::info)
			.then(literal("journal").executes(context -> {
				io.github.elixf7.realnightsky.RealNightSkyClient.requestJournal();
				return 1;
			}))
			.then(literal("latitude")
				.then(argument("degrees", DoubleArgumentType.doubleArg(-90, 90)).executes(context -> {
					RealNightSkyConfig.get().setLatitudeHere(io.github.elixf7.realnightsky.SkyModel.world(), DoubleArgumentType.getDouble(context, "degrees"), io.github.elixf7.realnightsky.SkyModel.observerZ());
					RealNightSkyConfig.changed();
					return feedback(context, RealNightSkyConfig.get().latitudeFromPosition ? "realnightsky.command.latitude.here" : "realnightsky.command.latitude",
						SkyText.latitude(RealNightSkyConfig.get().worldLatitude(io.github.elixf7.realnightsky.SkyModel.world()).latitude));
				})))
			.then(literal("year")
				.then(argument("days", IntegerArgumentType.integer(1, 100_000)).executes(context -> {
					RealNightSkyConfig.get().daysPerYear = IntegerArgumentType.getInteger(context, "days");
					RealNightSkyConfig.changed();
					return feedback(context, "realnightsky.command.year", IntegerArgumentType.getInteger(context, "days"));
				})))
			.then(literal("date")
				.then(argument("date", StringArgumentType.word()).executes(RealNightSkyCommands::setDate)))
			.then(literal("find")
				.executes(context -> {
					SkyFinder.clear();
					return feedback(context, "realnightsky.find.cleared");
				})
				.then(argument("name", StringArgumentType.greedyString())
					.suggests((context, builder) -> SharedSuggestionProvider.suggest(SkyFinder.suggestions(), builder))
					.executes(context -> {
						// Where it is (or when it's up) pops up in amethyst above the hotbar and fades, instead of filling the
						// chat (playtest, 2026-11-26). Unknown names still go to chat, so they can be read and retyped.
						String query = StringArgumentType.getString(context, "name");
						net.minecraft.network.chat.Component reply = SkyFinder.find(query);
						net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
						if (SkyFinder.known(query) && player != null) {
							player.sendOverlayMessage(reply.copy().withColor(SkyFinder.MESSAGE_COLOR));
						} else {
							context.getSource().sendFeedback(reply);
						}
						return 1;
					}))));
	}

	private static int setDate(CommandContext<FabricClientCommandSource> context) {
		String text = StringArgumentType.getString(context, "date");
		RealNightSkyConfig config = RealNightSkyConfig.get();
		SkyModel.Sky sky = SkyModel.last();
		if (text.startsWith("+") || text.startsWith("-")) {
			int days;
			try {
				days = Integer.parseInt(text.startsWith("+") ? text.substring(1) : text);
			} catch (NumberFormatException e) {
				context.getSource().sendError(Component.translatable("realnightsky.command.date.bad", text));
				return 0;
			}
			config.dateOffsetDays += days * SkyClock.daysPerMinecraftDay(config.daysPerYear);
		} else {
			LocalDate target;
			try {
				target = LocalDate.parse(text);
			} catch (DateTimeParseException e) {
				context.getSource().sendError(Component.translatable("realnightsky.command.date.bad", text));
				return 0;
			}
			if (sky == null) {
				context.getSource().sendError(Component.translatable("realnightsky.command.no_sky"));
				return 0;
			}
			// Make the noon that starts tonight's Minecraft day fall on the target date.
			long noonTicks = SkyClock.dayIndex(sky.clockTicks()) * SkyClock.TICKS_PER_DAY + SkyClock.NOON_TICK;
			double currentNoon = SkyClock.virtualJulianDay(noonTicks, config.startDate(), config.dateOffsetDays, config.daysPerYear);
			config.dateOffsetDays += AstroTime.julianDay(target, 12) - currentNoon;
		}
		RealNightSkyConfig.changed();
		return feedback(context, "realnightsky.command.date", text);
	}

	private static int info(CommandContext<FabricClientCommandSource> context) {
		SkyModel.Sky sky = SkyModel.last();
		if (sky == null) {
			context.getSource().sendError(Component.translatable("realnightsky.command.no_sky"));
			return 0;
		}
		RealNightSkyConfig config = RealNightSkyConfig.get();
		double latitude = Math.toDegrees(sky.latitude());
		double solarHours = AstroTime.wrap(sky.sunAngle() + Math.PI) / (2 * Math.PI) * 24;
		LocalDateTime utc = AstroTime.dateTime(SkyOrientation.matchingUtcJulianDay(sky.julianDay(), sky.sunAngle()));
		send(context, "realnightsky.command.info.date", AstroTime.dateTime(sky.julianDay()).toLocalDate().toString(),
			String.format(Locale.ROOT, "%02d:%02d", (int) solarHours, (int) ((solarHours % 1) * 60)),
			String.format(Locale.ROOT, "%.0f", config.daysPerYear));
		send(context, "realnightsky.command.info.sky", SkyText.hoursMinutes(sky.localSiderealTime()), SkyText.latitude(latitude));
		if (config.latitudeFromPosition) {
			RealNightSkyConfig.WorldLatitude chosen = config.worldLatitude(io.github.elixf7.realnightsky.SkyModel.world());
			send(context, "realnightsky.command.info.travel", SkyText.latitude(chosen.latitude), String.format(Locale.ROOT, "%.0f", chosen.anchorZ),
				String.format(Locale.ROOT, "%.0f", io.github.elixf7.realnightsky.astro.ObserverLatitude.blocksPerDegree(config.poleToPoleBlocks)));
		}
		float factor = SkySpriteRenderer.heightFactor();
		send(context, "realnightsky.command.info.limit",
			String.format(Locale.ROOT, "%.1f", StarVisibility.nakedEyeLimit(SkySpriteRenderer.duskLimit(), factor)),
			String.format(Locale.ROOT, "%.0f", factor * 100));
		send(context, "realnightsky.command.info.constellations",
			Component.translatable("realnightsky.config.constellation_style." + config.constellationStyle.name().toLowerCase(Locale.ROOT)),
			Component.translatable("realnightsky.config.constellation_scope." + config.constellationScope.name().toLowerCase(Locale.ROOT)),
			Constellations.aboveHorizon(sky.equatorialToWorld()));
		String pack = IrisCompat.isShaderPackInUse() ? IrisCompat.packName() : "";
		send(context, "realnightsky.command.info.look",
			Component.translatable("realnightsky.config.sky_look." + SkySpriteRenderer.look().name().toLowerCase(Locale.ROOT)),
			Component.translatable("realnightsky.config.sky_look." + config.skyLook.name().toLowerCase(Locale.ROOT)),
			!IrisCompat.isShaderPackInUse() ? Component.translatable("realnightsky.command.info.no_pack")
				: pack.isEmpty() ? Component.translatable("realnightsky.command.info.unknown_pack") : Component.literal(pack));
		if (IrisCompat.isShaderPackInUse()) {
			send(context, "realnightsky.command.info.pack", String.format(Locale.ROOT, "%.0f", IrisCompat.getSunPathRotation()),
				String.format(Locale.ROOT, "%.0f", -latitude));
		}
		send(context, "realnightsky.command.info.stellarium", SkyText.latitude(latitude),
			String.format(Locale.ROOT, "%s %02d:%02d", utc.toLocalDate(), utc.getHour(), utc.getMinute()));
		return 1;
	}

	private static void send(CommandContext<FabricClientCommandSource> context, String key, Object... args) {
		context.getSource().sendFeedback(Component.translatable(key, args));
	}

	private static int feedback(CommandContext<FabricClientCommandSource> context, String key, Object... args) {
		send(context, key, args);
		return 1;
	}
}
