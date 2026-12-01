package io.github.elixf7.realnightsky.learn;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * Saves and loads {@link Progress} as JSON (Phase 10). No Minecraft imports.
 *
 * <pre>
 * {"version": 2,
 *  "sightings": [{"id": "con:Lyr", "world": "Skytest", "night": 13, "jd": 2461396.3, "y": 142, "aided": false}, …],
 *  "unread": ["con:Lyr"], "achievements": ["the_long_game"]}
 * </pre>
 * A newer file version than we know is refused (so an old mod never overwrites a newer journal).
 */
public final class ProgressJson {
	private ProgressJson() {}

	public static String write(Progress progress) {
		JsonObject root = new JsonObject();
		root.addProperty("version", Progress.FILE_VERSION);
		JsonArray list = new JsonArray();
		JsonArray unread = new JsonArray();
		Set<String> unreadDone = new HashSet<>();
		for (Progress.Sighting s : progress.sightings()) {
			JsonObject o = new JsonObject();
			o.addProperty("id", s.id());
			o.addProperty("world", s.world());
			o.addProperty("night", s.night());
			o.addProperty("jd", s.julianDay());
			o.addProperty("y", s.y());
			o.addProperty("aided", s.aided());
			list.add(o);
			if (progress.isUnread(s.id()) && unreadDone.add(s.id())) {
				unread.add(s.id());
			}
		}
		root.add("sightings", list);
		root.add("unread", unread);
		JsonArray achievements = new JsonArray();
		progress.achievements().forEach(achievements::add);
		root.add("achievements", achievements);
		return root.toString();
	}

	/** Reads a saved journal into a new Progress. */
	public static Progress read(String json) throws IOException {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			int version = root.has("version") ? root.get("version").getAsInt() : 0;
			if (version > Progress.FILE_VERSION) {
				throw new IOException("Journal file is version " + version + ", newer than this version of Real Night Sky (" + Progress.FILE_VERSION + ")");
			}
			Set<String> unread = new HashSet<>();
			if (root.has("unread")) {
				for (JsonElement e : root.getAsJsonArray("unread")) {
					unread.add(e.getAsString());
				}
			}
			Progress progress = new Progress();
			if (root.has("achievements")) {
				for (JsonElement e : root.getAsJsonArray("achievements")) {
					if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
						progress.unlock(e.getAsString());
					}
				}
			}
			if (root.has("sightings")) {
				for (JsonElement e : root.getAsJsonArray("sightings")) {
					JsonObject o = e.getAsJsonObject();
					String id = o.get("id").getAsString();
					if (SkyIds.kind(id) == null) {
						continue; // not ours (from a future version, or hand-edited): skip it
					}
					progress.restore(new Progress.Sighting(id, o.get("world").getAsString(), o.get("night").getAsLong(),
						o.get("jd").getAsDouble(), o.get("y").getAsInt(), o.has("aided") && o.get("aided").getAsBoolean()), unread.contains(id));
				}
			}
			return progress;
		} catch (RuntimeException e) {
			throw new IOException("Bad journal file: " + e.getMessage(), e);
		}
	}
}
