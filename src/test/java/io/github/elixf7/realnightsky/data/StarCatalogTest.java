package io.github.elixf7.realnightsky.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class StarCatalogTest {
	/** rows: x, y, z, mag, bv; extra: hip, hd, con, spClass, spSub, spLum, flags. */
	private static byte[] file(int version, String[] cons, float[][] rows, int[][] extra) {
		ByteBuffer buf = ByteBuffer.allocate(13 + cons.length * 3 + rows.length * 52).order(ByteOrder.LITTLE_ENDIAN);
		buf.put(new byte[] {'S', 'K', 'Y', 'W'}).putInt(version).putInt(rows.length).put((byte) cons.length);
		for (String c : cons) {
			buf.put(c.getBytes(StandardCharsets.US_ASCII));
		}
		for (int i = 0; i < rows.length; i++) {
			for (float v : rows[i]) {
				buf.putFloat(v);
			}
			int[] e = extra[i];
			buf.putInt(e[0]).putInt(e[1]).putFloat(498.0F).putFloat(Float.NaN);
			buf.put((byte) e[2]).put((byte) e[3]).put((byte) e[4]).put((byte) e[5]).put((byte) e[6]);
			buf.put(new byte[3]);
			buf.putFloat(-22.0F).putFloat(1339.0F);
		}
		return buf.array();
	}

	@Test
	void readsRecordsInOrder() throws IOException {
		byte[] bytes = file(3, new String[] {"CMa", "Ori"},
			new float[][] {{1, 0, 0, -1.44F, 0.009F}, {0, 0, 1, 8.0F, Float.NaN}},
			new int[][] {{32349, 48915, 0, 3, 0, 6, 2}, {0, 0, 255, 7, 255, 0, 1}});
		StarCatalog catalog = StarCatalog.read(new ByteArrayInputStream(bytes));
		assertEquals(2, catalog.count);
		assertEquals(1, catalog.nakedEyeCount);
		assertEquals(-1.44F, catalog.mag[0]);
		assertEquals(32349, catalog.hip[0]);
		assertEquals(48915, catalog.hd[0]);
		assertEquals("CMa", catalog.constellationCode(0));
		assertEquals('A', catalog.spectralLetter(0));
		assertEquals(0.0F, catalog.spectralSubclass(0));
		assertTrue(catalog.hasFlag(0, StarCatalog.FLAG_MULTIPLE));
		assertEquals(498.0F, catalog.distanceLy[0]);
		assertEquals(-22.0F, catalog.radialVelocity[0]);
		assertEquals(1339.0F, catalog.properMotion[0]);
		assertTrue(Float.isNaN(catalog.luminosity[0]));
		assertEquals(1.0F, catalog.z[1]);
		assertTrue(Float.isNaN(catalog.bv[1]));
		assertEquals(null, catalog.constellationCode(1));
		assertEquals('M', catalog.spectralLetter(1));
		assertTrue(Float.isNaN(catalog.spectralSubclass(1)));
		assertTrue(catalog.hasFlag(1, StarCatalog.FLAG_VARIABLE));
	}

	@Test
	void rejectsBadMagicVersionAndTruncation() {
		byte[] good = file(3, new String[] {"Ori"}, new float[][] {{1, 0, 0, 1, 0}}, new int[][] {{1, 0, 0, 0, 0, 0, 0}});
		byte[] badMagic = good.clone();
		badMagic[0] = 'X';
		assertThrows(IOException.class, () -> StarCatalog.read(new ByteArrayInputStream(badMagic)));
		assertThrows(IOException.class, () -> StarCatalog.read(new ByteArrayInputStream(file(2, new String[0], new float[0][], new int[0][]))));
		byte[] truncated = java.util.Arrays.copyOf(good, good.length - 4);
		assertThrows(IOException.class, () -> StarCatalog.read(new ByteArrayInputStream(truncated)));
	}

	@Test
	void bundledCatalogLoadsBrightestFirst() throws IOException {
		StarCatalog catalog = StarCatalog.loadBundled();
		assertEquals(83_479, catalog.count, "stars to mag 9.0");
		assertEquals(8_920, catalog.nakedEyeCount, "naked-eye stars to mag 6.5 (unchanged)");
		assertEquals(74_559, catalog.count - catalog.nakedEyeCount, "spyglass tier");
		assertEquals(88, catalog.constellations.length);
		assertEquals(32349, catalog.hip[0], "Sirius should be first");
		for (int i = 1; i < catalog.count; i++) {
			assertTrue(catalog.mag[i - 1] <= catalog.mag[i], "not sorted at " + i);
		}
		for (int i = 0; i < catalog.count; i++) {
			float len = catalog.x[i] * catalog.x[i] + catalog.y[i] * catalog.y[i] + catalog.z[i] * catalog.z[i];
			assertEquals(1.0F, len, 1e-4F, "not a unit vector at " + i);
		}
	}

	@Test
	void betelgeuseFacts() throws IOException {
		StarCatalog catalog = StarCatalog.loadBundled();
		int i = 0;
		while (catalog.hip[i] != 27989) {
			i++;
		}
		assertEquals("Ori", catalog.constellationCode(i));
		assertEquals('M', catalog.spectralLetter(i));
		assertEquals(2, catalog.luminosityClass[i], "supergiant");
		assertEquals(498.0F, catalog.distanceLy[i], 1.0F);
		assertTrue(catalog.hasFlag(i, StarCatalog.FLAG_VARIABLE));
	}
}
