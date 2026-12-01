package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.ConstellationLookup;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.SolarSystem.Moon;
import io.github.elixf7.realnightsky.astro.SolarSystem.MoonView;
import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import io.github.elixf7.realnightsky.astro.SolarSystem.PlanetView;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.astro.StarIndex;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * What the planet and moon cards say (Phase 8), built fresh each frame from tonight's {@link SolarSystem.Snapshot}.
 *
 * Plain idea: a few live lines (where it is, what it is, how bright and far, how lit, whether it's moving
 * backward), then one fun fact. Each planet has two sets of ~20 facts (playtest, 2026-11-24): a <b>holding</b> set for
 * when you just hold the spyglass, and a <b>zoomed</b> set about what the spyglass shows and the probes that went
 * there. The fact changes once per in-game night (at noon, so it stays put all night).
 */
final class PlanetCards {
	static final int PLANET_COLOR = 0xFF55FFFF;  // aqua, like a rare item
	static final int MOON_COLOR = 0xFFC9A8FF;    // light purple
	private static final int RETROGRADE_COLOR = 0xFFFFD27F;
	/** Light-minutes per astronomical unit. */
	private static final double LIGHT_MINUTES_PER_AU = 8.316746;
	/** Orbital periods (days) for the moon cards. */
	private static final Map<Moon, Double> PERIOD_DAYS = Map.ofEntries(Map.entry(Moon.IO, 1.769), Map.entry(Moon.EUROPA, 3.551),
		Map.entry(Moon.GANYMEDE, 7.155), Map.entry(Moon.CALLISTO, 16.689), Map.entry(Moon.TITAN, 15.945), Map.entry(Moon.RHEA, 4.518),
		Map.entry(Moon.TETHYS, 1.888), Map.entry(Moon.DIONE, 2.737), Map.entry(Moon.IAPETUS, 79.331), Map.entry(Moon.ENCELADUS, 1.370),
		Map.entry(Moon.TITANIA, 8.706), Map.entry(Moon.OBERON, 13.463), Map.entry(Moon.TRITON, 5.877));
	private static final Map<String, Integer> FACT_COUNTS = new HashMap<>();

	private PlanetCards() {}

	/** A planet's card; {@code zoomed} picks the fact set. */
	static StarCard.Content planet(PlanetView view, SolarSystem.Snapshot snapshot, boolean zoomed) {
		Planet planet = view.planet();
		List<Component> rows = new ArrayList<>();
		constellation(view.direction(), rows);
		rows.add(Component.translatable("realnightsky.planet.kind." + planet.kind).withColor(CardDrawing.PLAIN));
		rows.add(magnitude(view.magnitude()));
		rows.add(distance(view.distanceAu()));
		switch (planet) {
			case MERCURY, VENUS, MARS -> rows.add(Component.translatable("realnightsky.card.lit",
				Integer.toString((int) Math.round(view.phaseFraction() * 100))).withColor(CardDrawing.PLAIN));
			case JUPITER -> {
				int visible = 0;
				for (MoonView moon : snapshot.moons()) {
					if (moon.moon().planet == Planet.JUPITER && !moon.hidden()) {
						visible++;
					}
				}
				rows.add(Component.translatable("realnightsky.card.moons_in_view", Integer.toString(visible)).withColor(CardDrawing.PLAIN));
			}
			case SATURN -> rows.add(Component.translatable("realnightsky.card.ring_tilt",
				Integer.toString((int) Math.round(Math.abs(view.ringTilt())))).withColor(CardDrawing.PLAIN));
			default -> {
				// no extra line
			}
		}
		if (view.retrograde()) {
			rows.add(Component.translatable("realnightsky.card.retrograde").withColor(RETROGRADE_COLOR));
		}
		String set = zoomed ? "zoom" : "hold";
		Component fact = nightlyFact("realnightsky.planet." + planet.id + "." + set + ".", planet.ordinal() * 7 + (zoomed ? 3 : 0));
		String subtitle = planet == Planet.PLUTO ? "realnightsky.card.pluto" : zoomed ? "realnightsky.card.planet_zoomed" : "realnightsky.card.planet";
		return new StarCard.Content("planet_" + planet.id, Component.translatable("realnightsky.planet." + planet.id), PLANET_COLOR,
			Component.translatable(subtitle), rows, fact);
	}

	/**
	 * Two planets within a few degrees of each other (a conjunction): both names, how far apart, where, and a
	 * conjunction fact that changes each night.
	 */
	static StarCard.Content conjunction(SolarSystem.Snapshot snapshot, Planet focus, Planet partner) {
		PlanetView a = snapshot.planet(focus);
		PlanetView b = snapshot.planet(partner);
		double[] da = a.direction();
		double[] db = b.direction();
		double degrees = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, da[0] * db[0] + da[1] * db[1] + da[2] * db[2]))));
		List<Component> rows = new ArrayList<>();
		constellation(da, rows);
		rows.add(Component.translatable("realnightsky.card.conjunction_apart", String.format(Locale.ROOT, "%.1f", degrees)).withColor(CardDrawing.PLAIN));
		rows.add(Component.translatable("realnightsky.card.conjunction_moon_widths", Long.toString(Math.max(1, Math.round(degrees * 2.0))))
			.withColor(CardDrawing.GRAY));
		for (PlanetView v : new PlanetView[] {a, b}) {
			rows.add(Component.translatable("realnightsky.card.conjunction_member", Component.translatable("realnightsky.planet." + v.planet().id),
				String.format(Locale.ROOT, "%.1f", v.magnitude()), distanceText(v.distanceAu())).withColor(CardDrawing.PLAIN));
		}
		Component name = Component.translatable("realnightsky.card.conjunction_name", Component.translatable("realnightsky.planet." + focus.id),
			Component.translatable("realnightsky.planet." + partner.id));
		return new StarCard.Content("planet_" + focus.id, name, CardDrawing.NAMED, Component.translatable("realnightsky.card.conjunction"),
			rows, nightlyFact("realnightsky.conjunction.fact.", focus.ordinal() + partner.ordinal()));
	}

	/** A moon's card (moons are only picked through the spyglass). */
	static StarCard.Content moon(MoonView view, SolarSystem.Snapshot snapshot) {
		Moon moon = view.moon();
		List<Component> rows = new ArrayList<>();
		rows.add(Component.translatable("realnightsky.moon." + moon.id + ".kind").withColor(CardDrawing.PLAIN));
		rows.add(magnitude(view.magnitude())); // Iapetus's changes with which side faces us
		rows.add(Component.translatable("realnightsky.card.orbit_days",
			String.format(Locale.ROOT, "%.1f", PERIOD_DAYS.get(moon))).withColor(CardDrawing.PLAIN));
		Component subtitle = Component.translatable("realnightsky.card.moon_of", Component.translatable("realnightsky.planet." + moon.planet.id));
		Component fact = nightlyFact("realnightsky.moon." + moon.id + ".fact.", 40 + moon.ordinal() * 5);
		return new StarCard.Content("moon_" + moon.id, Component.translatable("realnightsky.moon." + moon.id), MOON_COLOR, subtitle, rows, fact);
	}

	static void constellation(double[] direction, List<Component> rows) {
		StarIndex index = SkyData.index();
		String code = index == null ? null : ConstellationLookup.near(index, direction);
		if (code != null) {
			Component name = Component.translatable("realnightsky.constellation." + code).withColor(CardDrawing.AQUA);
			rows.add(Component.translatable("realnightsky.card.in", name).withColor(CardDrawing.GRAY));
		}
	}

	static Component magnitude(double magnitude) {
		MutableComponent text = Component.translatable("realnightsky.card.magnitude", String.format(Locale.ROOT, "%.1f", magnitude))
			.withColor(CardDrawing.PLAIN);
		String hint = magnitude > 9.5 ? "too_faint" : StarDescriber.brightnessWord((float) magnitude);
		return text.append(Component.translatable("realnightsky.card.magnitude_hint." + hint).withColor(CardDrawing.GRAY));
	}

	private static String distanceText(double au) {
		double minutes = au * LIGHT_MINUTES_PER_AU;
		return minutes < 60.0 ? Math.round(minutes) + " min" : String.format(Locale.ROOT, "%.1f h", minutes / 60.0);
	}

	private static Component distance(double au) {
		double minutes = au * LIGHT_MINUTES_PER_AU;
		if (minutes < 60.0) {
			String value = minutes < 10.0 ? String.format(Locale.ROOT, "%.1f", minutes) : Long.toString(Math.round(minutes));
			return Component.translatable("realnightsky.card.light_minutes", value).withColor(CardDrawing.PLAIN);
		}
		return Component.translatable("realnightsky.card.light_hours", String.format(Locale.ROOT, "%.1f", minutes / 60.0))
			.withColor(CardDrawing.PLAIN);
	}

	/**
	 * One fact from a numbered set ({@code prefix + 1}, {@code prefix + 2}, ...), a different one each in-game night.
	 * The night count changes at noon, so the fact holds all night.
	 */
	static Component nightlyFact(String prefix, int offset) {
		int count = FACT_COUNTS.computeIfAbsent(prefix, PlanetCards::countFacts);
		if (count == 0) {
			return Component.empty();
		}
		SkyModel.Sky sky = SkyModel.last();
		long night = sky == null ? 0 : Math.floorDiv(sky.clockTicks() - 6000L, 24000L);
		int k = (int) Math.floorMod(night + offset, (long) count) + 1;
		return Component.translatable(prefix + k);
	}

	private static int countFacts(String prefix) {
		int n = 0;
		while (Language.getInstance().has(prefix + (n + 1))) {
			n++;
		}
		return n;
	}

	/** Forget the fact counts (after a language or resource reload). */
	static void reload() {
		FACT_COUNTS.clear();
	}

	static @Nullable PlanetView view(SolarSystem.Snapshot snapshot, Planet planet) {
		for (PlanetView view : snapshot.planets()) {
			if (view.planet() == planet) {
				return view;
			}
		}
		return null;
	}

	static @Nullable MoonView view(SolarSystem.Snapshot snapshot, Moon moon) {
		for (MoonView view : snapshot.moons()) {
			if (view.moon() == moon) {
				return view;
			}
		}
		return null;
	}
}
