package io.github.elixf7.realnightsky.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class AtlasLayoutTest {
	@Test
	void atlasGrowsByFifteenPercentAndFitsSmallAndNarrowWindows() {
		assertEquals(1.15F, DeviceScreen.atlasScale(854, 480), 0.0001F);
		assertEquals(2.30F, DeviceScreen.atlasScale(1920, 1080), 0.0001F);
		for (int[] window : new int[][] {{320, 240}, {500, 350}, {540, 960}, {5120, 1440}}) {
			float scale = DeviceScreen.atlasScale(window[0], window[1]);
			assertTrue(DeviceScreen.W * scale <= window[0] * 0.92 + 0.001);
			assertTrue(DeviceScreen.H * scale <= window[1] * 0.92 + 0.001);
		}
	}

	@Test
	void longTabLabelsStayInsideTheGallery() {
		int available = 462 - 18 - 2 * 3;
		int[] widths = {50, 205, 410};
		DeviceScreen.fitTabWidths(widths, available);
		assertEquals(available, Arrays.stream(widths).sum());
		assertTrue(Arrays.stream(widths).allMatch(width -> width >= 18));
		int[] ordinary = {91, 109, 63};
		DeviceScreen.fitTabWidths(ordinary, available);
		assertEquals(List.of(91, 109, 63), Arrays.stream(ordinary).boxed().toList());
	}

	@Test
	void aPreviouslyFoundCometTonightLeadsEvenWhenEverySuggestionSlotIsContested() {
		var comet = target("comet:encke", true, false, 3);
		var brightAsteroid = target("asteroid:vesta", false, true, 2);
		var regular = IntStream.range(0, 10).mapToObj(i -> target("star:hip" + i, false, true, 1)).toList();
		var revisits = List.of(target("planet:jupiter", true, true, 2), target("con:ori", true, true, 1));
		var list = DeviceModel.selectTargets(List.of(comet, brightAsteroid), regular, revisits, 0.2);
		assertEquals(List.of(brightAsteroid, comet), list.subList(0, 2));
		assertEquals(8, list.size());
		assertTrue(list.containsAll(revisits));
		assertEquals(1, list.stream().filter(comet::equals).count());
	}

	private static DeviceModel.Target target(String id, boolean found, boolean upNow, int difficulty) {
		var when = new DeviceModel.When(List.of(upNow ? new double[] {0, 0.6} : new double[] {0.4, 0.6}),
			0, false, upNow ? 30 : -15, 90);
		return new DeviceModel.Target(id, found, "star_white", Component.empty(), Component.empty(),
			difficulty, true, found, found ? 1 : 0, when);
	}
}
