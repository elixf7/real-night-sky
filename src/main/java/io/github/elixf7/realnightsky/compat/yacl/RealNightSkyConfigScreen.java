package io.github.elixf7.realnightsky.compat.yacl;

import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.BooleanControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleFieldControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import io.github.elixf7.realnightsky.astro.SkyText;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.config.ConstellationScope;
import io.github.elixf7.realnightsky.config.ConstellationStyle;
import io.github.elixf7.realnightsky.config.PlanetSize;
import io.github.elixf7.realnightsky.config.SkyLook;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Real Night Sky's settings screen, built with YACL (D-016). Only loaded when YACL is installed; opened from Mod Menu.
 * Plain idea: each option reads and writes a field of {@link RealNightSkyConfig}; "Save" writes realnightsky.json.
 */
public final class RealNightSkyConfigScreen {
	private RealNightSkyConfigScreen() {}

	public static Screen create(Screen parent) {
		RealNightSkyConfig config = RealNightSkyConfig.get();
		RealNightSkyConfig defaults = new RealNightSkyConfig();
		boolean packInUse = IrisCompat.isShaderPackInUse();
		SkyLook inUse = config.skyLook.resolve(packInUse, packInUse ? IrisCompat.packName() : "");

		Option<Double> latitude = Option.<Double>createBuilder()
			.name(Component.translatable("realnightsky.config.latitude"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.latitude.description")))
			// A typed number: the latitude where you stand in this world, to one decimal. Changing it makes that the sky
			// here (saved for this world, with your Z). Greyed out on the title screen: there is no world to set it for.
			.binding(defaults.latitude, () -> Math.round(config.latitudeAt(io.github.elixf7.realnightsky.SkyModel.world(), io.github.elixf7.realnightsky.SkyModel.observerZ()) * 10.0) / 10.0,
				value -> config.setLatitudeHere(io.github.elixf7.realnightsky.SkyModel.world(), value, io.github.elixf7.realnightsky.SkyModel.observerZ()))
			.available(net.minecraft.client.Minecraft.getInstance().level != null)
			.controller(option -> dev.isxander.yacl3.api.controller.DoubleFieldControllerBuilder.create(option).range(-90.0, 90.0)
				.formatValue(value -> Component.literal(SkyText.latitude(value))))
			.build();

		Option<Boolean> latitudeFromPosition = toggle("latitude_from_position", defaults.latitudeFromPosition,
			() -> config.latitudeFromPosition, value -> config.latitudeFromPosition = value);
		Option<Integer> poleToPole = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.pole_to_pole"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.pole_to_pole.description")))
			// Keep the sky where you stand the same when the distance changes: only the sky elsewhere moves.
			.binding(defaults.poleToPoleBlocks, () -> config.poleToPoleBlocks, value -> {
				boolean inWorld = net.minecraft.client.Minecraft.getInstance().level != null;
				double z = io.github.elixf7.realnightsky.SkyModel.observerZ();
				double here = config.latitudeAt(io.github.elixf7.realnightsky.SkyModel.world(), z);
				config.poleToPoleBlocks = value;
				if (inWorld && config.latitudeFromPosition) {
					config.setLatitudeHere(io.github.elixf7.realnightsky.SkyModel.world(), here, z);
				}
			})
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(2_000, 100_000).step(1_000)
				.valueFormatter(value -> Component.translatable("realnightsky.config.blocks", String.format(Locale.ROOT, "%,d", value))))
			.build();

		Option<Integer> yearLength = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.days_per_year"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.days_per_year.description")))
			.binding((int) Math.round(defaults.daysPerYear), () -> (int) Math.round(config.daysPerYear), value -> config.daysPerYear = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(8, 365).step(1)
				.valueFormatter(value -> Component.translatable("realnightsky.config.days", value)))
			.build();

		Option<Integer> startMonth = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.start_month"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.start_date.description")))
			.binding(defaults.startDate().getMonthValue(), () -> config.startDate().getMonthValue(),
				value -> config.setStartDate(config.startDate().getYear(), value, config.startDate().getDayOfMonth()))
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(1, 12).step(1)
				.valueFormatter(value -> Component.literal(Month.of(value).getDisplayName(TextStyle.FULL, Locale.ROOT))))
			.build();

		Option<Integer> startDay = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.start_day"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.start_date.description")))
			.binding(defaults.startDate().getDayOfMonth(), () -> config.startDate().getDayOfMonth(),
				value -> config.setStartDate(config.startDate().getYear(), config.startDate().getMonthValue(), value))
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(1, 31).step(1))
			.build();

		Option<Double> dateShift = Option.<Double>createBuilder()
			.name(Component.translatable("realnightsky.config.date_offset"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.date_offset.description")))
			.binding(defaults.dateOffsetDays, () -> config.dateOffsetDays, value -> config.dateOffsetDays = value)
			.controller(option -> DoubleFieldControllerBuilder.create(option).range(-100_000.0, 100_000.0))
			.build();

		Option<io.github.elixf7.realnightsky.config.ScopeReadout> scopeReadout = Option.<io.github.elixf7.realnightsky.config.ScopeReadout>createBuilder()
			.name(Component.translatable("realnightsky.config.scope_readout"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.scope_readout.description")))
			.binding(defaults.scopeReadout, () -> config.scopeReadout, value -> config.scopeReadout = value)
			.controller(option -> EnumControllerBuilder.create(option).enumClass(io.github.elixf7.realnightsky.config.ScopeReadout.class)
				.valueFormatter(value -> Component.translatable("realnightsky.config.scope_readout." + value.name().toLowerCase(Locale.ROOT))))
			.build();

		Option<Boolean> duskOrder = Option.<Boolean>createBuilder()
			.name(Component.translatable("realnightsky.config.dusk_order"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.dusk_order.description")))
			.binding(defaults.duskOrder, () -> config.duskOrder, value -> config.duskOrder = value)
			.controller(option -> BooleanControllerBuilder.create(option).onOffFormatter().coloured(true))
			.build();

		Option<Boolean> mountainBonus = Option.<Boolean>createBuilder()
			.name(Component.translatable("realnightsky.config.mountain_bonus"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.mountain_bonus.description")))
			.binding(defaults.mountainBonus, () -> config.mountainBonus, value -> config.mountainBonus = value)
			.controller(option -> BooleanControllerBuilder.create(option).onOffFormatter().coloured(true))
			.build();

		Option<Integer> mountainHeight = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.mountain_full_y"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.mountain_full_y.description")))
			.binding(defaults.mountainFullBonusY, () -> config.mountainFullBonusY, value -> config.mountainFullBonusY = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(100, 320).step(5)
				.valueFormatter(value -> Component.literal("Y " + value)))
			.build();

		Option<ConstellationStyle> constellationStyle = Option.<ConstellationStyle>createBuilder()
			.name(Component.translatable("realnightsky.config.constellation_style"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.constellation_style.description")))
			.binding(defaults.constellationStyle, () -> config.constellationStyle, value -> config.constellationStyle = value)
			.controller(option -> EnumControllerBuilder.create(option).enumClass(ConstellationStyle.class)
				.valueFormatter(value -> Component.translatable("realnightsky.config.constellation_style." + value.name().toLowerCase(Locale.ROOT))))
			.build();

		Option<ConstellationScope> constellationScope = Option.<ConstellationScope>createBuilder()
			.name(Component.translatable("realnightsky.config.constellation_scope"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.constellation_scope.description")))
			.binding(defaults.constellationScope, () -> config.constellationScope, value -> config.constellationScope = value)
			.controller(option -> EnumControllerBuilder.create(option).enumClass(ConstellationScope.class)
				.valueFormatter(value -> Component.translatable("realnightsky.config.constellation_scope." + value.name().toLowerCase(Locale.ROOT))))
			.build();

		Option<ConstellationDisplay> constellationDisplay = Option.<ConstellationDisplay>createBuilder()
			.name(Component.translatable("realnightsky.config.constellation_display"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.constellation_display.description")))
			.binding(ConstellationDisplay.fromConfig(defaults), () -> ConstellationDisplay.fromConfig(config),
				value -> value.writeTo(config))
			.controller(option -> EnumControllerBuilder.create(option).enumClass(ConstellationDisplay.class)
				.valueFormatter(value -> Component.translatable("realnightsky.config.constellation_display." + value.name().toLowerCase(Locale.ROOT))))
			.build();

		Option<Integer> lineBrightness = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.constellation_brightness"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.constellation_brightness.description")))
			.binding(defaults.constellationLineBrightness, () -> config.constellationLineBrightness,
				value -> config.constellationLineBrightness = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(0, 100).step(5)
				.valueFormatter(value -> Component.literal(value + "%")))
			.build();

		Option<Integer> artBrightness = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.constellation_art_brightness"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.constellation_art_brightness.description")))
			.binding(defaults.constellationArtBrightness, () -> config.constellationArtBrightness,
				value -> config.constellationArtBrightness = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(0, 200).step(5)
				.valueFormatter(value -> Component.literal(value + "%")))
			.build();

		Option<Boolean> clearScope = toggle("observatory_scope", defaults.observatoryScope, () -> config.observatoryScope, value -> config.observatoryScope = value);
		Option<Integer> starSize = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.spyglass_star_size"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.spyglass_star_size.description")))
			.binding(defaults.spyglassStarSize, () -> config.spyglassStarSize, value -> config.spyglassStarSize = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(100, 400).step(10)
				.valueFormatter(value -> Component.literal(value + "%")))
			.build();
		Option<Boolean> faintStars = toggle("spyglass_faint_stars", defaults.spyglassFaintStars, () -> config.spyglassFaintStars,
			value -> config.spyglassFaintStars = value);
		Option<Boolean> selectionLabel = toggle("selection_label", defaults.selectionLabel, () -> config.selectionLabel,
			value -> config.selectionLabel = value);
		Option<Integer> chime = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.chime_volume"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.chime_volume.description")))
			.binding(defaults.chimeVolume, () -> config.chimeVolume, value -> config.chimeVolume = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(0, 100).step(5)
				.valueFormatter(value -> Component.literal(value + "%")))
			.build();
		Option<Boolean> scrollZoom = toggle("scroll_zoom", defaults.scrollZoom, () -> config.scrollZoom, value -> config.scrollZoom = value);
		Option<Boolean> toggleZoom = toggle("toggle_zoom", defaults.toggleZoom, () -> config.toggleZoom, value -> config.toggleZoom = value);
		Option<Integer> maxZoom = Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config.max_zoom"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.max_zoom.description")))
			.binding(defaults.maxZoom, () -> config.maxZoom, value -> config.maxZoom = value)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(40, 80).step(20)
				.valueFormatter(value -> Component.literal(value + "×")))
			.build();
		Option<Boolean> autoTrack = toggle("auto_track", defaults.autoTrack, () -> config.autoTrack, value -> config.autoTrack = value);

		Option<Boolean> showPlanets = toggle("show_planets", defaults.showPlanets, () -> config.showPlanets, value -> config.showPlanets = value);
		Option<PlanetSize> planetSize = Option.<PlanetSize>createBuilder()
			.name(Component.translatable("realnightsky.config.planet_size"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.planet_size.description")))
			.binding(defaults.planetSize, () -> config.planetSize, value -> config.planetSize = value)
			.controller(option -> EnumControllerBuilder.create(option).enumClass(PlanetSize.class)
				.valueFormatter(value -> Component.translatable("realnightsky.config.planet_size." + value.name().toLowerCase(Locale.ROOT))))
			.build();
		Option<Boolean> showMoons = toggle("show_moons", defaults.showMoons, () -> config.showMoons, value -> config.showMoons = value);
		Option<Boolean> showPath = toggle("show_planet_path", defaults.showPlanetPath, () -> config.showPlanetPath,
			value -> config.showPlanetPath = value);

		Option<Boolean> showMilkyWay = toggle("show_milky_way", defaults.showMilkyWay, () -> config.showMilkyWay, value -> config.showMilkyWay = value);
		Option<Integer> milkyWayBrightness = percent("milky_way_brightness", defaults.milkyWayBrightness, () -> config.milkyWayBrightness,
			value -> config.milkyWayBrightness = value);
		Option<Boolean> milkyWayDust = toggle("milky_way_dust", defaults.milkyWayDust, () -> config.milkyWayDust, value -> config.milkyWayDust = value);
		Option<Boolean> showDeepSky = toggle("show_deep_sky", defaults.showDeepSky, () -> config.showDeepSky, value -> config.showDeepSky = value);
		Option<Integer> deepSkyBrightness = percent("deep_sky_brightness", defaults.deepSkyBrightness, () -> config.deepSkyBrightness,
			value -> config.deepSkyBrightness = value);
		// Phase 17: asteroids, comets and spacecraft (all on by default, playtest 2026-11-27).
		Option<Boolean> showAsteroids = toggle("show_asteroids", defaults.showAsteroids, () -> config.showAsteroids,
			value -> config.showAsteroids = value);
		Option<Boolean> showComets = toggle("show_comets", defaults.showComets, () -> config.showComets, value -> config.showComets = value);
		Option<Boolean> showSpacecraft = toggle("show_spacecraft", defaults.showSpacecraft, () -> config.showSpacecraft,
			value -> config.showSpacecraft = value);
		Option<Boolean> faintMarkers = toggle("faint_visitor_markers", defaults.faintVisitorMarkers, () -> config.faintVisitorMarkers,
			value -> config.faintVisitorMarkers = value);

		Option<Boolean> journal = toggle("journal", defaults.journalEnabled, () -> config.journalEnabled, value -> config.journalEnabled = value);
		Option<Boolean> journalHint = toggle("journal_hint", defaults.journalHint, () -> config.journalHint, value -> config.journalHint = value);
		Option<Boolean> atlasRevealAll = toggle("atlas_reveal_all", defaults.atlasRevealAll, () -> config.atlasRevealAll,
			value -> config.atlasRevealAll = value);
		Option<Boolean> achievements = toggle("achievements", defaults.achievementsEnabled, () -> config.achievementsEnabled,
			value -> config.achievementsEnabled = value);
		Option<Boolean> achievementToasts = toggle("achievement_toasts", defaults.achievementToasts, () -> config.achievementToasts,
			value -> config.achievementToasts = value);
		Option<Boolean> achievementFanfare = toggle("achievement_fanfare", defaults.achievementFanfare, () -> config.achievementFanfare,
			value -> config.achievementFanfare = value);
		ButtonOption resetJournal = ButtonOption.createBuilder()
			.name(Component.translatable("realnightsky.config.journal_reset"))
			.description(OptionDescription.of(Component.translatable("realnightsky.config.journal_reset.description")))
			.action(screen -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
				if (yes) {
					io.github.elixf7.realnightsky.Journal.reset();
				}
				net.minecraft.client.Minecraft.getInstance().gui.setScreen(screen);
			}, Component.translatable("realnightsky.config.journal_reset.title"), Component.translatable("realnightsky.config.journal_reset.message"))))
			.build();

		Option<Integer> starBrightness = percent("star_brightness", defaults.starBrightness, () -> config.starBrightness,
			value -> config.starBrightness = value);

		YetAnotherConfigLib settings = YetAnotherConfigLib.createBuilder()
			.title(Component.translatable("realnightsky.config.title"))
			.category(ConfigCategory.createBuilder()
				.name(Component.translatable("realnightsky.config.category.sky"))
				.tooltip(Component.translatable("realnightsky.config.category.sky.description"))
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.in_the_sky").withColor(0xE0915A))
					.option(showPlanets)
					.option(showMilkyWay)
					.option(showDeepSky)
					.option(showAsteroids)
					.option(showComets)
					.option(showSpacecraft)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.brightness").withColor(0xE0915A))
					.option(LabelOption.create(Component.translatable("realnightsky.config.group.brightness.note")))
					.option(starBrightness)
					.option(milkyWayBrightness)
					.option(deepSkyBrightness)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.constellations").withColor(0xE0915A))
					.option(constellationStyle)
					.option(constellationDisplay)
					.option(constellationScope)
					.option(lineBrightness)
					.option(artBrightness)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.more").withColor(0xE0915A))
					.collapsed(true)
					.option(duskOrder)
					.option(mountainBonus)
					.option(mountainHeight)
					.option(milkyWayDust)
					.option(showMoons)
					.option(planetSize)
					.option(showPath)
					.option(faintMarkers)
					.build())
				.build())
			.category(ConfigCategory.createBuilder()
				.name(Component.translatable("realnightsky.config.category.spyglass"))
				.tooltip(Component.translatable("realnightsky.config.category.spyglass.description"))
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.view_and_zoom").withColor(0xE0915A))
					.option(clearScope)
					.option(scopeReadout)
					.option(scrollZoom)
					.option(toggleZoom)
					.option(maxZoom)
					.option(autoTrack)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.spyglass_stars").withColor(0xE0915A))
					.collapsed(true)
					.option(faintStars)
					.option(starSize)
					.option(selectionLabel)
					.option(chime)
					.build())
				.build())
			.category(ConfigCategory.createBuilder()
				.name(Component.translatable("realnightsky.config.category.atlas"))
				.tooltip(Component.translatable("realnightsky.config.category.atlas.description"))
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.journal").withColor(0xE0915A))
					.option(journal)
					.option(journalHint)
					.option(atlasRevealAll)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.achievements").withColor(0xE0915A))
					.option(achievements)
					.option(achievementToasts)
					.option(achievementFanfare)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.atlas_data").withColor(0xE0915A))
					.collapsed(true)
					.option(resetJournal)
					.build())
				.build())
			.category(ConfigCategory.createBuilder()
				.name(Component.translatable("realnightsky.config.category.calendar"))
				.tooltip(Component.translatable("realnightsky.config.category.calendar.description"))
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.observer").withColor(0xE0915A))
					.option(latitude)
					.option(latitudeFromPosition)
					.option(poleToPole)
					.option(yearLength)
					.build())
				.group(OptionGroup.createBuilder()
					.name(Component.translatable("realnightsky.config.group.start_date").withColor(0xE0915A))
					.collapsed(true)
					.option(startMonth)
					.option(startDay)
					.option(dateShift)
					.build())
				.build())
			.category(ConfigCategory.createBuilder()
				.name(Component.translatable("realnightsky.config.tuning.title"))
				.tooltip(Component.translatable("realnightsky.config.tuning.description"))
				.group(tips(SkyLook.COMPLEMENTARY, inUse, 4))
				.group(tips(SkyLook.VANILLA, inUse, 2))
				.group(tips(SkyLook.OTHER_SHADERS, inUse, 3))
				.build())
			.save(RealNightSkyConfig::changed)
			.build();
		return new RealNightSkySettingsPage(settings, parent);
	}

	/**
	 * One look's tips: settings outside Real Night Sky that change how the night looks (plan E; sources in the Phase 11
	 * research, section 5). The group for the look in use when the screen opens starts expanded; the others start collapsed.
	 */
	private static OptionGroup tips(SkyLook look, SkyLook inUse, int count) {
		String key = "realnightsky.config.tuning." + look.name().toLowerCase(Locale.ROOT);
		OptionGroup.Builder group = OptionGroup.createBuilder()
			.name(Component.translatable(key).withColor(0xE0915A))
			.collapsed(look != inUse);
		for (int i = 1; i <= count; i++) {
			group.option(LabelOption.create(Component.translatable(key + "." + i)));
		}
		return group.build();
	}

	private static Option<Integer> percent(String name, int defaultValue, java.util.function.Supplier<Integer> getter,
			java.util.function.Consumer<Integer> setter) {
		return Option.<Integer>createBuilder()
			.name(Component.translatable("realnightsky.config." + name))
			.description(OptionDescription.of(Component.translatable("realnightsky.config." + name + ".description")))
			.binding(defaultValue, getter, setter)
			.controller(option -> IntegerSliderControllerBuilder.create(option).range(0, 200).step(5)
				.valueFormatter(value -> Component.literal(value + "%")))
			.build();
	}

	private static Option<Boolean> toggle(String name, boolean defaultValue, java.util.function.Supplier<Boolean> getter,
			java.util.function.Consumer<Boolean> setter) {
		return Option.<Boolean>createBuilder()
			.name(Component.translatable("realnightsky.config." + name))
			.description(OptionDescription.of(Component.translatable("realnightsky.config." + name + ".description")))
			.binding(defaultValue, getter, setter)
			.controller(option -> BooleanControllerBuilder.create(option).onOffFormatter().coloured(true))
			.build();
	}

	private enum ConstellationDisplay {
		HELD(false, false),
		HELD_OR_ZOOMED(false, true),
		OUTSIDE_SCOPE(true, false),
		ALWAYS(true, true);

		private final boolean withoutSpyglass;
		private final boolean inSpyglass;

		ConstellationDisplay(boolean withoutSpyglass, boolean inSpyglass) {
			this.withoutSpyglass = withoutSpyglass;
			this.inSpyglass = inSpyglass;
		}

		static ConstellationDisplay fromConfig(RealNightSkyConfig config) {
			if (config.constellationsWithoutSpyglass) {
				return config.constellationsInSpyglass ? ALWAYS : OUTSIDE_SCOPE;
			}
			return config.constellationsInSpyglass ? HELD_OR_ZOOMED : HELD;
		}

		void writeTo(RealNightSkyConfig config) {
			config.constellationsWithoutSpyglass = withoutSpyglass;
			config.constellationsInSpyglass = inSpyglass;
		}
	}
}
