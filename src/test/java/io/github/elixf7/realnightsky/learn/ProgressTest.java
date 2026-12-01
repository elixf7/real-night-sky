package io.github.elixf7.realnightsky.learn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProgressTest {
	private static final String VEGA = SkyIds.star(91262);
	private static final String LYRA = SkyIds.constellation("Lyr");

	@Test
	void oncePerNight() {
		Progress p = new Progress();
		assertNotNull(p.record(VEGA, "Skytest", 13, 2461396.3, 70));
		assertNull(p.record(VEGA, "Skytest", 13, 2461396.4, 72), "a second click the same night doesn't count");
		assertEquals(1, p.nights(VEGA));
		assertNotNull(p.record(VEGA, "Skytest", 14, 2461400.3, 70));
		assertEquals(2, p.nights(VEGA));
		assertNotNull(p.record(VEGA, "Other world", 13, 2461396.3, 70), "the same night number in another world is another night");
		assertEquals(3, p.nights(VEGA));
	}

	@Test
	void familiarityLevels() {
		Progress p = new Progress();
		assertEquals(0, p.familiarity(VEGA));
		p.record(VEGA, "w", 1, 0, 64);
		assertEquals(1, p.familiarity(VEGA), "spotted");
		p.record(VEGA, "w", 2, 0, 64);
		p.record(VEGA, "w", 3, 0, 64);
		assertEquals(2, p.familiarity(VEGA), "familiar after 3 nights");
		p.markAided(VEGA, "w", 4);
		p.record(VEGA, "w", 4, 0, 64);
		p.record(VEGA, "w", 5, 0, 64);
		assertEquals(5, p.nights(VEGA));
		assertEquals(4, p.unaidedNights(VEGA), "night 4 had Find in sky's help");
		assertEquals(2, p.familiarity(VEGA), "not yet known: only 4 unaided nights");
		p.record(VEGA, "w", 6, 0, 64);
		assertEquals(3, p.familiarity(VEGA), "known by heart after 5 unaided nights");
	}

	@Test
	void unreadAndLog() {
		Progress p = new Progress();
		p.record(LYRA, "w", 12, 0, 64);
		p.record(VEGA, "w", 12, 0, 64);
		p.record(VEGA, "w", 14, 0, 142);
		assertEquals(2, p.unreadCount(), "two new things");
		p.markAllRead();
		assertEquals(0, p.unreadCount());
		List<Progress.LogNight> log = p.log();
		assertEquals(2, log.size());
		assertEquals(14, log.get(0).night(), "newest night first");
		assertEquals(142, log.get(0).y());
		assertEquals(2, p.nightNumber(log.get(0).sightings().get(0)), "Vega's 2nd night");
		assertEquals(List.of(LYRA), p.found(SkyIds.Kind.CONSTELLATION));
	}

	@Test
	void saveAndLoad() throws IOException {
		Progress p = new Progress();
		p.record(LYRA, "Skytest", 12, 2461392.25, 64);
		p.markAided(VEGA, "Skytest", 12);
		p.record(VEGA, "Skytest", 12, 2461392.3, 65);
		p.markAllRead();
		p.record(SkyIds.planet("Jupiter"), "Skytest \"quoted\"", 13, 2461396.3, 80);
		Progress q = ProgressJson.read(ProgressJson.write(p));
		assertEquals(p.sightings(), q.sightings());
		assertTrue(q.sightings().get(1).aided());
		assertEquals(1, q.unreadCount());
		assertTrue(q.isUnread("planet:jupiter"));
		assertNull(q.record(VEGA, "Skytest", 12, 0, 0), "loaded nights still count once");
	}

	@Test
	void badFiles() {
		assertThrows(IOException.class, () -> ProgressJson.read("not json"));
		assertThrows(IOException.class, () -> ProgressJson.read("{\"version\": 99, \"sightings\": []}"), "never read a newer file");
		assertFalse(assertDoesNotThrowRead("{\"version\": 1, \"sightings\": [{\"id\": \"alien:x\", \"world\": \"w\", \"night\": 1, \"jd\": 0, \"y\": 0}]}")
			.has("alien:x"), "unknown ids are skipped");
	}

	private static Progress assertDoesNotThrowRead(String json) {
		try {
			return ProgressJson.read(json);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	@Test
	void ids() {
		assertEquals(SkyIds.Kind.STAR, SkyIds.kind(VEGA));
		assertEquals(91262, SkyIds.hip(VEGA));
		assertEquals("Lyr", SkyIds.key(LYRA));
		assertNull(SkyIds.kind("nonsense"));
	}

	@Test
	void phase17Ids() throws IOException {
		assertEquals("star:hd93308", SkyIds.starHd(93308));
		assertEquals(93308, SkyIds.hd("star:hd93308"));
		assertEquals(0, SkyIds.hip("star:hd93308"), "an HD id is never read as a HIP number");
		assertEquals(0, SkyIds.hd(VEGA));
		assertEquals(SkyIds.Kind.ASTEROID, SkyIds.kind("asteroid:vesta"));
		assertEquals(SkyIds.Kind.COMET, SkyIds.kind("comet:encke"));
		assertEquals(SkyIds.Kind.CRAFT, SkyIds.kind("craft:voyager1"));
		for (io.github.elixf7.realnightsky.astro.SmallBody b : io.github.elixf7.realnightsky.astro.SmallBody.values()) {
			assertEquals(b, io.github.elixf7.realnightsky.astro.SmallBody.byId(SkyIds.key(b.skyId())), b.name());
			assertTrue(SkyIds.kind(b.skyId()) != null, b.skyId());
		}
		// New ids round-trip through a saved journal, next to old ones.
		Progress p = new Progress();
		p.record(VEGA, "w", 1, 2461400.0, 70);
		p.record("craft:voyager1", "w", 1, 2461400.0, 70);
		p.record("star:hd93308", "w", 2, 2461401.0, 70);
		Progress back = ProgressJson.read(ProgressJson.write(p));
		assertTrue(back.has("craft:voyager1") && back.has("star:hd93308") && back.has(VEGA));
		assertEquals(1, back.count(SkyIds.Kind.CRAFT));
	}
}
