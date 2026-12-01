package io.github.elixf7.realnightsky.astro;

import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Facts worked out from the deep-sky catalog itself (Phase 16), for the ~600 objects without hand-written ones, and
 * as extras for those with them. No Minecraft imports, so it's unit-tested.
 *
 * Plain idea: from what the catalog knows (type, size, brightness, distance, which list it's on, what's near it)
 * we can say true, simple things: "about a third of the full Moon across", "the 12th brightest galaxy in the sky",
 * "its light left it 54 million years ago", "its nearest neighbor here is M87, 1.4° away".
 */
public final class DeepSkyFacts {
	/** The full Moon is about 31 arcminutes across. */
	static final float MOON_ARCMIN = 31.0F;
	/** The Large Magellanic Cloud's id: objects drawn inside it get a "this is in another galaxy" fact. */
	private static final String[] CLOUDS = {"lmc", "smc"};

	private static @Nullable DeepSkyCatalog ranked;
	private static final Map<String, Integer> RANK = new HashMap<>();
	private static final Map<Kind, Integer> COUNT = new HashMap<>();

	private DeepSkyFacts() {}

	/** Every computed fact for an object, most interesting first. */
	public static List<Text> facts(DeepSkyCatalog catalog, Entry e) {
		List<Text> out = new ArrayList<>();
		@Nullable Entry cloud = cloudAround(catalog, e);
		if (cloud != null) {
			out.add(Text.tr("realnightsky.dsofact.in_cloud", Text.tr("realnightsky.dso." + cloud.id()), years(cloud.distanceLy())));
		}
		if (e.caldwell() > 0) {
			out.add(Text.tr("realnightsky.dsofact.caldwell", Integer.toString(e.caldwell())));
		}
		Integer rank = rank(catalog, e);
		if (rank != null && e.kind() != Kind.DARK_NEBULA) {
			Text kind = Text.tr("realnightsky.dsofact.kinds." + e.kind().name().toLowerCase(Locale.ROOT));
			out.add(rank == 1 ? Text.tr("realnightsky.dsofact.rank_first", kind)
				: Text.tr("realnightsky.dsofact.rank", StarFacts.ordinal(rank), kind, Integer.toString(COUNT.get(e.kind()))));
		}
		out.add(Text.tr("realnightsky.dsofact.type." + e.type()));
		out.add(size(e));
		if (e.distanceLy() > 0 && cloud == null) {
			out.add(Text.tr("realnightsky.dsofact.light_left", years(e.distanceLy())));
		}
		@Nullable Entry near = nearest(catalog, e);
		if (near != null) {
			out.add(Text.tr("realnightsky.dsofact.neighbor", Text.tr("realnightsky.dso." + near.id()), angle(separationDeg(e, near))));
		}
		if (!e.alsoKnownAs().isEmpty()) {
			out.add(Text.tr("realnightsky.dsofact.also", String.join(", ", e.alsoKnownAs())));
		}
		if (!e.nakedEye() && e.magnitude() < 90) {
			out.add(Text.tr(e.magnitude() <= 6.0F ? "realnightsky.dsofact.eye_dark_sky" : "realnightsky.dsofact.spyglass"));
		}
		return out;
	}

	/** Its size against the full Moon. */
	static Text size(Entry e) {
		float major = e.major();
		if (major >= MOON_ARCMIN * 1.5F) {
			return Text.tr("realnightsky.dsofact.size_moons", Integer.toString(Math.round(major / MOON_ARCMIN)));
		}
		if (major >= MOON_ARCMIN * 0.75F) {
			return Text.tr("realnightsky.dsofact.size_moon");
		}
		int fit = Math.round(MOON_ARCMIN / Math.max(0.01F, major));
		return Text.tr("realnightsky.dsofact.size_fits", String.format(Locale.ROOT, "%,d", Math.max(2, fit)));
	}

	/** Light-years (or years) in words: "650", "18,000", "2.4 million", "54 million", "1.2 billion". */
	static Text years(double n) {
		if (n >= 1e9) {
			return Text.tr("realnightsky.fact.billion", String.format(Locale.ROOT, "%.1f", n / 1e9));
		}
		if (n >= 1e6) {
			return Text.tr("realnightsky.fact.million", String.format(Locale.ROOT, n >= 1e7 ? "%.0f" : "%.1f", n / 1e6));
		}
		long rounded = n < 1000 ? Math.round(n / 10.0) * 10 : n < 10000 ? Math.round(n / 100.0) * 100 : Math.round(n / 1000.0) * 1000;
		return Text.lit(String.format(Locale.ROOT, "%,d", Math.max(10, rounded)));
	}

	/** "1.4°" or, under half a degree, "25′". */
	static String angle(double degrees) {
		return degrees >= 0.5 ? String.format(Locale.ROOT, "%.1f°", degrees) : Math.max(1, Math.round(degrees * 60)) + "′";
	}

	/** Its brightness rank among objects of its kind (1 = brightest), or null when its magnitude isn't known. */
	static @Nullable Integer rank(DeepSkyCatalog catalog, Entry e) {
		synchronized (RANK) {
			if (ranked != catalog) {
				RANK.clear();
				COUNT.clear();
				Map<Kind, List<Entry>> byKind = new HashMap<>();
				for (Entry x : catalog.entries) {
					if (!Float.isNaN(x.cardMagnitude())) {
						byKind.computeIfAbsent(x.kind(), k -> new ArrayList<>()).add(x);
					}
				}
				for (Map.Entry<Kind, List<Entry>> group : byKind.entrySet()) {
					List<Entry> list = group.getValue();
					list.sort((a, b) -> Float.compare(a.cardMagnitude(), b.cardMagnitude()));
					for (int i = 0; i < list.size(); i++) {
						RANK.put(list.get(i).id(), i + 1);
					}
					COUNT.put(group.getKey(), list.size());
				}
				ranked = catalog;
			}
			return RANK.get(e.id());
		}
	}

	/** The nearest other object on the list that has its own picture or card (not the part it's drawn inside). */
	static @Nullable Entry nearest(DeepSkyCatalog catalog, Entry e) {
		Entry best = null;
		double bestCos = -2;
		double[] d = e.direction();
		for (Entry x : catalog.entries) {
			if (x == e || x.kind() == Kind.DARK_NEBULA || x.source().equals(e.source())) {
				continue;
			}
			double[] o = x.direction();
			double cos = d[0] * o[0] + d[1] * o[1] + d[2] * o[2];
			if (cos > bestCos) {
				bestCos = cos;
				best = x;
			}
		}
		return best;
	}

	static double separationDeg(Entry a, Entry b) {
		double[] p = a.direction(), q = b.direction();
		return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, p[0] * q[0] + p[1] * q[1] + p[2] * q[2]))));
	}

	/** The Magellanic Cloud a card-only object is drawn inside, if any. */
	static @Nullable Entry cloudAround(DeepSkyCatalog catalog, Entry e) {
		if (!e.partOnly()) {
			return null;
		}
		for (String id : CLOUDS) {
			Entry cloud = catalog.byId(id);
			if (cloud != null && separationDeg(e, cloud) * 60 < cloud.major() / 2) {
				return cloud;
			}
		}
		return null;
	}
}
