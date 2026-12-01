package io.github.elixf7.realnightsky.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.SmallBody;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.data.ConstellationCatalog;
import io.github.elixf7.realnightsky.data.DeepSkyCatalog;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.learn.PlanetPlate;
import io.github.elixf7.realnightsky.learn.Sketch;
import io.github.elixf7.realnightsky.render.DeepSkyPainter;
import io.github.elixf7.realnightsky.render.StarStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The Star Atlas's sky plates (Phase 10, D-022 redesign): small pictures of the night sky that show an object the way
 * it looks in the mod. Each plate is composed once, when the atlas opens, into an opaque pixel image ({@link Sketch})
 * that the screen draws 1:1 in atlas pixels; names go in {@link Sketch#labels} and are drawn with the real font.
 *
 * <ul>
 *   <li>Constellations and stars: the figure's stars as the sky's star squares (sized by brightness, colored by B-V),
 *       the sky's line color, names for the brightest found stars, "?" for objects inside not found yet.</li>
 *   <li>Planets: the new plate pictures ({@link PlanetPlate}), with their moons where they were on the first night.</li>
 *   <li>Deep sky: the sky's own deep-sky painting ({@link DeepSkyPainter}) and its stars.</li>
 * </ul>
 */
final class AtlasPlates {
	static final int LINE_RGB = 0x86A2D0;
	/** Figure stars you haven't clicked yet: still drawn (the figure must read), just without their color. */
	static final int UNFOUND_RGB = 0x9AA0BC;
	static final int LABEL = 0xFFE8DCB4;
	static final int DIM_LABEL = 0xFF8A8FA8;

	private AtlasPlates() {}

	/** The dark sky: a soft top-to-bottom gradient with a sprinkle of very faint stars. */
	static Sketch background(int w, int h, int seed) {
		Sketch s = new Sketch(w, h);
		for (int y = 0; y < h; y++) {
			double t = (double) y / Math.max(1, h - 1);
			int r = (int) Math.round(0x07 + (0x11 - 0x07) * t), g = (int) Math.round(0x0A + (0x18 - 0x0A) * t), b = (int) Math.round(0x1C + (0x34 - 0x1C) * t);
			int c = 0xFF000000 | (r << 16) | (g << 8) | b;
			for (int x = 0; x < w; x++) {
				s.set(x, y, c);
			}
		}
		Random random = new Random(seed);
		for (int i = 0; i < w * h / 90; i++) {
			blend(s, random.nextInt(w), random.nextInt(h), 0xC8D2FF, 0.12 + 0.25 * random.nextDouble());
		}
		return s;
	}

	static Sketch visitor(SmallBody body, int w, int h) {
		Sketch plate = background(w, h, body.ordinal() + 17);
		String sprite = body.kind == SmallBody.Kind.ASTEROID ? body.id : body.icon;
		var texture = RealNightSkyClient.id("textures/plate/visitor/" + sprite + ".png");
		var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
		if (resource.isEmpty()) {
			return plate;
		}
		try (var input = resource.get().open(); var image = NativeImage.read(input)) {
			int side = Math.min(w, h) * 3 / 4;
			int left = (w - side) / 2, top = (h - side) / 2;
			for (int y = 0; y < side; y++) {
				for (int x = 0; x < side; x++) {
					int color = image.getPixel(x * image.getWidth() / side, y * image.getHeight() / side);
					if ((color >>> 24) != 0) {
						blend(plate, left + x, top + y, color, (color >>> 24) / 255.0);
					}
				}
			}
		} catch (IOException | IllegalArgumentException e) {
			RealNightSkyClient.LOGGER.warn("Could not load visitor plate {}", texture, e);
		}
		return plate;
	}

	/** Mixes a color over the pixel (alpha blending; the plate stays opaque). */
	static void blend(Sketch s, int x, int y, int rgb, double alpha) {
		if (x < 0 || y < 0 || x >= s.width || y >= s.height) {
			return;
		}
		int under = s.get(x, y);
		double a = Math.max(0.0, Math.min(1.0, alpha));
		int r = (int) Math.round(((under >> 16) & 0xFF) * (1 - a) + ((rgb >> 16) & 0xFF) * a);
		int g = (int) Math.round(((under >> 8) & 0xFF) * (1 - a) + ((rgb >> 8) & 0xFF) * a);
		int b = (int) Math.round((under & 0xFF) * (1 - a) + (rgb & 0xFF) * a);
		s.set(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
	}

	/** Adds light (the sky's additive look, for deep-sky glows). */
	static void add(Sketch s, int x, int y, int rgb, double alpha) {
		if (x < 0 || y < 0 || x >= s.width || y >= s.height) {
			return;
		}
		int under = s.get(x, y);
		int r = Math.min(255, ((under >> 16) & 0xFF) + (int) Math.round(((rgb >> 16) & 0xFF) * alpha));
		int g = Math.min(255, ((under >> 8) & 0xFF) + (int) Math.round(((rgb >> 8) & 0xFF) * alpha));
		int b = Math.min(255, (under & 0xFF) + (int) Math.round((rgb & 0xFF) * alpha));
		s.set(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
	}

	/** A star the way the sky draws it: a big cross for the brightest, squares for the rest. */
	static void star(Sketch s, int x, int y, double mag, int rgb) {
		if (mag < 0.8) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dx = -1; dx <= 1; dx++) {
					blend(s, x + dx, y + dy, rgb, 1.0);
				}
			}
			for (int k = 2; k <= 4; k++) {
				double a = 0.6 - 0.12 * k;
				blend(s, x + k, y, rgb, a);
				blend(s, x - k, y, rgb, a);
				blend(s, x, y + k, rgb, a);
				blend(s, x, y - k, rgb, a);
			}
		} else if (mag < 2.4) {
			blend(s, x, y, rgb, 1.0);
			blend(s, x + 1, y, rgb, 1.0);
			blend(s, x, y + 1, rgb, 1.0);
			blend(s, x + 1, y + 1, rgb, 1.0);
		} else if (mag < 3.6) {
			blend(s, x, y, rgb, 0.85);
			blend(s, x + 1, y, rgb, 0.55);
			blend(s, x, y + 1, rgb, 0.55);
			blend(s, x + 1, y + 1, rgb, 0.4);
		} else {
			blend(s, x, y, rgb, 0.75);
		}
	}

	static void line(Sketch s, double x0, double y0, double x1, double y1, int rgb, double alpha, double gap) {
		double dx = x1 - x0, dy = y1 - y0, length = Math.hypot(dx, dy);
		int n = (int) Math.ceil(length);
		int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
		for (int i = 0; i <= n; i++) {
			double t = n == 0 ? 0 : (double) i / n, d = t * length;
			if (d < gap || d > length - gap) {
				continue;
			}
			int x = (int) Math.round(x0 + dx * t), y = (int) Math.round(y0 + dy * t);
			if (x != lastX || y != lastY) {
				blend(s, x, y, rgb, alpha);
				lastX = x;
				lastY = y;
			}
		}
	}

	/** Selection brackets (as on the sky) around a point. */
	static void brackets(Sketch s, int x, int y, int r) {
		int c = 0xFFFFFF;
		for (int k = 0; k < 3; k++) {
			blend(s, x - r + k, y - r, c, 0.9);
			blend(s, x - r, y - r + k, c, 0.9);
			blend(s, x + r - k, y - r, c, 0.9);
			blend(s, x + r, y - r + k, c, 0.9);
			blend(s, x - r + k, y + r, c, 0.9);
			blend(s, x - r, y + r - k, c, 0.9);
			blend(s, x + r - k, y + r, c, 0.9);
			blend(s, x + r, y + r - k, c, 0.9);
		}
	}

	/** A small "N" with a tick in the top-right corner: north is up. */
	static void compass(Sketch s) {
		for (int k = 0; k < 4; k++) {
			blend(s, s.width - 6, 12 + k, 0x6F7690, 1.0);
		}
		s.labels.add(new Sketch.Label("N", s.width - 6, 2, DIM_LABEL, false));
	}

	// ---------------------------------------------------------------- constellations and stars

	/**
	 * A constellation's figure on the dark sky.
	 *
	 * @param highlightHip a star to bracket and always name (star entries), or 0
	 * @param inside       deep-sky objects in this constellation, and whether each is found
	 */
	static Sketch constellation(ConstellationCatalog figures, int c, int w, int h, StarCatalog stars, Map<Integer, Integer> indexByHip,
			Set<Integer> foundHips, Map<Integer, String> names, List<DeepSkyCatalog.Entry> inside, Predicate<DeepSkyCatalog.Entry> insideFound,
			int highlightHip, int extraStar) {
		Sketch s = background(w, h, c * 31 + highlightHip);
		List<int[]> segments = new ArrayList<>();
		List<Sketch.FigureStar> figure = figureStars(figures, c, segments);
		int figureCount = figure.size();
		if (extraStar >= 0) {
			figure.add(new Sketch.FigureStar(stars.hip[extraStar], stars.x[extraStar], stars.y[extraStar], stars.z[extraStar], stars.mag[extraStar]));
		}
		for (DeepSkyCatalog.Entry e : inside) {
			double[] d = e.direction();
			figure.add(new Sketch.FigureStar(-1, d[0], d[1], d[2], 99)); // placed in the projection, not drawn as a star
		}
		double[][] p = Sketch.project(figure, w, h, 16);
		for (int[] seg : segments) {
			line(s, p[seg[0]][0], p[seg[0]][1], p[seg[1]][0], p[seg[1]][1], LINE_RGB, 0.55, 4.0);
		}
		// Deep-sky objects inside: a soft smudge if found, a "?" if not.
		for (int k = 0; k < inside.size(); k++) {
			double[] xy = p[figure.size() - inside.size() + k];
			int x = (int) Math.round(xy[0]), y = (int) Math.round(xy[1]);
			if (insideFound.test(inside.get(k))) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dx = -2; dx <= 2; dx++) {
						add(s, x + dx, y + dy, 0xFFA0C8, Math.abs(dx) + Math.abs(dy) <= 1 ? 0.45 : 0.18);
					}
				}
			} else {
				// Not found yet: a faint dotted ring, no text (playtest: "?" marks cluttered busy figures).
				for (int[] d : new int[][] {{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) {
					blend(s, x + d[0], y + d[1], 0x6A7090, 0.8);
				}
			}
		}
		// Stars, faint first so bright ones sit on top.
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < figure.size() - inside.size(); i++) {
			order.add(i);
		}
		order.sort((a, b) -> Double.compare(figure.get(b).magnitude(), figure.get(a).magnitude()));
		for (int i : order) {
			Sketch.FigureStar fs = figure.get(i);
			int x = (int) Math.round(p[i][0]), y = (int) Math.round(p[i][1]);
			Integer index = indexByHip.get(fs.hip());
			int rgb = index == null ? 0xE8EEFF : StarStyle.colorForBv(stars.bv[index]);
			boolean found = foundHips.contains(fs.hip()) || fs.hip() == highlightHip;
			star(s, x, y, fs.magnitude(), found ? rgb : UNFOUND_RGB);
			if (fs.hip() == highlightHip) {
				brackets(s, x, y, fs.magnitude() < 0.8 ? 7 : 5);
			}
		}
		// Names: the highlighted star, then the brightest found ones (three in all).
		int labeled = 0;
		for (int k = order.size() - 1; k >= 0 && labeled < 3; k--) {
			int i = order.get(k);
			Sketch.FigureStar fs = figure.get(i);
			boolean wanted = fs.hip() == highlightHip || (highlightHip == 0 && foundHips.contains(fs.hip()));
			String name = names.get(fs.hip());
			if (wanted && name != null) {
				s.labels.add(new Sketch.Label(name, (int) Math.round(p[i][0]), (int) Math.round(p[i][1]), fs.hip() == highlightHip ? 0xFFFFFFFF : LABEL, true));
				labeled++;
			}
		}
		compass(s);
		return s;
	}

	static List<Sketch.FigureStar> figureStars(ConstellationCatalog f, int c, List<int[]> segmentsOut) {
		int from = f.first[c], to = f.first[c + 1], n = to - from;
		int[] ahip = new int[n], bhip = new int[n];
		float[][] a = new float[n][], b = new float[n][];
		float[] amag = new float[n], bmag = new float[n];
		for (int s = from; s < to; s++) {
			int k = s - from;
			ahip[k] = f.ahip[s];
			bhip[k] = f.bhip[s];
			a[k] = new float[] {f.ax[s], f.ay[s], f.az[s]};
			b[k] = new float[] {f.bx[s], f.by[s], f.bz[s]};
			amag[k] = f.amag[s];
			bmag[k] = f.bmag[s];
		}
		return new ArrayList<>(Sketch.uniqueStars(ahip, bhip, a, b, amag, bmag, segmentsOut));
	}

	// ---------------------------------------------------------------- planets and moons

	/** Moon colors for the dots (each moon's main surface color). */
	private static int moonColor(SolarSystem.Moon m) {
		return switch (m.id) {
			case "io" -> 0xF3DC6A;
			case "europa" -> 0xEFE6D6;
			case "ganymede" -> 0xA8998A;
			case "callisto" -> 0x9C8E80;
			case "titan" -> 0xE0A14A;
			default -> 0xDDDDDD;
		};
	}

	/**
	 * A planet as seen on the night you first found it, with its big moons where they were then (their distances
	 * squeezed to fit the plate, keeping their order and side).
	 */
	static Sketch planet(SolarSystem.Planet planet, double julianDay, Planets planets, int w, int h, String nightLabel) {
		Sketch s = background(w, h, planet.ordinal() * 17 + 3);
		boolean hasMoons = false;
		for (SolarSystem.Moon m : SolarSystem.Moon.values()) {
			hasMoons |= m.planet == planet;
		}
		String kind = planet.id;
		int radius = PlanetPlate.radius(kind);
		if (planet == SolarSystem.Planet.JUPITER) {
			radius = 22; // room for the moons
		}
		if (planet == SolarSystem.Planet.SATURN) {
			// Keep room for Saturn's complete rings and the outer moon markers on narrow plates.
			int available = Math.min(w, h) - 20;
			while (radius > 1 && PlanetPlate.size(kind, radius) > available) {
				radius--;
			}
		}
		double ringTilt = 0.3;
		SolarSystem.Snapshot snap = planets == null || Double.isNaN(julianDay) ? null : SolarSystem.compute(planets, Planets.ttDays(julianDay));
		if (snap != null && planet == SolarSystem.Planet.SATURN) {
			// Signed by which face we see (the sub-Earth latitude; Astronomy Engine's ring tilt doesn't say, see D-027).
			SolarSystem.PlanetView sv = snap.planet(planet);
			double face = io.github.elixf7.realnightsky.astro.PlanetRotation.orientation(planet, Planets.ttDays(julianDay), sv.direction(),
				sv.distanceAu()).subEarthLatitude();
			ringTilt = Math.abs(Math.sin(Math.toRadians(face))) * (face < 0 ? -1 : 1);
		}
		Sketch picture = PlanetPlate.paint(kind, radius, ringTilt);
		int cx = w / 2, cy = h / 2 - 4;
		if (planet == SolarSystem.Planet.PLUTO) {
			// Pluto and Charon side by side (playtest, 2026-11-26), Charon at its true size: 1,212 km to Pluto's 2,377.
			Sketch charon = PlanetPlate.paint("charon", Math.max(4, Math.round(radius * 0.51F)), 0.0);
			int gap = 6;
			int total = picture.width + gap + charon.width;
			int left = cx - total / 2;
			paste(s, picture, left, cy - picture.height / 2);
			paste(s, charon, left + picture.width + gap, cy - charon.height / 2);
			s.labels.add(new Sketch.Label("Charon", left + picture.width + gap + charon.width / 2, cy + charon.height / 2 + 5, DIM_LABEL, false));
		} else {
			paste(s, picture, cx - picture.width / 2, cy - picture.height / 2);
		}
		if (snap != null && hasMoons) {
			SolarSystem.PlanetView view = snap.planet(planet);
			double[] d = view.direction();
			double nx = -d[2] * d[0], ny = -d[2] * d[1], nz = 1 - d[2] * d[2];
			double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
			nx /= nl;
			ny /= nl;
			nz /= nl;
			double ex = ny * d[2] - nz * d[1], ey = nz * d[0] - nx * d[2], ez = nx * d[1] - ny * d[0];
			double radiusRad = Math.toRadians(view.diameterArcsec() / 2.0 / 3600.0);
			double farthest = 1.5;
			List<double[]> offsets = new ArrayList<>();
			List<SolarSystem.MoonView> views = new ArrayList<>();
			for (SolarSystem.MoonView m : snap.moons()) {
				if (m.moon().planet != planet) {
					continue;
				}
				double[] md = m.direction();
				double east = (md[0] * ex + md[1] * ey + md[2] * ez) / radiusRad;
				double north = (md[0] * nx + md[1] * ny + md[2] * nz) / radiusRad;
				offsets.add(new double[] {-east, -north}); // screen x = west, y = south
				views.add(m);
				farthest = Math.max(farthest, Math.abs(east));
			}
			int edge = planet == SolarSystem.Planet.SATURN ? (int) Math.round(radius * 2.27) : radius;
			double span = Math.max(4, w / 2.0 - 8 - edge - 4);
			for (int k = 0; k < views.size(); k++) {
				double[] o = offsets.get(k);
				double ax = Math.abs(o[0]);
				double squeezed = ax <= 1.0 ? ax * edge : edge + 4 + (ax - 1.0) / Math.max(0.5, farthest - 1.0) * span;
				double ratio = ax < 1e-6 ? 0 : squeezed / ax;
				int x = (int) Math.round(cx + Math.signum(o[0]) * squeezed);
				int y = (int) Math.round(cy + Math.max(-h / 2.0 + 10, Math.min(h / 2.0 - 16, o[1] * ratio)));
				SolarSystem.MoonView mv = views.get(k);
				int rgb = mv.hidden() ? 0x50556A : moonColor(mv.moon());
				blend(s, x, y, rgb, 1);
				blend(s, x + 1, y, rgb, 1);
				blend(s, x, y + 1, rgb, 1);
				blend(s, x + 1, y + 1, rgb, 1);
				String letter = mv.moon().id.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
				s.labels.add(new Sketch.Label(letter, x + 1, y + 4, mv.hidden() ? 0xFF50556A : DIM_LABEL, false));
			}
		}
		s.labels.add(new Sketch.Label(nightLabel, 3 + nightLabel.length() * 3, h - 11, 0xFF6F7690, false));
		compass(s);
		return s;
	}

	/** A moon on its own, big, with a caption. */
	static Sketch moon(SolarSystem.Moon moon, int w, int h, String caption) {
		Sketch s = background(w, h, moon.ordinal() * 13 + 7);
		Sketch picture = PlanetPlate.paint(moon.id, 32, 0.0);
		paste(s, picture, w / 2 - picture.width / 2, h / 2 - 4 - picture.height / 2);
		s.labels.add(new Sketch.Label(caption, w / 2, h - 13, 0xFF8A8FA8, false));
		return s;
	}

	static void paste(Sketch onto, Sketch picture, int x0, int y0) {
		for (int y = 0; y < picture.height; y++) {
			for (int x = 0; x < picture.width; x++) {
				int c = picture.get(x, y);
				if (c != 0) {
					onto.set(x0 + x, y0 + y, c);
				}
			}
		}
	}

	// ---------------------------------------------------------------- deep sky

	/** How strongly the painted glow shows on a plate (the sky draws it faint and additive too). */
	private static final double GLOW = 0.6;
	/** Faintest catalog star drawn on deep-sky plates (the spyglass's limit). */
	private static final float PLATE_STAR_LIMIT = 9.0F;

	/** The real stars around the object (gnomonic, north up, east left), as on the sky through the spyglass. */
	static void catalogStars(Sketch s, double[] center, float arcminPerPixel, StarCatalog stars) {
		double cx = center[0], cy = center[1], cz = center[2];
		double nx = -cz * cx, ny = -cz * cy, nz = 1 - cz * cz;
		double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
		nx /= nl;
		ny /= nl;
		nz /= nl;
		double ex = ny * cz - nz * cy, ey = nz * cx - nx * cz, ez = nx * cy - ny * cx;
		double pixelsPerRadian = 10800.0 / Math.PI / arcminPerPixel;
		double reach = Math.cos(Math.hypot(s.width, s.height) / 2.0 / pixelsPerRadian);
		for (int i = 0; i < stars.count; i++) {
			if (stars.mag[i] > PLATE_STAR_LIMIT) {
				continue;
			}
			double d = stars.x[i] * cx + stars.y[i] * cy + stars.z[i] * cz;
			if (d < reach) {
				continue;
			}
			double east = (stars.x[i] * ex + stars.y[i] * ey + stars.z[i] * ez) / d;
			double north = (stars.x[i] * nx + stars.y[i] * ny + stars.z[i] * nz) / d;
			int x = (int) Math.round(s.width / 2.0 - east * pixelsPerRadian), y = (int) Math.round(s.height / 2.0 - north * pixelsPerRadian);
			// A spyglass view: stars a size step bigger than to the eye (as the sky grows them with zoom); the faintest
			// fade, so the field reads like the sky and the object still stands out.
			double m = stars.mag[i];
			int rgb = StarStyle.colorForBv(stars.bv[i]);
			if (m < 6.0) {
				star(s, x, y, m - 2.2, rgb);
			} else {
				blend(s, x, y, rgb, Math.max(0.25, 0.9 - (m - 6.0) * 0.22));
			}
		}
	}

	/** The object as the sky paints it (north up, east left), fitted to the plate, with its stars. */
	static Sketch deepSky(DeepSkyCatalog.Entry e, int w, int h, StarCatalog stars) {
		Sketch s = background(w, h, e.id().hashCode());
		int cx = w / 2, cy = h / 2;
		float radius = DeepSkyPainter.draws(e.painter()) ? DeepSkyPainter.drawnRadiusArcmin(e.painter(), e.major(), e.minor(), e.positionAngle(), 1e-6F) // true size: the plate is big enough
			: Math.max(10.0F, e.major() / 2.0F) * 1.3F;
		float scale = 2.0F * radius / (Math.min(w, h) - 14);
		catalogStars(s, e.direction(), scale, stars);
		if (DeepSkyPainter.draws(e.painter())) {
			DeepSkyPainter.Picture picture = DeepSkyPainter.paint(new DeepSkyPainter.Request(e.painter(), e.major(), e.minor(), e.positionAngle(),
				scale, -1.0F, 0.0F, 0.0F, 1.0F, 1.0F, false));
			int size = picture.size();
			for (int j = 0; j < size; j++) {
				for (int i = 0; i < size; i++) {
					int c = picture.pixels()[j * size + i];
					int a = (c >>> 24) & 0xFF;
					if (a > 0) {
						add(s, cx - size / 2 + i, cy + size / 2 - 1 - j, c & 0xFFFFFF, GLOW * a / 255.0);
					}
				}
			}
			float[] sparkles = DeepSkyPainter.sparkles(e.painter(), e.major(), e.minor(), e.positionAngle(), scale).clone();
			for (int k = 0; k + 4 < sparkles.length; k += 5) {
				int x = cx + Math.round(sparkles[k] / scale), y = cy + Math.round(sparkles[k + 1] / scale);
				star(s, x, y, sparkles[k + 2] > 0.5F ? 2.0 : 3.0, (int) sparkles[k + 3]);
			}
		} else {
			// Double stars and asterisms: a pale stipple of the shape.
			Sketch shape = Sketch.deepSky(e.kind().name(), e.major(), e.minor(), e.positionAngle(), w, h, e.id().hashCode());
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					if (shape.get(x, y) != 0) {
						blend(s, x, y, 0xE8EEFF, shape.get(x, y) == Sketch.INK ? 0.9 : 0.5);
					}
				}
			}
		}
		compass(s);
		return s;
	}
}
