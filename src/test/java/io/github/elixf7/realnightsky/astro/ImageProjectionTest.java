package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.data.ConstellationArt;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ImageProjectionTest {
	@Test
	void everyIllustrationPutsItsAnchorsOnTheirStars() throws IOException {
		ConstellationArt art = ConstellationArt.loadBundled();
		assertEquals(85, art.entries.size());
		double[] out = new double[3];
		for (ConstellationArt.Entry entry : art.entries) {
			ImageProjection projection = new ImageProjection(entry.u(), entry.v(), entry.stars());
			for (int a = 0; a < 3; a++) {
				projection.toSky(entry.u()[a], entry.v()[a], out);
				for (int i = 0; i < 3; i++) {
					assertEquals(entry.stars()[a][i], out[i], 1e-5, entry.abbreviation() + " anchor " + a);
				}
			}
		}
	}

	@Test
	void orionsPictureCoversOrion() throws IOException {
		ConstellationArt.Entry orion = ConstellationArt.loadBundled().entries.stream()
			.filter(e -> e.abbreviation().equals("Ori")).findFirst().orElseThrow();
		ImageProjection projection = new ImageProjection(orion.u(), orion.v(), orion.stars());
		// The picture's middle lands near the belt (Alnilam: RA 84.05°, Dec −1.20°).
		double[] middle = new double[3];
		projection.toSky(0.5, 0.5, middle);
		double ra = Math.toRadians(84.05);
		double dec = Math.toRadians(-1.20);
		double cos = middle[0] * Math.cos(dec) * Math.cos(ra) + middle[1] * Math.cos(dec) * Math.sin(ra) + middle[2] * Math.sin(dec);
		double degrees = Math.toDegrees(Math.acos(cos));
		assertTrue(degrees < 10, "middle of Orion's picture is " + degrees + "° from the belt");
	}

	@Test
	void artExistsForAllButThree() throws IOException {
		Set<String> missing = new HashSet<>(Set.of(ConstellationCatalog.loadBundled().abbreviation));
		for (ConstellationArt.Entry entry : ConstellationArt.loadBundled().entries) {
			assertTrue(missing.remove(entry.abbreviation()), entry.abbreviation());
		}
		assertEquals(Set.of("Pup", "Ser", "Vel"), missing);
	}
}
