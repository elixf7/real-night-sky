package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.SmallBodyTable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * What the asteroid, comet and spacecraft cards say (Phase 17), laid out like {@link PlanetCards}.
 *
 * Plain idea: where it is, what it is, how far (and how long its light, or a craft's radio signal, takes to reach
 * us), how bright for the ones you can see, and for spacecraft how long they've been flying and how fast they're
 * leaving. Comets say when they're next closest to the Sun. Everything is worked out live from tonight's sky date.
 */
final class VisitorCards {
	static final int ASTEROID_COLOR = 0xFFE6D6A8;
	static final int COMET_COLOR = 0xFFB8F0C8;
	static final int CRAFT_COLOR = 0xFFFFD27F;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

	private VisitorCards() {}

	static StarCard.Content card(SmallBodies.View view) {
		SmallBody body = view.body();
		List<Component> rows = new ArrayList<>();
		PlanetCards.constellation(view.direction(), rows);
		String kindKey = "realnightsky.body." + body.id + ".kind";
		if (Language.getInstance().has(kindKey)) {
			rows.add(Component.translatable(kindKey).withColor(CardDrawing.PLAIN));
		}
		if (view.visible()) {
			rows.add(PlanetCards.magnitude(view.magnitude()));
		}
		rows.add(Component.translatable("realnightsky.card.from_earth", distance(view.distanceAu())).withColor(CardDrawing.PLAIN));
		rows.add(Component.translatable(body.kind == SmallBody.Kind.CRAFT ? "realnightsky.card.signal_takes" : "realnightsky.card.light_takes",
			lightTime(view.lightDays())).withColor(CardDrawing.GRAY));
		double tt = SkyModel.last() == null ? Double.NaN : Planets.ttDays(SkyModel.last().julianDay());
		switch (body.kind) {
			case ASTEROID -> rows.add(fromSun(view));
			case COMET -> {
				rows.add(fromSun(view));
				rows.add(perihelion(body, tt));
			}
			case CRAFT -> {
				if (body.launch != null && !Double.isNaN(tt)) {
					LocalDate today = AstroTime.dateTime(tt + AstroTime.J2000).toLocalDate();
					long years = ChronoUnit.YEARS.between(body.launch, today);
					rows.add(Component.translatable("realnightsky.card.launched", Integer.toString(body.launch.getYear()), Long.toString(years))
						.withColor(CardDrawing.PLAIN));
				}
				if (body.estimated()) {
					rows.add(Component.translatable("realnightsky.card.jwst_orbit").withColor(CardDrawing.PLAIN));
					rows.add(Component.translatable("realnightsky.card.jwst_estimate").withColor(CardDrawing.GRAY));
				} else {
					rows.add(fromSun(view));
					rows.add(Component.translatable("realnightsky.card.leaving_sun", String.format(Locale.ROOT, "%.1f", view.radialKmS()))
						.withColor(CardDrawing.PLAIN));
				}
			}
		}
		Component fact = PlanetCards.nightlyFact("realnightsky.body." + body.id + ".fact.", 60 + body.ordinal() * 3);
		return new StarCard.Content(body.icon, Component.translatable("realnightsky.body." + body.id), color(body),
			Component.translatable("realnightsky.card.visitor." + body.kind.name().toLowerCase(Locale.ROOT)), rows, fact);
	}


	static int color(SmallBody body) {
		return switch (body.kind) {
			case ASTEROID -> ASTEROID_COLOR;
			case COMET -> COMET_COLOR;
			case CRAFT -> CRAFT_COLOR;
		};
	}

	private static Component fromSun(SmallBodies.View view) {
		return Component.translatable("realnightsky.card.from_sun", distance(view.sunDistanceAu())).withColor(CardDrawing.PLAIN);
	}

	/** "Closest to the Sun: 10 Feb 2027 (in 13 Minecraft days)", or "after 2045" when it's past our table. */
	private static Component perihelion(SmallBody body, double tt) {
		SmallBodyTable table = SkyData.smallBodies();
		double next = table == null || Double.isNaN(tt) ? Double.NaN : SmallBodies.nextPerihelion(table, body, tt);
		if (Double.isNaN(next)) {
			return Component.translatable("realnightsky.card.perihelion_unknown").withColor(CardDrawing.GRAY);
		}
		String date = AstroTime.dateTime(next + AstroTime.J2000).toLocalDate().format(DATE);
		double perDay = SkyClock.daysPerMinecraftDay(RealNightSkyConfig.get().daysPerYear);
		long days = Math.round((next - tt) / perDay);
		return Component.translatable("realnightsky.card.perihelion", date, Long.toString(days)).withColor(CardDrawing.PLAIN);
	}

	/** "1.63 AU", "172 AU", or "1.5 million km" for JWST. */
	static String distance(double au) {
		if (au < 0.1) {
			return String.format(Locale.ROOT, "%.1f million km", au * Planets.KM_PER_AU / 1e6);
		}
		return au < 10.0 ? String.format(Locale.ROOT, "%.2f AU", au) : String.format(Locale.ROOT, "%.0f AU", au);
	}

	/** "5 s", "13 min", "23 h 59 min". */
	static String lightTime(double days) {
		double minutes = days * 1440.0;
		if (minutes < 1.0) {
			return Math.round(minutes * 60.0) + " s";
		}
		if (minutes < 60.0) {
			return Math.round(minutes) + " min";
		}
		long total = Math.round(minutes);
		return (total / 60) + " h " + (total % 60) + " min";
	}
}
