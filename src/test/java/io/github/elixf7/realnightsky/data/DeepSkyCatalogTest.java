package io.github.elixf7.realnightsky.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Phase 16: the expanded deep-sky catalog (Caldwell + OpenNGC to magnitude 10.5). */
class DeepSkyCatalogTest {
	private static DeepSkyCatalog catalog;

	@BeforeAll
	static void load() throws IOException {
		catalog = DeepSkyCatalog.loadBundled();
	}

	@Test
	void allCaldwellObjectsOnce() {
		Set<Integer> seen = new HashSet<>();
		for (Entry e : catalog.entries) {
			if (e.caldwell() > 0) {
				assertTrue(seen.add(e.caldwell()), "Caldwell " + e.caldwell() + " twice");
			}
		}
		assertEquals(109, seen.size());
		// The five that were already in the mod kept their ids (saved progress).
		assertEquals("double_cluster", catalog.caldwell(14).id());
		assertEquals("hyades", catalog.caldwell(41).id());
		assertEquals("omega_centauri", catalog.caldwell(80).id());
		assertEquals("carina_nebula", catalog.caldwell(92).id());
		assertEquals("tuc47", catalog.caldwell(106).id());
		// The known mix-ups in Moore's original list.
		assertEquals("NGC6087", catalog.caldwell(89).source());
		assertEquals("IC2944", catalog.caldwell(100).source());
	}

	@Test
	void sizeAndBasics() {
		assertTrue(catalog.entries.size() >= 700, "entries: " + catalog.entries.size());
		Set<String> ids = new HashSet<>();
		for (Entry e : catalog.entries) {
			assertTrue(ids.add(e.id()), "duplicate id " + e.id());
			assertTrue(e.id().matches("[a-z0-9_]+"), "id " + e.id());
			assertFalse(e.painter().isEmpty(), e.id());
			assertTrue(e.major() > 0 && e.minor() > 0, e.id());
			assertTrue(Float.isFinite(e.magnitude()), e.id());
			assertTrue(e.magnitude() <= 13.5F || e.kind() == DeepSkyCatalog.Kind.DARK_NEBULA, e.id() + " " + e.magnitude());
		}
		for (int m = 1; m <= 110; m++) {
			assertNotNull(catalog.messier(m), "M" + m);
		}
	}

	@Test
	void noTwoPicturesOnTopOfEachOther() {
		List<Entry> drawn = catalog.entries.stream()
			.filter(e -> !e.partOnly() && !List.of("open", "none", "dark").contains(e.painter())).toList();
		for (int i = 0; i < drawn.size(); i++) {
			for (int j = i + 1; j < drawn.size(); j++) {
				Entry a = drawn.get(i), b = drawn.get(j);
				double[] p = a.direction(), q = b.direction();
				double arcmin = Math.toDegrees(Math.acos(Math.min(1, p[0] * q[0] + p[1] * q[1] + p[2] * q[2]))) * 60;
				assertTrue(arcmin > 0.5, a.id() + " and " + b.id() + " are " + arcmin + "' apart");
			}
		}
	}

	@Test
	void fixedSizesAndFlags() {
		// OpenNGC gives NGC 6960 the whole Veil loop's size; ours is the western arc.
		assertEquals(63.0F, catalog.byId("c34").major(), 0.01F); // the arc measured on a north-up reference
		assertEquals(100.0F, catalog.byId("c20").minor(), 0.01F);
		// A nebula whose catalog magnitude is its lighting star's: the card hides it, brightness uses a floor.
		Entry blueHorsehead = catalog.byId("ic4592");
		assertTrue(Float.isNaN(blueHorsehead.cardMagnitude()));
		assertTrue(blueHorsehead.magnitude() > 5.0F);
		// Caldwell globulars without an OpenNGC magnitude take Harris's.
		assertTrue(catalog.byId("c47").magnitude() < 10.0F);
		// Objects inside the Large Magellanic Cloud are card-only; NGC 362, in front of the SMC, is not.
		assertTrue(catalog.byId("ngc1850").partOnly());
		assertFalse(catalog.byId("c104").partOnly());
		assertEquals(List.of("NGC 6995"), catalog.byId("c33").alsoKnownAs());
		assertEquals(DeepSkyCatalog.Kind.DARK_NEBULA, catalog.byId("c99").kind());
		assertEquals(DeepSkyCatalog.Kind.GALAXY, catalog.byId("c60").kind());
	}
}
