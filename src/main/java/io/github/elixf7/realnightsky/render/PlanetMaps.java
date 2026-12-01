package io.github.elixf7.realnightsky.render;

import io.github.elixf7.realnightsky.astro.SolarSystem.Planet;

/**
 * What's on each planet's surface at a latitude and longitude (Phase 15): the "maps" the planet painter wraps onto its
 * globes. No Minecraft imports.
 *
 * Plain idea: instead of shipping photo maps, each planet is a short list of real features at their published
 * positions, drawn as flat color bands: Mars's dark "seas" and bright basins (centers from the USGS Gazetteer of
 * Planetary Nomenclature, shapes by eye), Jupiter's belts and zones, its Great Red Spot and Oval BA at their measured
 * longitudes (BAA Jupiter Section, Dec 2025), Saturn's pale bands and its polar hexagon. Small features only appear
 * once the planet is drawn big enough ({@code tier}: 0 under 12 px, 1 to 32 px, 2 to 80 px, 3 above), so a small
 * picture stays clean.
 *
 * Latitudes are planetocentric (degrees, north +); longitudes are given in each planet's usual system and noted below.
 */
public final class PlanetMaps {
	private PlanetMaps() {}

	/** The picture size (globe diameter in pixels) → detail tier: 0 flat color, 1 main features, 2 most, 3 all. */
	public static int tier(int globePx) {
		return globePx < 12 ? 0 : globePx < 32 ? 1 : globePx < 80 ? 2 : 3;
	}

	/**
	 * The surface color (RGB) at a point.
	 *
	 * @param lat       planetocentric latitude, degrees
	 * @param eastLon   east longitude, degrees (Mars, Mercury); Jupiter and Saturn use west longitude = −eastLon
	 * @param ttDays    days from J2000 (the Red Spot and Oval BA drift)
	 * @param marsLs    Mars's season (solar longitude, degrees): the polar caps
	 */
	public static int color(Planet planet, double lat, double eastLon, int tier, double ttDays, double marsLs) {
		return switch (planet) {
			case MARS -> mars(lat, eastLon, tier, marsLs);
			case JUPITER -> jupiter(graphic(lat, 0.06487), wrap360(-eastLon), tier, ttDays);
			case SATURN -> saturn(graphic(lat, 0.09796), wrap360(-eastLon), tier);
			case MERCURY -> mercury(lat, eastLon, tier);
			case VENUS -> 0xFFF4D8;
			case URANUS -> 0xA9DDE3;
			case NEPTUNE -> 0x4F78E6; // plain: the Great Dark Spot Voyager 2 saw in 1989 was gone by 1994
			case PLUTO -> 0xD8C4A8;
		};
	}

	/** Planetographic latitude (what belt tables use) from planetocentric, for a planet flattened by f. */
	static double graphic(double centricDeg, double f) {
		return Math.toDegrees(Math.atan(Math.tan(Math.toRadians(centricDeg)) / ((1 - f) * (1 - f))));
	}

	static double wrap360(double deg) {
		return ((deg % 360.0) + 360.0) % 360.0;
	}

	/** Signed shortest difference a − b in degrees (−180..180). */
	static double dLon(double a, double b) {
		return ((a - b) % 360.0 + 540.0) % 360.0 - 180.0;
	}

	// ---------------------------------------------------------------- Mars

	/**
	 * Mars's classical albedo features: name, center latitude, center east longitude (USGS Gazetteer, 2026-11-26),
	 * half-height and half-width in degrees (by eye against public-domain Mars maps), strength, minimum tier.
	 * Strength > 0 is a dark marking, < 0 a bright one.
	 */
	private static final Object[][] MARS_FEATURES = {
		{"Syrtis Major", 9.88, 70.0, 13.0, 9.0, 1.0, 1},
		{"Mare Tyrrhenum", -19.78, 105.0, 9.0, 28.0, 0.95, 1},
		{"Mare Cimmerium", -19.78, 140.0, 9.0, 30.0, 0.95, 1},
		{"Mare Sirenum", -29.71, 205.0, 8.0, 32.0, 0.9, 1},
		{"Mare Erythraeum", -24.74, 320.0, 11.0, 34.0, 0.9, 1},
		{"Mare Acidalium", 44.66, 330.0, 13.0, 22.0, 1.0, 1},
		{"Sinus Sabaeus", -7.91, 20.0, 5.0, 26.0, 0.95, 1},
		{"Sinus Meridiani", -4.94, 0.0, 5.0, 10.0, 0.95, 1},
		{"Mare Australe", -59.71, 350.0, 7.0, 45.0, 0.85, 1},
		{"Utopia", 49.67, 110.0, 10.0, 28.0, 0.75, 1},
		{"Margaritifer Sinus", -9.88, 335.0, 6.0, 8.0, 0.9, 2},
		{"Aurorae Sinus", -14.83, 310.0, 6.0, 10.0, 0.9, 2},
		{"Solis Lacus", -27.72, 270.0, 5.0, 7.0, 0.95, 2},
		{"Mare Serpentis", -29.71, 40.0, 6.0, 12.0, 0.85, 2},
		{"Pandorae Fretum", -24.74, 44.0, 4.0, 16.0, 0.8, 2},
		{"Mare Boreum", 59.71, 180.0, 6.0, 45.0, 0.7, 2},
		{"Propontis", 44.66, 175.0, 5.0, 12.0, 0.7, 2},
		{"Nilosyrtis", 41.66, 70.0, 4.0, 9.0, 0.8, 2},
		{"Hellas", -39.67, 70.0, 12.0, 16.0, -1.0, 1},
		{"Argyre", -44.66, 335.0, 7.0, 9.0, -0.9, 2},
		{"Elysium", 24.74, 150.0, 8.0, 11.0, -0.7, 2},
		{"Hesperia", -19.78, 120.0, 5.0, 6.0, -0.6, 3},
		{"Deucalionis Regio", -14.83, 20.0, 3.0, 14.0, -0.6, 3},
	};

	static int mars(double lat, double lon, int tier, double ls) {
		// Polar caps grow in each hemisphere's winter: the edge runs from about 81° (summer) to 57° (winter).
		double ns = Math.sin(Math.toRadians(ls)); // +1 at northern midsummer (Ls 90), −1 at northern midwinter
		double northEdge = 69.0 + 12.0 * ns;
		double southEdge = -(69.0 - 12.0 * ns);
		if (lat > northEdge || lat < southEdge) {
			return 0xFBF3EA;
		}
		if (tier == 0) {
			return 0xE0874E;
		}
		// Natural, slightly ragged outlines close up (shapes, not grain).
		double wl = lat, wo = lon;
		if (tier >= 2) {
			wl += 2.5 * (DeepSkyPainter.vnoise((float) (lon / 9.0), (float) (lat / 9.0), 401) - 0.5);
			wo += 3.5 * (DeepSkyPainter.vnoise((float) (lon / 9.0 + 7), (float) (lat / 9.0), 402) - 0.5);
		}
		double dark = 0, bright = 0;
		for (Object[] f : MARS_FEATURES) {
			if ((int) f[6] > tier) {
				continue;
			}
			double dla = (wl - (double) f[1]) / (double) f[3];
			double dlo = dLon(wo, (double) f[2]) / (double) f[4];
			double g = Math.exp(-(dla * dla + dlo * dlo)) * Math.abs((double) f[5]);
			if ((double) f[5] > 0) {
				dark = Math.max(dark, g);
			} else {
				bright = Math.max(bright, g);
			}
		}
		if (dark > 0.82 && tier >= 2) {
			return 0x7A4130;
		}
		if (dark > 0.5) {
			return 0x9C5536;
		}
		if (bright > 0.55) {
			return 0xF0B68A;
		}
		return 0xE0874E;
	}

	// ---------------------------------------------------------------- Jupiter

	/** Julian days of the BAA positions: the Great Red Spot on 2025 Dec 1 and Oval BA on 2025 Dec 10 (0h TT). */
	private static final double GRS_EPOCH = 2461010.5 - 2451545.0;
	private static final double BA_EPOCH = 2461019.5 - 2451545.0;

	/**
	 * The Great Red Spot's System III longitude: L3 = 321° on 2025 Dec 1, drifting +8.8°/30 days (+0.8 in System II,
	 * plus the 8.0°/30 d between the systems; BAA Jupiter Section Report no. 4, 2025 Dec 31). Real drifts change; this
	 * is right for 2026 and roughly right a few years either side.
	 */
	public static double greatRedSpotLongitude(double ttDays) {
		return wrap360(321.0 + 8.8 * (ttDays - GRS_EPOCH) / 30.0);
	}

	/** Oval BA: L3 = 214° on 2025 Dec 10, −17°/30 d in System II, so −9°/30 d in System III (same report). */
	static double ovalBaLongitude(double ttDays) {
		return wrap360(214.0 - 9.0 * (ttDays - BA_EPOCH) / 30.0);
	}

	/** Jupiter at a planetographic latitude and System III west longitude. */
	static int jupiter(double lat, double lonW, int tier, double ttDays) {
		double a = Math.abs(lat);
		// The Great Red Spot: 22°S, 11.6° long (BAA, Dec 2025), about 9° tall; a pale "hollow" around it close up.
		double grs = ellipse(lat + 22.0, dLon(lonW, greatRedSpotLongitude(ttDays)), 4.5, 5.8);
		if (tier >= 1 && grs < 1.0) {
			return tier >= 3 && grs < 0.35 ? 0xB04E34 : 0xC8613E;
		}
		if (tier >= 2 && grs < 1.6 && lat < -17 && lat > -27) {
			return 0xF4E6C8;
		}
		if (tier >= 2) {
			double ba = ellipse(lat + 33.0, dLon(lonW, ovalBaLongitude(ttDays)), 2.4, 3.5);
			if (ba < 1.0) {
				return 0xE2B49A; // reddish this apparition (BAA)
			}
		}
		if (a > 52) {
			return 0xA79A86; // polar regions
		}
		if (a > 45) {
			return 0xB9AA92;
		}
		if (a > 40 && tier >= 1) {
			return 0xC2B39A;
		}
		if (a < 7) {
			// Equatorial Zone, with blue-grey festoons hanging from the NEB's southern edge close up.
			if (tier >= 3 && lat > 1.5 && lat < 6.5 && Math.cos(Math.toRadians(lonW * 11.0)) > 0.93 - 0.06 * (6.5 - lat)) {
				return 0x7A8AA0;
			}
			return 0xF2E4C6;
		}
		if (lat >= 7 && lat < 18) {
			// North Equatorial Belt, with dark-red "barges" close up.
			if (tier >= 3 && ellipse(lat - 15.0, dLon(lonW, 40.0) % 120.0, 1.6, 3.0) < 1.0) {
				return 0x7E4A35;
			}
			return 0xB4865E;
		}
		if (lat <= -7 && lat > -18) {
			return 0xB98E6A; // South Equatorial Belt
		}
		if (tier >= 1 && lat >= 24 && lat < 31) {
			return 0xC9A784; // North Temperate Belt
		}
		if (tier >= 1 && lat <= -27 && lat > -32) {
			return 0xC4A07E; // South Temperate Belt
		}
		if (tier >= 2 && ((lat >= 36 && lat < 40) || (lat <= -38 && lat > -42))) {
			return 0xCDB592; // NNTB, SSTB
		}
		return 0xEEDDBA; // zones
	}

	/** Normalized distance from an ellipse's center (1 at its edge). */
	static double ellipse(double dy, double dx, double halfY, double halfX) {
		return Math.sqrt(dy * dy / (halfY * halfY) + dx * dx / (halfX * halfX));
	}

	// ---------------------------------------------------------------- Saturn

	/** Saturn at a planetographic latitude and (System III) west longitude: pale bands and, close up, the hexagon. */
	static int saturn(double lat, double lonW, int tier) {
		double a = Math.abs(lat);
		if (tier >= 3 && lat > 66) {
			// The north polar hexagon at about 78°N, sides ~14,500 km: a six-sided outline around the pole.
			double colat = 90 - lat;
			double sector = ((lonW % 60.0) + 60.0) % 60.0 - 30.0;
			double edge = 12.0 / Math.cos(Math.toRadians(sector));
			if (Math.abs(colat - edge) < 1.3) {
				return 0xA89268;
			}
			return colat < edge ? 0xC4B488 : 0xD6C496;
		}
		if (a < 10) {
			return 0xF4E2AE; // Equatorial Zone
		}
		if (tier >= 1 && a >= 12 && a < 22) {
			return 0xD9BC84; // equatorial belts
		}
		if (tier >= 2 && a >= 34 && a < 40) {
			return 0xD8BF8E;
		}
		if (a > 62) {
			return lat > 0 ? 0xC9B48C : 0xBFAE8E;
		}
		return 0xEED9A6;
	}

	// ---------------------------------------------------------------- Mercury

	/** Mercury: soft grey mottling (bright rayed craters, darker plains), turning with its 58.6-day spin. */
	static int mercury(double lat, double lon, int tier) {
		if (tier == 0) {
			return 0xB5A89C;
		}
		float n = DeepSkyPainter.vnoise((float) (lon / 35.0), (float) (lat / 30.0), 299);
		return n > 0.7 ? 0x9E9286 : n < 0.22 ? 0xC6BBAF : 0xB5A89C; // low contrast: telescopes show little
	}
}
