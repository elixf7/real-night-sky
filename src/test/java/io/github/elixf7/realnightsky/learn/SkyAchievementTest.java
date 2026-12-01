package io.github.elixf7.realnightsky.learn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.Planets;
import io.github.elixf7.realnightsky.astro.SkyClock;
import io.github.elixf7.realnightsky.astro.SkyOrientation;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SkyAchievementTest {
	@Test
	void eachChallengeHasAUniqueIdAndPackagedArt() {
		var counts = new EnumMap<SkyAchievement.Tier, Integer>(SkyAchievement.Tier.class);
		var ids = new HashSet<String>();
		for (var badge : SkyAchievement.values()) {
			assertTrue(ids.add(badge.id), badge.id);
			if (badge.active()) {
				counts.merge(badge.tier, 1, Integer::sum);
				assertNotNull(getClass().getResource("/assets/realnightsky/textures/gui/sprites/" + badge.sprite(false) + ".png"), badge.id);
				assertNotNull(getClass().getResource("/assets/realnightsky/items/" + badge.sprite(false) + ".json"), badge.id);
			}
			assertNotNull(getClass().getResource("/assets/realnightsky/textures/gui/sprites/" + badge.sprite() + ".png"), badge.id);
			assertNotNull(getClass().getResource("/assets/realnightsky/items/achievement/" + badge.id + ".json"), badge.id);
		}
		assertEquals(5, counts.get(SkyAchievement.Tier.RARE));
		assertEquals(8, counts.get(SkyAchievement.Tier.EPIC));
		assertEquals(3, counts.get(SkyAchievement.Tier.LEGENDARY));
	}

	@Test
	void twilightSightingsShareOneNightButNeverCarryOver() {
		var night = new ObservingNight();
		var start = LocalDate.parse("2026-12-21");
		night.advance(13_000, SkyClock.virtualJulianDay(13_000, start, 0, 96));
		night.observe("planet:mercury", ObservingNight.phase(Math.PI / 2 + 0.1));
		night.advance(24_100, SkyClock.virtualJulianDay(24_100, start, 0, 96));
		night.observe("planet:venus", ObservingNight.phase(3 * Math.PI / 2 - 0.1));
		night.observe("planet:mars", ObservingNight.phase(0));
		assertTrue(night.seen("planet:mercury", ObservingNight.Phase.DUSK));
		assertTrue(night.seen("planet:venus", ObservingNight.Phase.DAWN));
		assertFalse(night.seen("planet:mars"));
		night.advance(30_000, SkyClock.virtualJulianDay(30_000, start, 0, 96));
		assertFalse(night.seen("planet:mercury"));
		assertFalse(night.seen("planet:venus"));
	}

	@Test
	void allSevenPlanetsClearTheHorizonOnAnEarlyDefaultCalendarNight() throws Exception {
		var planets = Planets.loadBundled();
		var start = LocalDate.parse("2026-12-21");
		double midnight = SkyClock.virtualJulianDay(11 * 24_000 + 18_000, start, 0, 96);
		var seen = EnumSet.noneOf(SolarSystem.Planet.class);
		for (int angle = 91; angle < 270; angle += 3) {
			double jd = midnight + (angle - 180) / 360.0;
			var sky = SkyOrientation.forMinecraftSun(jd, Math.toRadians(angle), Math.toRadians(40));
			var snapshot = SolarSystem.compute(planets, Planets.ttDays(jd));
			for (var view : snapshot.planets()) {
				var planet = view.planet();
				if ((planet == SolarSystem.Planet.NEPTUNE || planet == SolarSystem.Planet.URANUS) && (angle < 104 || angle > 256)) {
					continue;
				}
				double[] dir = view.direction();
				if (sky.apply(1, dir[0], dir[1], dir[2]) > Math.sin(Math.toRadians(4))) {
					seen.add(planet);
				}
			}
		}
		var planetsOtherThanEarth = EnumSet.allOf(SolarSystem.Planet.class);
		planetsOtherThanEarth.remove(SolarSystem.Planet.PLUTO);
		assertTrue(seen.containsAll(planetsOtherThanEarth), seen.toString());
	}

	@Test
	void doubleShadowsCanQualifyOnSeparateDates() throws Exception {
		var planets = Planets.loadBundled();
		assertTrue(SkyAchievement.doubleShadow(SolarSystem.compute(planets, tt("2027-01-02", 3.5))));
		assertTrue(SkyAchievement.doubleShadow(SolarSystem.compute(planets, tt("2027-01-09", 6))));
		assertFalse(SkyAchievement.doubleShadow(SolarSystem.compute(planets, tt("2027-01-09", 18))));
	}

	@Test
	void existingJournalLoadsAndAwardsPersistOnceUntilReset() throws Exception {
		var old = ProgressJson.read("""
			{"version":1,"sightings":[{"id":"craft:voyager1","world":"Skytest","night":5,"jd":2461415.0,"y":230}]}
			""");
		assertTrue(old.achievements().isEmpty());
		assertTrue(old.has("craft:voyager1"));
		String id = SkyAchievement.THE_LONG_GAME.id;
		assertFalse(SkyAchievement.displayed(old).contains(SkyAchievement.THE_LONG_GAME));
		assertTrue(old.unlock(id));
		assertFalse(old.unlock(id));
		var restored = ProgressJson.read(ProgressJson.write(old));
		assertEquals(Set.of(id), restored.achievements());
		assertTrue(SkyAchievement.displayed(restored).contains(SkyAchievement.THE_LONG_GAME));
		assertTrue(restored.has("craft:voyager1"));
		restored.clear();
		assertTrue(restored.achievements().isEmpty());
	}

	private static double tt(String date, double hour) {
		return AstroTime.julianDay(LocalDate.parse(date), hour) - AstroTime.J2000;
	}

}
