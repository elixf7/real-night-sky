package io.github.elixf7.realnightsky.learn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * What you've found in the sky, and when (Phase 10). No Minecraft imports, so it's unit-tested.
 *
 * Plain idea: every time an object's info card opens, we write down "this object, this world, this night". The
 * same object on the same night counts once. Everything the journal shows comes from that list:
 * <ul>
 *   <li><b>first seen</b>: the earliest entry;</li>
 *   <li><b>nights seen</b>: how many entries it has;</li>
 *   <li><b>familiarity</b>: 1 = spotted (found once), 2 = familiar (3 nights), 3 = known by heart (5 nights found
 *       without Find in sky's help that night).</li>
 * </ul>
 * A night is one noon-to-noon Minecraft day of the world it happened in (SkyClock.dayIndex), so a night never
 * splits at midnight.
 */
public final class Progress {
	public static final int FILE_VERSION = 2;
	public static final int FAMILIAR_NIGHTS = 3;
	public static final int KNOWN_UNAIDED_NIGHTS = 5;

	/**
	 * One entry in the log.
	 *
	 * @param world     the world or server name
	 * @param night     the world's day index (noon to noon)
	 * @param julianDay the sky's virtual date then (for the log's date and the planet sketches)
	 * @param y         your eye height (block Y)
	 * @param aided     Find in sky pointed you at it that night
	 */
	public record Sighting(String id, String world, long night, double julianDay, int y, boolean aided) {}

	/** Sightings in the order they happened. */
	private final List<Sighting> sightings = new ArrayList<>();
	/** "world|night|id" for each sighting, to count each object once per night. */
	private final Set<String> nightKeys = new HashSet<>();
	/** "world|night|id" for things Find in sky pointed at (this session only). */
	private final Set<String> aidedKeys = new HashSet<>();
	/** Ids found since the journal was last opened (shown as "new"). */
	private final Set<String> unread = new HashSet<>();
	/** First sighting per id. */
	private final Map<String, Sighting> first = new LinkedHashMap<>();
	private final Set<String> achievements = new LinkedHashSet<>();

	private static String key(String world, long night, String id) {
		return world + "|" + night + "|" + id;
	}

	/**
	 * Notes that the object's card opened.
	 *
	 * @return the new sighting, or null if it was already counted for this night
	 */
	public @Nullable Sighting record(String id, String world, long night, double julianDay, int y) {
		Objects.requireNonNull(id);
		String k = key(world, night, id);
		if (!nightKeys.add(k)) {
			return null;
		}
		Sighting s = new Sighting(id, world, night, julianDay, y, aidedKeys.contains(k));
		sightings.add(s);
		if (first.putIfAbsent(id, s) == null) {
			unread.add(id);
		}
		return s;
	}

	/** Find in sky is pointing at this object tonight: a sighting tonight won't count as "unaided". */
	public void markAided(String id, String world, long night) {
		aidedKeys.add(key(world, night, id));
	}

	/** Adds a sighting read from the save file (keeps its aided flag). */
	public void restore(Sighting s, boolean isUnread) {
		if (!nightKeys.add(key(s.world(), s.night(), s.id()))) {
			return;
		}
		sightings.add(s);
		first.putIfAbsent(s.id(), s);
		if (isUnread) {
			unread.add(s.id());
		}
	}

	public boolean has(String id) {
		return first.containsKey(id);
	}

	public @Nullable Sighting firstSighting(String id) {
		return first.get(id);
	}

	/** Nights this object has been found on. */
	public int nights(String id) {
		int n = 0;
		for (Sighting s : sightings) {
			if (s.id().equals(id)) {
				n++;
			}
		}
		return n;
	}

	/** Nights it was found without Find in sky's help. */
	public int unaidedNights(String id) {
		int n = 0;
		for (Sighting s : sightings) {
			if (s.id().equals(id) && !s.aided()) {
				n++;
			}
		}
		return n;
	}

	/** 0 = not found, 1 = spotted, 2 = familiar, 3 = known by heart. */
	public int familiarity(String id) {
		if (!has(id)) {
			return 0;
		}
		if (unaidedNights(id) >= KNOWN_UNAIDED_NIGHTS) {
			return 3;
		}
		return nights(id) >= FAMILIAR_NIGHTS ? 2 : 1;
	}

	/** Found ids of one kind, in the order they were first found. */
	public List<String> found(SkyIds.Kind kind) {
		List<String> out = new ArrayList<>();
		for (String id : first.keySet()) {
			if (SkyIds.kind(id) == kind) {
				out.add(id);
			}
		}
		return out;
	}

	public int count(SkyIds.Kind kind) {
		return found(kind).size();
	}

	public int unreadCount() {
		return unread.size();
	}

	public boolean isUnread(String id) {
		return unread.contains(id);
	}

	public void markAllRead() {
		unread.clear();
	}

	public List<Sighting> sightings() {
		return Collections.unmodifiableList(sightings);
	}

	/** A night in the log: its world, night, date, height (of the first sighting) and what was found. */
	public record LogNight(String world, long night, double julianDay, int y, List<Sighting> sightings) {}

	/** The log, newest night first; within a night, in the order things were found. */
	public List<LogNight> log() {
		Map<String, List<Sighting>> byNight = new LinkedHashMap<>();
		for (Sighting s : sightings) {
			byNight.computeIfAbsent(s.world() + "|" + s.night(), k -> new ArrayList<>()).add(s);
		}
		List<LogNight> nights = new ArrayList<>();
		for (List<Sighting> list : byNight.values()) {
			Sighting a = list.get(0);
			nights.add(new LogNight(a.world(), a.night(), a.julianDay(), a.y(), List.copyOf(list)));
		}
		// Newest first by the time it was written: the order in the list is the order it happened.
		Collections.reverse(nights);
		return nights;
	}

	/** Which night (1st, 2nd, …) this sighting was for its object. */
	public int nightNumber(Sighting sighting) {
		int n = 0;
		for (Sighting s : sightings) {
			if (s.id().equals(sighting.id())) {
				n++;
			}
			if (s == sighting) {
				return n;
			}
		}
		return n;
	}

	public boolean unlock(String achievement) {
		return achievements.add(achievement);
	}

	public boolean unlocked(String achievement) {
		return achievements.contains(achievement);
	}

	public Set<String> achievements() {
		return Collections.unmodifiableSet(achievements);
	}

	/** Forgets everything (the settings screen's "Reset progress"). */
	public void clear() {
		sightings.clear();
		nightKeys.clear();
		aidedKeys.clear();
		unread.clear();
		first.clear();
		achievements.clear();
	}

	/** Ids sorted by a key, for index pages. */
	public static List<String> sorted(List<String> ids, Comparator<String> by) {
		List<String> copy = new ArrayList<>(ids);
		copy.sort(by);
		return copy;
	}
}
