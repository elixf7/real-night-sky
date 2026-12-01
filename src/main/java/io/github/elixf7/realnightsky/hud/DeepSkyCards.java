package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.astro.DeepSkyFacts;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * What the deep-sky cards say (Phase 9).
 *
 * Plain idea: like the planet cards. The name in light purple (Minecraft's "epic" color), the kind of object, a few
 * plain facts (catalog number, constellation, type, brightness, distance, size), then one fun fact that changes each
 * in-game night. Naked-eye objects have two fact sets, like the planets: one for just holding the spyglass and one
 * for looking through it ("up close"); the rest have one.
 */
final class DeepSkyCards {
	static final int NAME_COLOR = 0xFFFF55FF;
	/** The full Moon is about 31 arcminutes across. */
	private static final float MOON_ARCMIN = 31.0F;
	private static final Map<String, Integer> FACT_COUNTS = new HashMap<>();

	private DeepSkyCards() {}

	static StarCard.Content card(Entry e, boolean scoped) {
		List<Component> rows = new ArrayList<>();
		// Messier or Caldwell number first, then the NGC/IC name (Phase 16: ~600 objects have only that one).
		MutableComponent catalogRow = e.messier() > 0 ? Component.literal("Messier " + e.messier())
			: e.caldwell() > 0 ? Component.translatable("realnightsky.dso.caldwell", Integer.toString(e.caldwell()))
			: Component.literal(e.designation());
		catalogRow.withColor(CardDrawing.PLAIN);
		boolean numbered = e.messier() > 0 || e.caldwell() > 0;
		if (numbered && !e.designation().isEmpty() && !e.source().startsWith("M0")) {
			catalogRow.append(Component.literal(" · " + e.designation()).withColor(CardDrawing.GRAY));
		}
		if (e.messier() > 0 && e.caldwell() > 0) {
			catalogRow.append(Component.literal(" · ").withColor(CardDrawing.GRAY))
				.append(Component.translatable("realnightsky.dso.caldwell", Integer.toString(e.caldwell())).withColor(CardDrawing.GRAY));
		}
		if (!catalogRow.getString().isEmpty()) {
			rows.add(catalogRow);
		}
		Component constellation = Component.translatable("realnightsky.constellation." + e.constellation()).withColor(CardDrawing.AQUA);
		rows.add(Component.translatable("realnightsky.card.in", constellation).withColor(CardDrawing.GRAY));
		rows.add(Component.translatable("realnightsky.dso.type." + e.type()).withColor(CardDrawing.PLAIN));
		if (!Float.isNaN(e.cardMagnitude())) {
			MutableComponent magnitude = Component.translatable("realnightsky.card.magnitude", String.format(Locale.ROOT, "%.1f", e.cardMagnitude()))
				.withColor(CardDrawing.PLAIN);
			String hint = e.nakedEye() ? StarDescriber.brightnessWord(Math.max(e.cardMagnitude(), 1.0F)) : "spyglass";
			rows.add(magnitude.append(Component.translatable("realnightsky.card.magnitude_hint." + hint).withColor(CardDrawing.GRAY)));
		} else if (e.kind() != DeepSkyCatalog.Kind.DARK_NEBULA) {
			rows.add(Component.translatable("realnightsky.dso.magnitude_glow").withColor(CardDrawing.PLAIN));
		}
		if (e.distanceLy() > 0) {
			rows.add(Component.translatable("realnightsky.dso.distance", distance(e.distanceLy())).withColor(CardDrawing.PLAIN));
		}
		rows.add(size(e));

		boolean twoSets = e.nakedEye() && FACT_COUNTS.computeIfAbsent("realnightsky.dso." + e.id() + ".hold.", DeepSkyCards::countFacts) > 0;
		String set = twoSets ? (scoped ? "zoom" : "hold") : "fact";
		Component fact = nightlyFact("realnightsky.dso." + e.id() + "." + set + ".", e.id().hashCode() & 0xFF);
		if (fact.getString().isEmpty()) {
			fact = computedFact(e); // Phase 16: objects without hand-written facts
		}
		String kind = "realnightsky.dso.kind." + e.kind().name().toLowerCase(Locale.ROOT);
		Component subtitle = twoSets && scoped ? Component.translatable("realnightsky.dso.up_close", Component.translatable(kind))
			: Component.translatable(kind);
		return new StarCard.Content(e.kind().icon, Component.translatable("realnightsky.dso." + e.id()), NAME_COLOR, subtitle, rows, fact);
	}

	/** Tonight's computed fact (astro/DeepSkyFacts), a different one each in-game night. */
	private static Component computedFact(Entry e) {
		DeepSkyCatalog catalog = SkyData.deepSky();
		if (catalog == null) {
			return Component.empty();
		}
		List<StarDescriber.Text> facts = DeepSkyFacts.facts(catalog, e);
		if (facts.isEmpty()) {
			return Component.empty();
		}
		long night = Nightly.night();
		return CardDrawing.component(facts.get((int) Math.floorMod(night + (e.id().hashCode() & 0xFF), (long) facts.size())));
	}

	/** Every computed fact, one paragraph each (for the journal's Facts view). */
	static List<Component> computedFacts(Entry e) {
		DeepSkyCatalog catalog = SkyData.deepSky();
		List<Component> out = new ArrayList<>();
		if (catalog != null) {
			for (StarDescriber.Text t : DeepSkyFacts.facts(catalog, e)) {
				out.add(CardDrawing.component(t));
			}
		}
		return out;
	}

	/** "2.5 million", "1,340", "about 25,000"-style distances. */
	static String distance(long ly) {
		if (ly >= 1_000_000L) {
			double millions = ly / 1.0e6;
			return (millions < 10 ? String.format(Locale.ROOT, "%.1f", millions) : Long.toString(Math.round(millions))) + " million";
		}
		return String.format(Locale.ROOT, "%,d", ly);
	}

	/** Its size: in full Moons when it's big, else in arcminutes. */
	private static Component size(Entry e) {
		if (e.major() >= MOON_ARCMIN * 0.75F) {
			float moons = e.major() / MOON_ARCMIN;
			String n = moons < 2.0F ? String.format(Locale.ROOT, "%.1f", moons) : Integer.toString(Math.round(moons));
			return Component.translatable("realnightsky.dso.size_moons", n).withColor(CardDrawing.PLAIN);
		}
		String arcmin = e.major() < 10 ? String.format(Locale.ROOT, "%.1f", e.major()) : Integer.toString(Math.round(e.major()));
		return Component.translatable("realnightsky.dso.size_arcmin", arcmin).withColor(CardDrawing.PLAIN);
	}

	/** One fact from a numbered set, a different one each in-game night (changing at noon, like the planets). */
	private static Component nightlyFact(String prefix, int offset) {
		int count = FACT_COUNTS.computeIfAbsent(prefix, DeepSkyCards::countFacts);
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

	static void reload() {
		FACT_COUNTS.clear();
	}
}
