package io.github.elixf7.realnightsky.learn;

import io.github.elixf7.realnightsky.astro.SolarSystem;
import java.util.Arrays;
import java.util.List;

/** One-time observing challenges. Ids are stable journal keys. */
public enum SkyAchievement {
	ICE_AND_FIRE("ice_and_fire", Tier.RARE, 0, 1),
	JUPITER_AND_COMPANY("jupiter_and_company", Tier.EPIC, 0, 2),
	OUT_OF_THE_SHADOWS("out_of_the_shadows", Tier.EPIC, 0, 3),
	DOUBLE_FEATURE("double_feature", Tier.LEGENDARY, 0, 4),
	A_MOON_ON_EITHER_SIDE("a_moon_on_either_side", Tier.RARE, 1, 1),
	THE_PLANET_THAT_WASNT("the_planet_that_wasnt", Tier.RARE, 1, 2),
	SIX_AROUND_SATURN("six_around_saturn", Tier.EPIC, 1, 3),
	THE_BACKWARD_MOON("going_against_the_grain", Tier.EPIC, 1, 4),
	THE_MORNING_AFTER("the_morning_after", Tier.RARE, 2, 1),
	A_PLANET_CRASHES_THE_PARTY("a_planet_crashes_the_party", Tier.EPIC, 2, 2),
	TALE_OF_A_TAIL("comet_and_get_it", Tier.LEGENDARY, 2, 3),
	DUSK_TILL_DAWN("dusk_till_dawn", Tier.LEGENDARY, 2, 4),
	SMOKE_SIGNALS("smoke_signals", Tier.RARE, 3, 1),
	AN_OWL_ON_A_SURFBOARD("an_owl_on_a_surfboard", Tier.EPIC, 3, 2),
	ANDROMEDA_AND_GUESTS("andromeda_and_guests", Tier.EPIC, 3, 3),
	THROUGH_THE_VEIL("lift_the_veil", Tier.EPIC, 3, 4),
	DAYBREAK_DELIVERY("daybreak_delivery", Tier.RARE, -1, 0),
	A_SLIVER_OF_VENUS("a_sliver_of_venus", Tier.RARE, -1, 0),
	WRONG_WAY_ROUND("wrong_way_round", Tier.RARE, -1, 0),
	OUT_OF_THE_BLUE("out_of_the_blue", Tier.EPIC, -1, 0),
	SMALL_WORLD("small_world", Tier.EPIC, -1, 0),
	THE_LONG_GAME("the_long_game", Tier.LEGENDARY, -1, 0),
	BREAKING_THE_ICE("breaking_the_ice", Tier.RARE, -1, 0),
	TITANIC("titanic", Tier.RARE, -1, 0),
	PUT_A_RING_ON_IT("put_a_ring_on_it", Tier.RARE, -1, 0),
	THE_DARK_SIDE("the_dark_side", Tier.EPIC, -1, 0),
	TWO_FACED("two_faced", Tier.EPIC, -1, 0),
	BELT_BUCKLE("belt_buckle", Tier.RARE, -1, 0),
	A_ROCK_SOLID_FIND("a_rock_solid_find", Tier.RARE, -1, 0),
	WEBB_SLINGER("webb_slinger", Tier.RARE, -1, 0),
	STILL_GETTING_A_SIGNAL("still_getting_a_signal", Tier.EPIC, -1, 0),
	FEELING_CRABBY("feeling_crabby", Tier.RARE, -1, 0),
	HEAVY_LIFTING("heavy_lifting", Tier.RARE, -1, 0),
	HERCULEAN_EFFORT("herculean_effort", Tier.RARE, -1, 0),
	NIGHT_OWL("night_owl", Tier.EPIC, -1, 0),
	HATS_OFF("hats_off", Tier.RARE, -1, 0),
	UP_IN_SMOKE("up_in_smoke", Tier.RARE, -1, 0),
	A_BLACK_EYE("a_black_eye", Tier.RARE, -1, 0),
	DOWN_THE_DRAIN("down_the_drain", Tier.EPIC, -1, 0),
	BARRED_ENTRY("barred_entry", Tier.EPIC, -1, 0);

	public enum Tier {
		RARE("rare", 0xFF80DBA4), EPIC("epic", 0xFFD39AF9), LEGENDARY("legendary", 0xFFFFCF73);

		public final String key;
		public final int color;

		Tier(String key, int color) {
			this.key = key;
			this.color = color;
		}

		public String nameKey() {
			return "realnightsky.achievement.tier." + key;
		}
	}

	public final String id;
	public final Tier tier;
	public final int branch;
	public final int step;

	SkyAchievement(String id, Tier tier, int branch, int step) {
		this.id = id;
		this.tier = tier;
		this.branch = branch;
		this.step = step;
	}

	public static final List<SkyAchievement> ACTIVE = Arrays.stream(values()).filter(SkyAchievement::active).toList();
	public static final String SECRET = "realnightsky.achievement.secret";

	public boolean active() {
		return branch >= 0;
	}

	public static List<SkyAchievement> displayed(Progress progress) {
		return Arrays.stream(values()).filter(badge -> badge.active() || progress.unlocked(badge.id)).toList();
	}

	public String sprite() {
		return "achievement/" + id;
	}

	public String sprite(boolean unlocked) {
		return unlocked ? sprite() : sprite() + "_locked";
	}

	public String titleKey() {
		return "realnightsky.achievement." + id + ".title";
	}

	public String descriptionKey() {
		return "realnightsky.achievement." + id + ".description";
	}

	public static boolean doubleShadow(SolarSystem.Snapshot solarSystem) {
		int shadows = 0;
		for (SolarSystem.MoonView moon : solarSystem.moons()) {
			if (moon.moon().planet == SolarSystem.Planet.JUPITER && moon.shadowDirection() != null && ++shadows >= 2) {
				return true;
			}
		}
		return false;
	}
}
