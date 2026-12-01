package io.github.elixf7.realnightsky.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

class DeepStarCatalogTest {
	/** One record: ra/dec codes, mag code, bv code, dist code, tycho. */
	private static byte[] file(int[][] rows) {
		ByteBuffer buf = ByteBuffer.allocate(13 + 6 + rows.length * DeepStarCatalog.RECORD_BYTES).order(ByteOrder.LITTLE_ENDIAN);
		buf.put(new byte[] {'S', 'K', 'Y', 'D'}).putInt(1).putInt(rows.length).put((byte) 2);
		buf.put("CygOri".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		for (int[] r : rows) {
			buf.put((byte) r[0]).put((byte) (r[0] >> 8)).put((byte) (r[0] >> 16));
			buf.put((byte) r[1]).put((byte) (r[1] >> 8)).put((byte) (r[1] >> 16));
			buf.put((byte) r[2]).put((byte) r[3]).putShort((short) r[4]).putInt(r[5]).put((byte) r[6]);
		}
		return buf.array();
	}

	@Test
	void decodesRecords() throws IOException {
		int north = (1 << 24) - 1; // dec +90
		int equator = ((1 << 24) - 1) / 2; // dec ~0
		int ra6h = 1 << 22; // a quarter turn
		DeepStarCatalog c = DeepStarCatalog.read(new ByteArrayInputStream(file(new int[][] {
			{0, north, 150, 120, 16000, (4669 << 18) | (731 << 2) | 1, 1},
			{ra6h, equator, 225, 255, 65535, 0, 255},
		})));
		assertEquals(2, c.count);
		assertEquals(1.0F, c.z[0], 1e-6F);
		assertEquals(9.0F, c.mag[0], 1e-6F);
		assertEquals(1.0F, c.bv[0], 1e-6F);
		assertEquals(100.0F, c.distanceLy[0], 0.01F);
		assertEquals("TYC 4669-731-1", c.tychoName(0));
		assertEquals("Ori", c.constellationCode(0));
		assertNull(c.constellationCode(1));
		assertEquals(1.0F, c.y[1], 1e-5F);
		assertEquals(10.5F, c.mag[1], 1e-6F);
		assertTrue(Float.isNaN(c.bv[1]));
		assertTrue(Float.isNaN(c.distanceLy[1]));
		assertNull(c.tychoName(1));
		assertEquals(1, c.countBrighterThan(9.5F));
		assertEquals(2, c.countBrighterThan(10.5F));
	}

	@Test
	void rejectsBadFiles() {
		byte[] bytes = file(new int[][] {{0, 0, 0, 0, 0, 0, 0}});
		bytes[0] = 'X';
		assertThrows(IOException.class, () -> DeepStarCatalog.read(new ByteArrayInputStream(bytes)));
		byte[] good = file(new int[][] {{0, 0, 0, 0, 0, 0, 0}});
		byte[] truncated = java.util.Arrays.copyOf(good, good.length - 3);
		assertThrows(IOException.class, () -> DeepStarCatalog.read(new ByteArrayInputStream(truncated)));
	}

	@Test
	void bundledFileIsSortedAndConverted() throws IOException {
		DeepStarCatalog c = DeepStarCatalog.loadBundled();
		assertTrue(c.count > 450_000 && c.count < 560_000, "about 500k stars, got " + c.count);
		for (int i = 1; i < c.count; i++) {
			if (c.mag[i] < c.mag[i - 1]) {
				throw new AssertionError("not sorted at " + i);
			}
		}
		assertTrue(c.mag[c.count - 1] <= 10.5F + 1e-4F);
		// TYC 4669-731-1 (HD 224701): AT-HYG gives VT 9.239, BT-VT 1.117, so V = 9.239 - 0.090 * 1.117 = 9.138.
		int found = -1;
		for (int i = 0; i < c.count; i++) {
			if ("TYC 4669-731-1".equals(c.tychoName(i))) {
				found = i;
				break;
			}
		}
		assertTrue(found >= 0, "TYC 4669-731-1 missing");
		assertEquals(9.14F, c.mag[found], 0.011F);
		assertEquals(0.95F, c.bv[found], 0.013F);
		assertEquals("Psc", c.constellationCode(found));
	}
}
