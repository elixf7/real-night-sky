package io.github.elixf7.realnightsky.learn;

import io.github.elixf7.realnightsky.astro.AstroTime;
import io.github.elixf7.realnightsky.astro.SkyClock;
import java.util.HashMap;
import java.util.Map;

/** In-progress challenges for the current observing session. Earned badges live in Progress. */
public final class ObservingNight {
	public enum Phase {
		DAY, DUSK, DARK, DAWN
	}

	private final Map<String, Integer> sightings = new HashMap<>();
	private long night = Long.MIN_VALUE;
	private long date;
	private long clock;

	public boolean advance(long ticks, double julianDay) {
		long index = SkyClock.dayIndex(ticks);
		double fraction = Math.floorMod(ticks - SkyClock.NOON_TICK, SkyClock.TICKS_PER_DAY) / (double) SkyClock.TICKS_PER_DAY;
		long dateAtNoon = Math.round((julianDay - fraction) * 1_000_000);
		boolean reset = index != night || dateAtNoon != date || ticks < clock;
		if (reset) {
			sightings.clear();
		}
		night = index;
		date = dateAtNoon;
		clock = ticks;
		return reset;
	}

	public static Phase phase(double sunAngle) {
		double angle = AstroTime.wrap(sunAngle);
		if (angle < Math.PI / 2 || angle > 3 * Math.PI / 2) {
			return Phase.DAY;
		}
		if (angle < Math.PI / 2 + Math.toRadians(24)) {
			return Phase.DUSK;
		}
		if (angle > 3 * Math.PI / 2 - Math.toRadians(24)) {
			return Phase.DAWN;
		}
		return Phase.DARK;
	}

	public void observe(String id, Phase phase) {
		if (phase != Phase.DAY) {
			sightings.merge(id, 1 << phase.ordinal(), (a, b) -> a | b);
		}
	}

	public boolean seen(String id) {
		return sightings.containsKey(id);
	}

	public boolean seen(String id, Phase phase) {
		return (sightings.getOrDefault(id, 0) & (1 << phase.ordinal())) != 0;
	}
}
