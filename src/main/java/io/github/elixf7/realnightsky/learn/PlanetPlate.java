package io.github.elixf7.realnightsky.learn;

/**
 * The Star Atlas's planet and moon pictures (Phase 10, D-022 redesign). No Minecraft imports.
 *
 * Plain idea: the same worlds as the sky's planet painter (render/PlanetPainter: the same base colors), but drawn
 * bigger for the atlas plate, with each world's signature features (Jupiter's belts and Great Red Spot, Saturn's ring
 * gap and ring shadow, Mars's polar cap and Syrtis Major, Pluto's heart, Io's volcanoes,
 * Europa's cracks, Callisto's craters) and the mod's pixel style: a few flat shading bands with dithered edges, crisp
 * pixels, lit from the upper left.
 */
public final class PlanetPlate {
	/** Light from the upper left, toward the viewer. */
	private static final double LX = -0.55, LY = -0.55, LZ = 0.63;
	private static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};

	/** Europa's crack planes: unit normal and half-width, from a fixed seed so Europa always looks the same. */
	private static final double[][] EUROPA_CRACKS = cracks();

	private PlanetPlate() {}

	private static double[][] cracks() {
		java.util.Random random = new java.util.Random(23);
		double[][] out = new double[9][];
		for (int i = 0; i < out.length; i++) {
			double a = random.nextDouble() * 2 * Math.PI, b = Math.acos(2 * random.nextDouble() - 1);
			out[i] = new double[] {Math.sin(b) * Math.cos(a), Math.sin(b) * Math.sin(a), Math.cos(b), 0.022 + 0.02 * random.nextDouble()};
		}
		return out;
	}

	/** The default disc radius (plate pixels) for each world, so their sizes feel right next to each other. */
	public static int radius(String kind) {
		return switch (kind) {
			case "jupiter" -> 30;
			case "saturn" -> 24;
			case "venus" -> 24;
			case "mars", "uranus", "neptune" -> 21;
			case "mercury" -> 17;
			case "pluto" -> 16;
			default -> 19; // the five big moons
		};
	}

	/** The picture's size for a world of this radius (Saturn is wider for its rings). */
	public static int size(String kind, int radius) {
		return kind.equals("saturn") ? (int) Math.ceil(radius * 2.27 * 2) + 4 : radius * 2 + 4;
	}

	/**
	 * Paints a world.
	 *
	 * @param kind      a planet or moon id: mercury … pluto, io, europa, ganymede, callisto, titan
	 * @param radius    disc radius in pixels
	 * @param ringTilt  Saturn: how open the rings are, 0 (edge-on) .. 1, negative when we see their south face (the
	 *                  near half then crosses above the globe's middle, not below); ignored otherwise
	 */
	public static Sketch paint(String kind, int radius, double ringTilt) {
		int size = size(kind, radius);
		Sketch out = new Sketch(size, size);
		int c = size / 2;
		double ln = Math.sqrt(LX * LX + LY * LY + LZ * LZ);
		boolean saturn = kind.equals("saturn");
		double tilt = Math.max(0.04, Math.min(1.0, Math.abs(ringTilt)));
		boolean south = ringTilt < 0;
		if (saturn) {
			rings(out, c, radius, tilt, false, south);
		}
		for (int y = -radius - 1; y <= radius; y++) {
			for (int x = -radius - 1; x <= radius; x++) {
				double nx = (x + 0.5) / radius, ny = (y + 0.5) / radius, rr = nx * nx + ny * ny;
				if (rr > 1.0) {
					continue;
				}
				double nz = Math.sqrt(1.0 - rr);
				double lat = Math.asin(-ny);
				double lon = Math.asin(Math.max(-1.0, Math.min(1.0, nx / Math.max(0.05, Math.cos(lat)))));
				int color = surface(kind, lat, lon);
				if (saturn && Math.abs((south ? -ny : ny) - 0.18 - tilt * 0.1) < 0.06 && nx > -0.95) {
					color = shade(color, 0.55); // the rings' shadow on the globe
				}
				if (kind.equals("titan") && rr > 0.82) {
					color = 0xC98A3A; // orange haze at the edge
				}
				double light = (nx * LX + ny * LY + nz * LZ) / ln;
				double t = BAYER[(y + 64) & 3][(x + 64) & 3] / 16.0 - 0.5;
				double level = light + t * 0.18;
				double k = level > 0.55 ? 1.0 : level > 0.2 ? 0.84 : level > -0.15 ? 0.66 : 0.46;
				int shaded = shade(color, k);
				if (rr > 0.93 && k < 1.0) {
					shaded = shade(shaded, 0.9);
				}
				out.set(c + x, c + y, 0xFF000000 | shaded);
			}
		}
		if (saturn) {
			rings(out, c, radius, tilt, true, south);
		}
		if (kind.equals("uranus")) {
			// Faint, nearly upright rings (Uranus is tipped on its side).
			for (int a = 0; a < 360; a += 6) {
				double t = Math.toRadians(a);
				int x = (int) Math.round(Math.cos(t) * radius * 0.45), y = (int) Math.round(Math.sin(t) * radius * 1.7);
				if (Math.hypot(x, y) > radius - 0.5) {
					out.set(c + x, c + y, 0xFF5D8389);
				}
			}
		}
		return out;
	}

	private static void rings(Sketch out, int c, int radius, double tilt, boolean front, boolean south) {
		double rx = radius * 2.27, ry = Math.max(1.0, rx * tilt);
		for (int y = (int) Math.floor(-ry - 1); y <= Math.ceil(ry + 1); y++) {
			for (int x = (int) Math.floor(-rx - 1); x <= Math.ceil(rx + 1); x++) {
				double e = Math.hypot((x + 0.5) / rx, (y + 0.5) / ry);
				if (e > 1.0 || e < 0.53) {
					continue;
				}
				boolean isFront = south ? y + 0.5 < 0 : y + 0.5 > 0; // y grows downward
				if (isFront != front) {
					continue;
				}
				int color;
				if (e < 0.67) {
					color = 0x6E6450; // faint C ring
				} else if (e < 0.845) {
					color = 0xE2CE98; // bright B ring
				} else if (e < 0.875) {
					continue;         // Cassini division
				} else {
					color = 0xC8B585; // A ring
				}
				if (ry < 1.6) {
					color = 0xDCC690; // nearly edge-on: one blended line
				}
				if (!front && x > radius * 0.2 && x < radius * 1.3) {
					color = shade(color, 0.45); // the globe's shadow on the far ring
				}
				out.set(c + x, c + y, 0xFF000000 | shade(color, x < 0 ? 1.0 : 0.86));
			}
		}
	}

	/** The world's own colors at a latitude/longitude on the visible face (radians). */
	static int surface(String kind, double la, double lo) {
		switch (kind) {
			case "mercury": {
				double[][] craters = {{0.5, -0.4, 0.18}, {-0.3, 0.3, 0.14}, {0.1, 0.6, 0.1}, {-0.6, -0.2, 0.12}, {0.25, 0.05, 0.08}};
				for (double[] cr : craters) {
					double d = Math.hypot(la - cr[0], (lo - cr[1]) * Math.cos(la));
					if (d < cr[2]) {
						return d < cr[2] * 0.6 ? 0x7F746A : 0x9A8F84;
					}
					if (d < cr[2] + 0.05 && la > cr[0]) {
						return 0xD3C8BC; // sunlit rim
					}
				}
				return noise(Math.floor(la * 9), Math.floor(lo * 9)) > 0.7 ? 0xA99D91 : 0xB8ADA1;
			}
			case "venus": {
				if (Math.abs(la - 0.15 * Math.sin(lo * 3)) < 0.12) {
					return 0xEFE2BD;
				}
				if (Math.sin(lo * 2 + la * 3) > 0.6 && Math.abs(la) < 0.7) {
					return 0xF6EBCD;
				}
				return Math.abs(la) > 0.75 ? 0xEFE4C8 : 0xFDF5DF;
			}
			case "mars": {
				if (la > 1.12) {
					return 0xFBF3EA; // north polar cap
				}
				if (la > 1.0) {
					return 0xF1D9C4;
				}
				if (Math.hypot(la - 0.15, (lo - 0.35) * 1.2) < 0.28 || Math.hypot(la + 0.05, (lo - 0.55) * 1.4) < 0.2) {
					return 0x8E4024; // Syrtis Major
				}
				if (Math.abs(la + 0.15) < 0.04 && lo > -0.6 && lo < 0.1) {
					return 0xA64E2A; // Valles Marineris
				}
				if (la < -0.5 && noise(Math.floor(lo * 6), Math.floor(la * 6)) > 0.6) {
					return 0xB9603A;
				}
				return noise(Math.floor(lo * 5), Math.floor(la * 5)) > 0.75 ? 0xD46F3E : 0xE27C47;
			}
			case "jupiter": {
				double band = la + 0.03 * Math.sin(lo * 9);
				double spot = Math.hypot((la + 0.38) * 1.6, (lo - 0.35) * 0.9);
				if (spot < 0.16) {
					return spot < 0.1 ? 0xC9603C : 0xD98A62; // Great Red Spot
				}
				if (Math.abs(band) < 0.09) {
					return Math.sin(lo * 14) > 0.75 ? 0xC9A77C : 0xF7ECD2; // equatorial zone with festoons
				}
				if (band > 0.12 && band < 0.32) {
					return Math.sin(lo * 11 + la * 20) > 0.8 ? 0x8F6A4A : 0xB08660; // north equatorial belt
				}
				if (band < -0.12 && band > -0.3) {
					return 0xB89070; // south equatorial belt
				}
				if (Math.abs(band - 0.5) < 0.05 || Math.abs(band + 0.52) < 0.05) {
					return 0xD7C4A4;
				}
				if (Math.abs(la) > 1.0) {
					return 0xBBA98F;
				}
				if (Math.hypot((la - 0.62) * 2, lo + 0.4) < 0.07 || Math.hypot((la + 0.62) * 2, lo - 0.1) < 0.07) {
					return 0xFBF6EA; // white ovals
				}
				return 0xF1E2C2;
			}
			case "saturn": {
				if (Math.abs(la - 0.25) < 0.09) {
					return 0xD7B779;
				}
				if (Math.abs(la + 0.05) < 0.06) {
					return 0xFBEEC6;
				}
				if (Math.abs(la - 0.55) < 0.05) {
					return 0xE4C98F;
				}
				if (la > 0.95) {
					return 0xB9AE86;
				}
				return la > 0.8 ? 0xC8B48A : 0xF1DCA4;
			}
			case "uranus":
				return la > 0.9 ? 0xC6F0F2 : Math.abs(la - 0.4) < 0.05 ? 0x97D4DA : 0xA6E1E6;
			case "neptune": {
				// No Great Dark Spot: the one Voyager 2 saw in 1989 was gone by 1994 (Phase 15, as in the sky).
				if (Math.abs(la - 0.45) < 0.03 && Math.sin(lo * 3) > 0) {
					return 0xC4D4FF;
				}
				return Math.abs(la + 0.05) < 0.08 ? 0x4469D8 : 0x4F78E6;
			}
			case "pluto": {
				double heart = Math.hypot(la + 0.05, (lo - 0.38) * 0.9);
				double lobe = Math.hypot(la + 0.25, (lo - 0.18) * 1.1);
				if (heart < 0.36 || lobe < 0.26) {
					return 0xF6ECDC; // Tombaugh Regio, the "heart"
				}
				// Cthulhu Macula: a dark red-brown patch west of the heart. Kept a patch with a clear edge (playtest,
				// 2026-11-26: as a broad dark band it read like Charon's shadow).
				if (Math.hypot((la + 0.12) * 1.8, (lo + 0.45) * 1.1) < 0.36) {
					return 0x6E4632;
				}
				return noise(Math.floor(lo * 5), Math.floor(la * 5)) > 0.6 ? 0xB89A7C : 0xC8AE90;
			}
			case "charon": {
				// Charon: grey ice with a reddish north pole (Mordor Macula), about half Pluto's width.
				if (la > 0.72) {
					return 0x8E5E48;
				}
				return noise(Math.floor(lo * 6), Math.floor(la * 6)) > 0.7 ? 0x8F8A84 : 0xA8A29A;
			}
			case "io": {
				double n = noise(Math.floor(lo * 13), Math.floor(la * 13));
				if (n > 0.93) {
					return 0x2A1A10; // volcanic vents
				}
				if (n > 0.85) {
					return 0xD8603A;
				}
				if (n > 0.68 || noise(Math.floor(lo * 5), Math.floor(la * 5)) > 0.8) {
					return 0xE9B34A;
				}
				return Math.abs(la) > 1.0 ? 0xB88C52 : 0xF3DC6A;
			}
			case "europa": {
				// The cracks (lineae) run along random great circles, crossing at odd angles (D-022: less orderly).
				double x = Math.cos(la) * Math.sin(lo), y = Math.sin(la), z = Math.cos(la) * Math.cos(lo);
				for (int i = 0; i < EUROPA_CRACKS.length; i++) {
					double[] n = EUROPA_CRACKS[i];
					if (Math.abs(x * n[0] + y * n[1] + z * n[2]) < n[3] && (i < 5 || Math.sin(lo * 3 + i) > -0.2)) {
						return i < 4 ? 0x8A5A3A : 0xA8734C;
					}
				}
				double n = noise(Math.floor(lo * 7), Math.floor(la * 7));
				if (n > 0.82) {
					return 0xD8BFA0; // mottled, reddish chaos terrain
				}
				return la < -0.35 && n > 0.55 ? 0xE2CFB4 : 0xEFE6D6;
			}
			case "ganymede": {
				double n = noise(Math.floor(lo * 3.5), Math.floor(la * 3.5));
				if (la > 0.95) {
					return 0xE8E2DA;
				}
				if (n > 0.55) {
					return 0xA8998A; // bright grooved terrain
				}
				if (n > 0.35 && Math.sin(lo * 14) > 0.6) {
					return 0x9B8C7D;
				}
				return 0x7A6A5C;
			}
			case "callisto": {
				double n = noise(Math.floor(lo * 18), Math.floor(la * 18));
				if (n > 0.93) {
					return 0xE8E2DA; // fresh crater rays
				}
				if (n > 0.8) {
					return 0x9C8E80;
				}
				double valhalla = Math.hypot(la - 0.3, lo + 0.4);
				if (valhalla < 0.18) {
					return valhalla < 0.07 ? 0xD8D0C4 : 0x6D6052; // Valhalla basin
				}
				return 0x54483C;
			}
			case "titan":
				if (la > 0.85) {
					return 0xA8692E;
				}
				return Math.abs(la - 0.2) < 0.1 ? 0xD6913F : 0xE0A14A;
			// Phase 15 moons: simple, true-to-type looks for the journal plates.
			case "rhea", "dione", "tethys", "titania", "oberon": {
				double n = noise(Math.floor(lo * 16), Math.floor(la * 16));
				int base = kind.equals("oberon") ? 0x8E8278 : kind.equals("titania") ? 0xA69C92 : 0xD8D6D0;
				if (kind.equals("tethys") && Math.hypot(la - 0.35, lo + 0.5) < 0.38) {
					return shade(base, 0.82); // Odysseus crater
				}
				if (kind.equals("dione") && lo > 0.6 && Math.abs(Math.sin(la * 9 + lo * 4)) < 0.25) {
					return 0xF4F4F2; // the bright ice cliffs on its trailing side
				}
				return n > 0.9 ? shade(base, 0.78) : base;
			}
			case "iapetus":
				return lo < 0 ? 0x2E2620 : 0xE6E0D4; // dark leading side, bright trailing side
			case "enceladus":
				return la < -0.8 && Math.abs(Math.sin(lo * 6)) < 0.3 ? 0xB8D8E8 : 0xFBFBFA; // tiger stripes near the south pole
			case "triton":
				return la < -0.4 ? 0xF4E4DC : (noise(Math.floor(lo * 20), Math.floor(la * 20)) > 0.6 ? 0xC8A89A : 0xDCC0B4);
			default:
				return 0xCCCCCC;
		}
	}

	/** A fixed pseudo-random value in [0, 1) for a grid cell (so each world always gets the same spots). */
	static double noise(double x, double y) {
		double s = Math.sin(x * 12.9898 + y * 78.233) * 43758.5453;
		return s - Math.floor(s);
	}

	static int shade(int rgb, double k) {
		int r = (int) Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
		int g = (int) Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
		int b = (int) Math.min(255, Math.round((rgb & 0xFF) * k));
		return (r << 16) | (g << 8) | b;
	}
}
