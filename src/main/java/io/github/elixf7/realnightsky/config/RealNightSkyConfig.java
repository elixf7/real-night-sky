package io.github.elixf7.realnightsky.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Real Night Sky's settings, stored in {@code config/realnightsky.json}. A stopgap until the real config screen (O-6, Phase 11);
 * changed in-game with the {@code /nightsky} commands.
 */
public final class RealNightSkyConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static RealNightSkyConfig instance = new RealNightSkyConfig();

	/** Which environment the sky is tuned for (Phase 11); Auto follows whether a shader pack is on. */
	public SkyLook skyLook = SkyLook.AUTO;
	/** Star brightness on top of the sky look, 0-200% (Phase 11). */
	public int starBrightness = 100;
	/**
	 * Latitude (degrees, north positive) at Z = 0 for a world whose latitude has never been set. 0 = the equator, so
	 * the poles are the same distance north and south (playtest, 2026-11-29; was 40°N). Not in the settings screen.
	 */
	public double latitude = 0.0;
	/** The latitude each world was set to, and the Z it was set at, by world name (Phase 11, D-034). */
	public java.util.Map<String, WorldLatitude> worldLatitudes = new java.util.HashMap<>();

	/** One world's chosen sky: this latitude at this Z. */
	public static final class WorldLatitude {
		public double latitude;
		public double anchorZ;

		public WorldLatitude() {}

		public WorldLatitude(double latitude, double anchorZ) {
			this.latitude = latitude;
			this.anchorZ = anchorZ;
		}
	}
	/** Walking north or south changes the latitude (Phase 11, playtest 2026-11-29); see ObserverLatitude. */
	public boolean latitudeFromPosition = true;
	/** Blocks from the north pole to the south pole when {@link #latitudeFromPosition} is on. */
	public int poleToPoleBlocks = 10_000;
	/** Minecraft days per full year of seasons (default 96, playtest 2026-11-23). */
	public double daysPerYear = 96.0;
	/** Date shown at noon of Minecraft day 0 (default the winter solstice, playtest 2026-11-23). */
	public String startDate = "2026-12-21";
	/** Extra calendar days on top of the clock, set by {@code /nightsky date}. */
	public double dateOffsetDays = 0.0;
	/** The chips on the Real Night Sky scope: date, latitude and zoom; zoom only; or none (Phase 11; replaces the observatory HUD). */
	public ScopeReadout scopeReadout = ScopeReadout.ALL;
	/** Stars come out brightest-first at dusk (and leave faintest-first at dawn). Phase 5. */
	public boolean duskOrder = true;
	/** Brighter stars and more faint stars from high up. Phase 5. */
	public boolean mountainBonus = true;
	/** Eye height (Y) where the mountaintop bonus is full; it starts at Y 80. 150 since 2026-11-29 (was 200: the full sky should come sooner). */
	public int mountainFullBonusY = 150;
	/** How constellations are drawn (Phase 6; playtest 2026-11-24: lines + pixel art by default). */
	public ConstellationStyle constellationStyle = ConstellationStyle.LINES_AND_ART;
	/** Only the constellation near the crosshair (default), or all of them. */
	public ConstellationScope constellationScope = ConstellationScope.NEAR_CROSSHAIR;
	/** Show constellations even without a spyglass in hand. Off by default. */
	public boolean constellationsWithoutSpyglass = false;
	/** Also show constellations while looking through the spyglass (never names). Off by default. */
	public boolean constellationsInSpyglass = false;
	/** Constellation line brightness (0-100%) and art brightness (0-200%: art may go brighter than the default). */
	public int constellationLineBrightness = 100;
	public int constellationArtBrightness = 100;
	/** Star size at the spyglass's 10× zoom, in % of the naked-eye size (Phase 7; 100 = no growth). */
	public int spyglassStarSize = 250;
	/** Show the spyglass-only stars (mag 6.5 to 9.0) while looking through the spyglass. */
	public boolean spyglassFaintStars = true;
	/** Real Night Sky's clear scope with a copper frame (true) or vanilla's overlay (false). playtest, 2026-11-24. */
	@SerializedName(value = "observatoryScope", alternate = "skywatchScope") // the name it had before the rename (D-037)
	public boolean observatoryScope = true;
	/** Show the picked object's name next to it on the sky (the brackets always show). */
	public boolean selectionLabel = true;
	/** Volume of the chime when a named star's card opens, 0-100% (0 = off). */
	public int chimeVolume = 30;
	/** Scroll wheel zooms further while looking through the spyglass (instead of switching hotbar slots). */
	public boolean scrollZoom = true;
	/** Highest scroll zoom: 40, 60 or 80 (×, Phase 13, D-023). */
	public int maxZoom = 80;
	/** Above 40×, turn the view with the sky while an object is selected (Phase 13, D-023). */
	public boolean autoTrack = true;
	/** Right-click once to raise the spyglass and again to lower it, instead of holding (playtest, 2026-11-25). */
	public boolean toggleZoom = true;
	/** Show the planets (Phase 8). */
	public boolean showPlanets = true;
	/** Planet size through the spyglass (playtest, 2026-11-24: matched to the stars). */
	public PlanetSize planetSize = PlanetSize.MATCHED;
	/** Show Jupiter's four big moons and Titan through the spyglass. */
	public boolean showMoons = true;
	/** Draw the selected planet's path across the sky (shows retrograde loops). */
	public boolean showPlanetPath = true;
	/** Show the Milky Way (Phase 9). */
	public boolean showMilkyWay = true;
	/** Milky Way brightness, 0-200% (100 = faint, like a real dark sky; playtest, 2026-11-25). */
	public int milkyWayBrightness = 100;
	/** Faint star-dust squares in the Milky Way, in the mod's star style. */
	public boolean milkyWayDust = true;
	/** The Sky Journal (Phase 10): the J key and its hint. Finds are still recorded when off. */
	public boolean journalEnabled = true;
	/** The "J Sky Journal" line above the spyglass's name when you switch to it. */
	public boolean journalHint = true;
	/** Read every catalog page without recording an observation. */
	public boolean atlasRevealAll = false;

	/** Client-side achievements and their atlas tab. */
	public boolean achievementsEnabled = true;
	public boolean achievementToasts = true;
	public boolean achievementFanfare = true;
	/** Show nebulae, star clusters and galaxies (Phase 9). */
	public boolean showDeepSky = true;
	/** Deep-sky picture brightness, 0-200%. */
	public int deepSkyBrightness = 100;
	/** Ceres, Vesta, Pallas and Juno: dots, cards and Find (Phase 17; everything on by default, playtest 2026-11-27). */
	public boolean showAsteroids = true;
	/** Encke's picture, comet markers and cards. */
	public boolean showComets = true;
	/** The six spacecraft icons through the spyglass. */
	public boolean showSpacecraft = true;
	/** Markers for asteroids and comets too faint to draw at this zoom, and for Halley. */
	public boolean faintVisitorMarkers = true;

	private transient LocalDate parsedStartDate;

	/** Sets the start date, keeping it valid (the day is clamped to the month's length). */
	public void setStartDate(int year, int month, int day) {
		LocalDate first = LocalDate.of(year, month, 1);
		startDate = first.withDayOfMonth(Math.max(1, Math.min(day, first.lengthOfMonth()))).toString();
		parsedStartDate = null;
	}

	public static RealNightSkyConfig get() {
		return instance;
	}

	public LocalDate startDate() {
		if (parsedStartDate == null) {
			try {
				parsedStartDate = LocalDate.parse(startDate);
			} catch (DateTimeParseException | NullPointerException e) {
				RealNightSkyClient.LOGGER.warn("Bad startDate '{}' in realnightsky.json; using 2026-12-21", startDate);
				startDate = "2026-12-21";
				parsedStartDate = LocalDate.of(2026, 12, 21);
			}
		}
		return parsedStartDate;
	}

	/** What this world's latitude was set to and where; for a world never set, the default at Z = 0. */
	public WorldLatitude worldLatitude(String world) {
		WorldLatitude chosen = worldLatitudes.get(world);
		return chosen != null ? chosen : new WorldLatitude(latitude, 0.0);
	}

	/** The latitude at this Z in this world: the chosen latitude, shifted by travel north or south of where it was chosen. */
	public double latitudeAt(String world, double z) {
		WorldLatitude chosen = worldLatitude(world);
		return latitudeFromPosition ? io.github.elixf7.realnightsky.astro.ObserverLatitude.at(chosen.latitude, z - chosen.anchorZ, poleToPoleBlocks) : chosen.latitude;
	}

	/** Chooses this world's sky for where you stand: this latitude at this Z, shifting from there as you travel. */
	public void setLatitudeHere(String world, double degrees, double z) {
		worldLatitudes.put(world, new WorldLatitude(Math.max(-90.0, Math.min(90.0, degrees)), Double.isFinite(z) ? z : 0.0));
	}

	private void sanitize() {
		if (worldLatitudes == null) {
			worldLatitudes = new java.util.HashMap<>();
		}
		worldLatitudes.values().removeIf(chosen -> chosen == null || !Double.isFinite(chosen.latitude) || !Double.isFinite(chosen.anchorZ));
		for (WorldLatitude chosen : worldLatitudes.values()) {
			chosen.latitude = Math.max(-90.0, Math.min(90.0, chosen.latitude));
		}
		if (!Double.isFinite(latitude)) {
			latitude = 0.0;
		}
		latitude = Math.max(-90.0, Math.min(90.0, latitude));
		poleToPoleBlocks = Math.max(io.github.elixf7.realnightsky.astro.ObserverLatitude.MIN_SPAN,
			Math.min(io.github.elixf7.realnightsky.astro.ObserverLatitude.MAX_SPAN, poleToPoleBlocks));
		if (!Double.isFinite(daysPerYear) || daysPerYear < 1.0) {
			daysPerYear = 96.0;
		}
		if (!Double.isFinite(dateOffsetDays)) {
			dateOffsetDays = 0.0;
		}
		if (mountainFullBonusY == 0) {
			mountainFullBonusY = 150; // missing from an older realnightsky.json
		}
		mountainFullBonusY = Math.max(100, Math.min(320, mountainFullBonusY));
		if (skyLook == null) {
			skyLook = SkyLook.AUTO; // missing or unknown in realnightsky.json
		}
		starBrightness = Math.max(0, Math.min(200, starBrightness));
		if (constellationStyle == null) {
			constellationStyle = ConstellationStyle.LINES_AND_ART; // missing or unknown in realnightsky.json
		}
		if (scopeReadout == null) {
			scopeReadout = ScopeReadout.ALL;
		}
		if (constellationScope == null) {
			constellationScope = ConstellationScope.NEAR_CROSSHAIR;
		}
		constellationLineBrightness = Math.max(0, Math.min(100, constellationLineBrightness));
		constellationArtBrightness = Math.max(0, Math.min(200, constellationArtBrightness));
		if (spyglassStarSize == 0) {
			spyglassStarSize = 250; // missing from an older realnightsky.json
		}
		spyglassStarSize = Math.max(100, Math.min(400, spyglassStarSize));
		chimeVolume = Math.max(0, Math.min(100, chimeVolume));
		if (maxZoom == 0) {
			maxZoom = 80; // missing from an older realnightsky.json
		}
		maxZoom = maxZoom <= 40 ? 40 : maxZoom <= 60 ? 60 : 80;
		if (planetSize == null) {
			planetSize = PlanetSize.MATCHED; // missing or unknown in realnightsky.json
		}
		parsedStartDate = null;
		startDate();
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("realnightsky.json");
	}

	/** Loads the config file, creating it with defaults if it doesn't exist yet. */
	public static void load() {
		Path path = path();
		OldNames.adopt(path.resolveSibling(OldNames.OLD_ID + ".json"), path);
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				RealNightSkyConfig loaded = GSON.fromJson(reader, RealNightSkyConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (IOException | JsonParseException e) {
				RealNightSkyClient.LOGGER.warn("Couldn't read {}; using defaults", path, e);
			}
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		Path path = path();
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			RealNightSkyClient.LOGGER.warn("Couldn't save {}", path, e);
		}
	}

	/** Call after changing fields: validates, then saves. */
	public static void changed() {
		instance.sanitize();
		save();
	}
}
