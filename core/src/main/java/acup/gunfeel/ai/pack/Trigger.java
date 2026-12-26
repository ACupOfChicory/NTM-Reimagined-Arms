package acup.gunfeel.ai.pack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What has a raid looked at ("on"): from time to time ("interval"), or something that happened to the player, narrowed by
 * the event's own fields ({ "event": "kill", "entity": "#minecraft:zombies" }). A registry by name, as Conditions: the
 * mod's own events and other mods' ({@link #register}); what happens the version tells ({@link Happening}).
 *
 * @param only by field, any one of these ids; none: whatever it was
 */
public record Trigger(String event, Map<String, List<String>> only) {
    public static final String INTERVAL = "interval", COMMAND = "command";
    /** with no "on" at all */
    static final List<Trigger> DEFAULT = List.of(new Trigger(INTERVAL, Map.of()));

    /** something that happened to a player: the event's name, and whether this id (#…: a tag) is what its field says */
    public interface Happening {
        String event();

        boolean is(String field, String id);
    }

    /** a field of an event: what an id in it is, of which namespace without one (null: the author's own), whether a tag will do */
    public record Field(String name, String what, @Nullable String namespace, boolean tags) {
    }

    private static final Map<String, List<Field>> EVENTS = new TreeMap<>();

    static {
        EVENTS.put(INTERVAL, List.of());
        EVENTS.put(COMMAND, List.of());
        EVENTS.put("quest", List.of(new Field("quest", "a quest's or a chapter's id", "", false)));
        EVENTS.put("advancement", List.of(new Field("advancement", "an advancement", "minecraft", false)));
        EVENTS.put("craft", List.of(new Field("item", "an item", "minecraft", true)));
        EVENTS.put("place", List.of(new Field("block", "a block", "minecraft", true)));
        EVENTS.put("kill", List.of(new Field("entity", "a mob", "minecraft", true), new Field("faction", "a faction", null, false)));
        EVENTS.put("enter_dimension", List.of(new Field("dimension", "a dimension", "minecraft", false)));
        EVENTS.put("enter_biome", List.of(new Field("biome", "a biome", "minecraft", true)));
        EVENTS.put("enter_structure", List.of(new Field("structure", "a structure", "minecraft", true)));
        EVENTS.put("wake", List.of());
        EVENTS.put("death", List.of());
        EVENTS.put("raid_won", List.of(new Field("raid", "a raid", null, false)));
        EVENTS.put("raid_lost", List.of(new Field("raid", "a raid", null, false)));
    }

    /** another mod's own event, by its namespaced name, with its fields; before the files are read */
    public static synchronized void register(String name, Field... fields) {
        if (name.indexOf(':') < 0) throw new IllegalArgumentException("an event of another mod is named by its namespace, othermod:thing; got " + name);
        if (EVENTS.putIfAbsent(name, List.of(fields)) != null) throw new IllegalArgumentException("there is an event " + name + " already");
    }

    public static synchronized List<String> names() {
        return List.copyOf(EVENTS.keySet());
    }

    private static synchronized @Nullable List<Field> fields(String event) {
        return EVENTS.get(event);
    }

    public boolean is(Happening h) {
        if (!h.event().equals(event)) return false;
        for (Map.Entry<String, List<String>> f : only.entrySet()) {
            boolean one = false;
            for (String id : f.getValue()) one |= h.is(f.getKey(), id);
            if (!one) return false;
        }
        return true;
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder(event);
        only.forEach((k, v) -> b.append(' ').append(k).append(' ').append(String.join(" or ", v)));
        return b.toString();
    }

    /** a list of events, each a name or { "event": …, its fields } */
    static List<Trigger> read(PackReader r, String key, PackKnown known) {
        List<Trigger> on = r.list(key, (at, e) -> one(r.sink, at, e, known));
        if (on == null) return DEFAULT;
        if (on.isEmpty() && !r.sink.failed) r.error(key, "expected at least one event: " + String.join(", ", names()));
        return List.copyOf(on);
    }

    private static @Nullable Trigger one(PackReader.Sink sink, String at, JsonElement e, PackKnown known) {
        PackReader o = null;
        String event, where = at;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            event = e.getAsString();
        } else if (e.isJsonObject()) {
            o = new PackReader(sink, at, (JsonObject) e);
            event = o.required("event", "one of " + String.join(", ", names()));
            where = o.at("event");
        } else {
            sink.error(at, "expected an event's name or { \"event\": … }, got " + PackReader.shown(e));
            return null;
        }
        if (event == null) return null;
        List<Field> fields = fields(event);
        String why = fields == null ? "there is no such event" + PackReader.maybe(event, names()) + "; the events: " + String.join(", ", names()) : known.event(event);
        if (why != null) {
            sink.error(where, why);
            return null;
        }
        Map<String, List<String>> only = new LinkedHashMap<>();
        if (o != null) {
            for (Field f : fields) {
                // (a quest's id is FTB Quests' own, a number in hex: no namespace)
                List<String> ids = "".equals(f.namespace) ? o.strings(f.name, f.what) : o.ids(f.name, f.what, f.namespace, f.tags);
                if (ids != null && !ids.isEmpty()) only.put(f.name, new ArrayList<>(ids));
            }
            o.done(true);
        }
        // (which quests are done is asked by their ids: of all of them at once there is no telling)
        if (event.equals("quest") && only.isEmpty() && !sink.failed) {
            sink.error(at, "expected { \"event\": \"quest\", \"quest\": \"<the quest's id>\" }");
            return null;
        }
        return new Trigger(event, java.util.Collections.unmodifiableMap(only));
    }
}
