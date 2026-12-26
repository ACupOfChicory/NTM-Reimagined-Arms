package acup.gunfeel.ai.pack;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** The actions there are, by name, and how a list of them is read ({@link Action}). */
final class Actions {
    private static final Map<String, Action.Type> TYPES = new TreeMap<>();

    private Actions() {
    }

    private record Made(String told, java.util.function.Consumer<Action.Deeds> does) implements Action {
        @Override
        public void run(Deeds d) {
            does.accept(d);
        }
    }

    /** the next raid of a chain */
    record Next(String raid, long ticks, boolean check) implements Action {
        @Override
        public void run(Deeds d) {
            d.raid(raid, ticks, check);
        }

        @Override
        public String told() {
            return "raid " + raid + (ticks == 0 ? "" : " in " + Range.number(ticks / 20.0) + " s");
        }
    }

    static {
        TYPES.put("command", (r, key) -> {
            String line = r.string(key, "a command, as \"give @s hbm:ingot_steel 4\"");
            if (line == null) return null;
            String bare = line.startsWith("/") ? line.substring(1) : line;
            return new Made("command " + bare, d -> d.command(bare));
        });
        TYPES.put("function", (r, key) -> {
            String id = r.id(key, "a function", null);
            return id == null ? null : new Made("function " + id, d -> d.function(id));
        });
        TYPES.put("message", (r, key) -> {
            JsonElement e = r.get(key);
            if (e == null) return null;
            return new Made("message " + PackReader.shown(e), d -> d.message(e));
        });
        TYPES.put("loot", (r, key) -> {
            String id = r.id(key, "a loot table", null);
            return id == null ? null : new Made("loot " + id, d -> d.loot(id));
        });
        TYPES.put("add_tag", tag(true));
        TYPES.put("remove_tag", tag(false));
        TYPES.put("raid", (r, key) -> {
            String id = r.id(key, "a raid", null);
            Double after = r.number("after_seconds", 0, 1e6);
            boolean check = r.flag("check", false);
            return id == null ? null : new Next(id, after == null ? 0 : Math.round(after * 20), check);
        });
    }

    private static Action.Type tag(boolean on) {
        return (r, key) -> {
            String name = r.string(key, "a tag's (a stage's) name");
            return name == null ? null : new Made(key + " " + name, d -> d.tag(name, on));
        };
    }

    static synchronized void register(String name, Action.Type type) {
        if (name.indexOf(':') < 0) throw new IllegalArgumentException("an action of another mod is named by its namespace, othermod:thing; got " + name);
        if (TYPES.putIfAbsent(name, type) != null) throw new IllegalArgumentException("there is an action " + name + " already");
    }

    static synchronized List<String> names() {
        return List.copyOf(TYPES.keySet());
    }

    private static synchronized Action.@Nullable Type of(String name) {
        return TYPES.get(name);
    }

    static List<Action> list(PackReader r, String key, PackKnown known) {
        List<Action> out = r.list(key, (at, e) -> one(r.sink, at, e, known));
        return out == null ? List.of() : List.copyOf(out);
    }

    private static @Nullable Action one(PackReader.Sink sink, String at, JsonElement e, PackKnown known) {
        if (!e.isJsonObject()) {
            sink.error(at, "expected an action, { \"command\": … }, got " + PackReader.shown(e));
            return null;
        }
        PackReader o = new PackReader(sink, at, (JsonObject) e);
        String name = null;
        for (String k : PackReader.keys((JsonObject) e)) {
            if (of(k) == null) continue;
            if (name != null) {
                sink.error(at, "is two actions, " + name + " and " + k + ": write each as an object of its own");
                return null;
            }
            name = k;
        }
        if (name == null) {
            String first = PackReader.keys((JsonObject) e).stream().filter(k -> !k.startsWith("_")).findFirst().orElse("");
            sink.error(at, "names no action" + PackReader.maybe(first, names()) + "; the actions: " + String.join(", ", names()));
            return null;
        }
        String why = known.action(name);
        if (why != null) {
            sink.error(o.at(name), why);
            return null;
        }
        Action a = of(name).read(o, name);
        o.done(true);
        return a;
    }
}
