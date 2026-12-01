package io.github.elixf7.realnightsky.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.PlanetRotation;
import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PlanetPainterTest {
	/**
	 * Surface axes for a planet seen equator-on with its pole straight up and east longitude {@code facing} (degrees)
	 * at the disc's center: x = (−sin λ, 0, cos λ), y = (cos λ, 0, sin λ), pole = (0, 1, 0) in image coordinates.
	 */
	static float[] facing(double eastLongitude) {
		float s = (float) Math.sin(Math.toRadians(eastLongitude)), c = (float) Math.cos(Math.toRadians(eastLongitude));
		return new float[] {-s, 0, c, c, 0, s, 0, 1, 0};
	}

	private static PlanetPainter.Params params(Planet planet, int globe, float phase, float tilt, float[] axes, float tt, float ls, float[] shadows) {
		return new PlanetPainter.Params(planet, globe, -1.0F, 0.0F, phase, 0.0F, 1.0F, tilt, axes, tt, ls, shadows);
	}

	private static int center(Planet planet, int globe, float[] axes, float tt, float ls) {
		int[] px = PlanetPainter.paint(params(planet, globe, 0.0F, 0.0F, axes, tt, ls, new float[0]));
		int size = PlanetPainter.size(planet, globe);
		return px[(size / 2) * size + size / 2] & 0xFFFFFF;
	}

	@Test
	void venusPhaseLightsTheSunwardSide() {
		int[] px = PlanetPainter.paint(params(Planet.VENUS, 40, 99.0F, 0.0F, facing(0), 0, 0, new float[0]));
		int size = PlanetPainter.size(Planet.VENUS, 40);
		int row = size / 2;
		int lit = px[row * size + size / 2 - 12];   // toward the Sun (left)
		int dark = px[row * size + size / 2 + 12];  // away from it
		assertTrue(((lit >> 16) & 0xFF) > 100, "sunward side lit");
		assertEquals(0, dark & 0xFFFFFF, "far side dark");
	}

	@Test
	void marsShowsTheFeatureFacingUs() {
		// Syrtis Major (9.9°N, 70°E) facing us: the disc's center (on the equator, a little south of it) is dark.
		assertEquals(0x9C5536, center(Planet.MARS, 40, facing(70), 0, 200));
		// Tharsis (0°, 260°E) facing us: bright desert.
		assertEquals(0xE0874E, center(Planet.MARS, 40, facing(260), 0, 200));
	}

	@Test
	void greatRedSpotIsAtItsMeasuredLongitude() {
		double tt = 2461010.5 - 2451545.0; // 2025 Dec 1: L3 = 321° (BAA)
		assertEquals(321.0, PlanetMaps.greatRedSpotLongitude(tt), 1e-9);
		int spot = PlanetMaps.jupiter(-22.0, 321.0, 2, tt);
		int away = PlanetMaps.jupiter(-22.0, 141.0, 2, tt);
		assertEquals(0xC8613E, spot);
		assertNotEquals(spot, away);
	}

	@Test
	void marsCapsFollowTheSeasons() throws IOException {
		Planets planets = Planets.loadBundled();
		// Mars Year 38 began (Ls 0, northern spring) on 2024 Nov 12.
		double ls = PlanetRotation.marsSolarLongitude(planets, 2460626.5 - 2451545.0);
		assertTrue(Math.abs(((ls + 180) % 360) - 180) < 3.0, "Ls on 2024-11-12 should be ~0, got " + ls);
		// Northern winter (Ls 270): the north cap reaches far south; northern summer (Ls 90): only near the pole.
		assertEquals(0xFBF3EA, PlanetMaps.mars(60.0, 200.0, 2, 270.0));
		assertNotEquals(0xFBF3EA, PlanetMaps.mars(60.0, 200.0, 2, 90.0));
	}

	@Test
	void neptuneIsPlain() {
		assertEquals(center(Planet.NEPTUNE, 40, facing(0), 0, 0), center(Planet.NEPTUNE, 40, facing(180), 0, 0));
	}

	@Test
	void saturnsNearRingCrossesInFrontAndTheFarRingHidesBehind() {
		// Seen from 15° south of the ring plane (as in 2026–2028): the pole points up, the near half of the rings lies
		// above the globe's middle and crosses in front of it; the far half (below the middle) is hidden behind it.
		int globe = 40;
		float tilt = -15.0F;
		float[] axes = facing(0);
		float tip = (float) Math.toRadians(tilt); // the pole tips away from us
		for (int a = 0; a < 3; a++) {
			float yy = axes[a * 3 + 1], zz = axes[a * 3 + 2];
			axes[a * 3 + 1] = yy * (float) Math.cos(tip) - zz * (float) Math.sin(tip);
			axes[a * 3 + 2] = yy * (float) Math.sin(tip) + zz * (float) Math.cos(tip);
		}
		int[] px = PlanetPainter.paint(new PlanetPainter.Params(Planet.SATURN, globe, -1.0F, 0.0F, 0.0F, 0.0F, (float) Math.cos(tip), tilt,
			axes, 0, 0, new float[0]));
		int size = PlanetPainter.size(Planet.SATURN, globe);
		int c = size / 2;
		int above = px[(c + 9) * size + c] & 0xFFFFFF;  // 0.45 globe radius north of the middle: on the near ring
		int below = px[(c - 9) * size + c] & 0xFFFFFF;  // the same distance south: the globe, the far ring behind it
		assertEquals(0xE2CE98, above, "the near B ring crosses in front of the globe");
		assertNotEquals(0xE2CE98, below, "the far ring is hidden by the globe");
	}

	@Test
	void saturnPictureIsWiderForItsRings() {
		assertEquals((int) Math.ceil(40 * PlanetPainter.SATURN_WIDTH) + 2, PlanetPainter.size(Planet.SATURN, 40));
	}

	/** Writes the planets to build/planet_sprites.png (3x): each over a full turn at 3 sizes, for a look by eye. */
	@Test
	void writePreview() throws IOException {
		Planet[] planets = {Planet.MARS, Planet.JUPITER, Planet.SATURN, Planet.MERCURY, Planet.VENUS, Planet.URANUS, Planet.NEPTUNE};
		int[] globes = {16, 48, 96};
		int turns = 6;
		int cell = PlanetPainter.size(Planet.SATURN, 96);
		int scale = 2;
		double tt = 2461395.5 - 2451545.0;
		BufferedImage image = new BufferedImage(turns * cell * scale, planets.length * globes.length * cell * scale / 2, BufferedImage.TYPE_INT_ARGB);
		int row = 0;
		for (Planet planet : planets) {
			for (int globe : globes) {
				if (row * cell / 2 * scale >= image.getHeight()) {
					break;
				}
				for (int k = 0; k < turns; k++) {
					float[] axes = facing(k * 60.0);
					// Tip the pole toward us by 20° so the polar regions show.
					float tip = (float) Math.toRadians(20);
					for (int a = 0; a < 3; a++) {
						float yy = axes[a * 3 + 1], zz = axes[a * 3 + 2];
						axes[a * 3 + 1] = yy * (float) Math.cos(tip) - zz * (float) Math.sin(tip);
						axes[a * 3 + 2] = yy * (float) Math.sin(tip) + zz * (float) Math.cos(tip);
					}
					PlanetPainter.Params p = new PlanetPainter.Params(planet, globe, -1.0F, 0.0F, planet == Planet.VENUS ? 60.0F : 8.0F,
						axes[7], axes[6] == 0 ? 0.94F : axes[7], planet == Planet.SATURN ? 18.0F : 0.0F, axes, (float) tt, 270.0F, new float[0]);
					p = new PlanetPainter.Params(planet, globe, -1.0F, 0.0F, p.phaseAngle(), 0.0F, (float) Math.cos(tip), p.ringTilt(), axes,
						(float) tt, 270.0F, new float[0]);
					int[] px = PlanetPainter.paint(p);
					int size = PlanetPainter.size(planet, globe);
					int ox = k * cell + (cell - size) / 2, oy = row * cell / 2 + (cell / 2 - size) / 2;
					for (int y = 0; y < size; y++) {
						for (int x = 0; x < size; x++) {
							int argb = px[y * size + x];
							int color = (argb >>> 24) == 0 ? 0xFF0B0E1A : argb;
							for (int sy = 0; sy < scale; sy++) {
								for (int sx = 0; sx < scale; sx++) {
									int ix = (ox + x) * scale + sx, iy = (oy + size - 1 - y) * scale + sy;
									if (ix < image.getWidth() && iy >= 0 && iy < image.getHeight()) {
										image.setRGB(ix, iy, color);
									}
								}
							}
						}
					}
				}
				row++;
			}
		}
		Files.createDirectories(Path.of("build"));
		ImageIO.write(image, "png", Path.of("build/planet_sprites.png").toFile());
	}
}
