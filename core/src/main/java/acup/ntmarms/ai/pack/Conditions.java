package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The conditions a raid's "when" may name, a registry by name: the mod's own (their names without a namespace, the
 * game's own predicates' names where those have one) and other mods' ({@code othermod:thing}, {@link #register}). The
 * mod's own come in a few shapes: true or false, a number's range, one of a list of ids, all of a list, a count by id.
 * What each reads of the game is the version's (Facts), by the same name; one a version has not is told of as an error
 * (PackKnown.condition), so a file moves from version to version and says itself what will not work.
 */
public final class Conditions {
    /** what they cost to ask, the cheap first: the player's own numbers, a look into the bags, the blocks and structures about, a function run */
    public static final int NUMBERS = 1, BAGS = 3, PLACE = 9, OUTSIDE = 12;

    /** an id written without a namespace is the author's own (a raid, a function), not the game's */
    private static final @Nullable String OWN = null;

    private static final Map<String, Condition.Type> TYPES = new TreeMap<>();

    private Conditions() {
    }

    static {
        // ---- the world
        TYPES.put("dimension", any("a dimension", false, 0));
        TYPES.put("time", Conditions::time);
        TYPES.put("day", number(0, 1e9, 0));
        TYPES.put("moon_phase", number(0, 7, 0));
        TYPES.put("raining", flag(0));
        TYPES.put("thundering", flag(0));
        TYPES.put("difficulty", words(0, "easy", "normal", "hard"));
        TYPES.put("players_online", number(0, 1e6, 0));
        TYPES.put("y", number(-4096, 4096, 0));
        TYPES.put("light", number(0, 15, NUMBERS));
        TYPES.put("can_see_sky", flag(NUMBERS));
        TYPES.put("biomes", any("a biome", true, 4));
        TYPES.put("structures", any("a structure", true, PLACE));
        // ---- the player
        TYPES.put("wears", all("an item", "minecraft", true, 2));
        TYPES.put("holds", any("an item", true, NUMBERS));
        TYPES.put("has", Conditions::carried);
        TYPES.put("health", number(0, 1e6, 0));
        TYPES.put("food", number(0, 1e6, 0));
        TYPES.put("level", number(0, 1e9, 0));
        TYPES.put("effects", all("an effect", "minecraft", false, NUMBERS));
        TYPES.put("gamemode", words(0, "survival", "adventure"));
        TYPES.put("team", names("a team's name", NUMBERS));
        TYPES.put("radiation", number(0, 1e9, NUMBERS));
        TYPES.put("bed_distance", number(0, 1e9, NUMBERS));
        TYPES.put("distance_to", Conditions::distance);
        TYPES.put("play_hours", number(0, 1e6, NUMBERS));
        TYPES.put("deaths", number(0, 1e9, NUMBERS));
        TYPES.put("kills", counts("a mob", true, NUMBERS));
        TYPES.put("stats", counts("a statistic as /scoreboard names it, minecraft.crafted:minecraft.clock", false, NUMBERS));
        // ---- how far the player has come
        TYPES.put("advancements", all("an advancement", "minecraft", false, NUMBERS));
        TYPES.put("recipes", all("a recipe", "minecraft", false, NUMBERS));
        TYPES.put("stage", names("a stage's name", NUMBERS));
        TYPES.put("tag", names("a tag of /tag", NUMBERS));
        TYPES.put("scores", counts("an objective of /scoreboard", false, NUMBERS));
        TYPES.put("quests", questsDone());
        // ---- the raids before
        TYPES.put("raids_came", counts("a raid", OWN, true, NUMBERS));
        TYPES.put("raids_won", counts("a raid", OWN, true, NUMBERS));
        TYPES.put("raids_lost", counts("a raid", OWN, true, NUMBERS));
        TYPES.put("days_since_raid", counts("a raid", OWN, true, NUMBERS));
        TYPES.put("raid_active", any("a raid", OWN, false, NUMBERS));
        // ---- the place
        TYPES.put("blocks_near", Conditions::blocksNear);
        TYPES.put("chunk_radiation", number(0, 1e9, NUMBERS));
        TYPES.put("pollution", counts("soot, poison, heavy_metal or fallout", false, NUMBERS));
        // ---- a data pack's own
        TYPES.put("predicate", all("a predicate", OWN, false, OUTSIDE));
        TYPES.put("function", all("a function", OWN, false, OUTSIDE));
    }

    /** another mod's own condition, by its namespaced name; before the files are read (the mod's constructor will do) */
    public static synchronized void register(String name, Condition.Type type) {
        if (name.indexOf(':') < 0) throw new IllegalArgumentException("a condition of another mod is named by its namespace, othermod:thing; got " + name);
        if (TYPES.putIfAbsent(name, type) != null) throw new IllegalArgumentException("there is a condition " + name + " already");
    }

    /** the tests: one registered taken out again */
    static synchronized void forget(String name) {
        TYPES.remove(name);
    }

    static synchronized Condition.@Nullable Type of(String name) {
        return TYPES.get(name.startsWith(PackFiles.MOD + ":") ? name.substring(PackFiles.MOD.length() + 1) : name);
    }

    public static synchronized List<String> names() {
        return List.copyOf(TYPES.keySet());
    }

    // ---- the shapes

    private record Made(int cost, String wanted, Predicate<Facts> is, java.util.function.Function<Facts, String> says) implements Condition {
        @Override
        public boolean test(Facts f) {
            return is.test(f);
        }

        @Override
        public String now(Facts f) {
            return says.apply(f);
        }
    }

    private static Condition.Type flag(int cost) {
        return (r, key) -> {
            Boolean want = r.truth(key);
            return want == null ? null : new Made(cost, key + ": " + want, f -> f.flag(key) == want, f -> String.valueOf(f.flag(key)));
        };
    }

    private static Condition.Type number(double least, double most, int cost) {
        return (r, key) -> {
            Range want = r.range(key, least, most);
            return want == null ? null : new Made(cost, key + ": " + want, f -> want.has(f.number(key)), f -> shown(f.number(key)));
        };
    }

    private static String shown(double v) {
        return Double.isNaN(v) ? "none" : Range.number(v);
    }

    /** one of the list is enough */
    private static Condition.Type any(String what, boolean tags, int cost) {
        return any(what, "minecraft", tags, cost);
    }

    private static Condition.Type any(String what, @Nullable String namespace, boolean tags, int cost) {
        return (r, key) -> anyOf(key, r.ids(key, what, namespace, tags), cost);
    }

    /** as {@link #any}, of plain names (a stage, a team) */
    private static Condition.Type names(String what, int cost) {
        return (r, key) -> anyOf(key, r.strings(key, what), cost);
    }

    private static Condition.Type words(int cost, String... words) {
        Collection<String> known = List.of(words);
        return (r, key) -> {
            List<String> want = r.strings(key, "one of " + String.join(", ", known));
            if (want == null) return null;
            for (String w : want) if (!known.contains(w)) {
                r.error(key, "expected one of " + String.join(", ", known) + ", got \"" + w + "\"" + PackReader.maybe(w, known));
                return null;
            }
            return anyOf(key, want, cost);
        };
    }

    private static @Nullable Condition anyOf(String key, @Nullable List<String> want, int cost) {
        if (want == null || want.isEmpty()) return null;
        return new Made(cost, key + ": " + String.join(" or ", want), f -> {
            for (String s : want) if (f.is(key, s)) return true;
            return false;
        }, f -> which(f, key, want));
    }

    /** every one of the list */
    private static Condition.Type all(String what, @Nullable String namespace, boolean tags, int cost) {
        return (r, key) -> {
            List<String> want = r.ids(key, what, namespace, tags);
            if (want == null || want.isEmpty()) return null;
            return new Made(cost, key + ": " + String.join(" and ", want), f -> {
                for (String s : want) if (!f.is(key, s)) return false;
                return true;
            }, f -> which(f, key, want));
        };
    }

    /** what is so: the version's words, else those of the list that are */
    private static String which(Facts f, String key, List<String> want) {
        String now = f.now(key);
        if (now != null) return now;
        List<String> has = new ArrayList<>();
        for (String s : want) if (f.is(key, s)) has.add(s);
        return has.isEmpty() ? want.size() == 1 ? "no" : "none of them" : has.size() == want.size() ? "yes" : "only " + String.join(", ", has);
    }

    /** { "id": 10, "other": { "max": 3 } }: every one of them, a number the least */
    private static Condition.Type counts(String what, boolean all, int cost) {
        return counts(what, "minecraft", all, cost);
    }

    /** all: the names are ids (#…: a tag), and a number alone counts every one of them together */
    private static Condition.Type counts(String what, @Nullable String namespace, boolean all, int cost) {
        return (r, key) -> {
            JsonElement e = r.get(key);
            if (e == null) return null;
            boolean byId = e.isJsonObject() && !e.getAsJsonObject().has("min") && !e.getAsJsonObject().has("max");
            if (!byId && !all) {
                r.error(key, "expected { \"<" + what + ">\": 10, … }, got " + PackReader.shown(e));
                return null;
            }
            if (!byId) {
                Range want = atLeast(e, r.range(r.at(key), e, 0, 1e12, false));
                return want == null ? null : new Made(cost, key + ": " + want, f -> want.has(f.count(key, null)), f -> shown(f.count(key, null)));
            }
            PackReader o = new PackReader(r.sink, r.at(key), e.getAsJsonObject());
            List<Condition> each = new ArrayList<>();
            for (String name : o.names()) {
                String id = all ? PackReader.tagged(r.sink, o.at(name), name, what, namespace) : name;
                JsonElement n = o.get(name);
                Range want = n == null ? null : atLeast(n, r.range(o.at(name), n, -1e12, 1e12, false));
                if (id != null && want != null)
                    each.add(new Made(cost, id + " " + want, f -> want.has(f.count(key, id)), f -> id + " " + shown(f.count(key, id))));
            }
            if (each.isEmpty()) {
                if (!r.sink.failed) r.error(key, "expected at least one \"<" + what + ">\": 10");
                return null;
            }
            return together(key, each, cost);
        };
    }

    private static Condition together(String key, List<Condition> each, int cost) {
        return new Made(cost, key + ": " + String.join(" and ", each.stream().map(Condition::wanted).toList()), f -> {
            for (Condition c : each) if (!c.test(f)) return false;
            return true;
        }, f -> String.join(", ", each.stream().map(c -> c.now(f)).toList()));
    }

    /** a count written as a number alone is the least of them: such counts only grow */
    private static @Nullable Range atLeast(JsonElement e, @Nullable Range r) {
        return r != null && e.isJsonPrimitive() ? new Range(r.min(), Double.POSITIVE_INFINITY) : r;
    }

    // ---- those with a shape of their own

    static final Range NIGHT = new Range(13000, 22999), DAYTIME = new Range(23000, 12999);

    private static @Nullable Condition time(PackReader r, String key) {
        JsonElement e = r.get(key);
        if (e == null) return null;
        Range want;
        String shown;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            shown = e.getAsString();
            want = shown.equals("night") ? NIGHT : shown.equals("day") ? DAYTIME : null;
            if (want == null) {
                r.error(key, "expected \"day\", \"night\" or { \"min\": …, \"max\": … } in ticks 0 to 23999, got \"" + shown + "\""
                        + PackReader.maybe(shown, List.of("day", "night")));
                return null;
            }
        } else {
            want = r.range(r.at(key), e, 0, When.DAY - 1, true);
            if (want == null) return null;
            shown = want.toString();
        }
        return new Made(0, key + ": " + shown, f -> want.around(f.number(key)), f -> {
            double t = f.number(key);
            return Range.number(t) + (NIGHT.has(t) ? " (night)" : " (day)");
        });
    }

    /** carried, every one of the list: "minecraft:clock" or { "item": …, "count": 8 } (that many or more, or a range) */
    private static @Nullable Condition carried(PackReader r, String key) {
        List<Condition> each = r.list(key, (at, e) -> {
            String item;
            Range want = new Range(1, Double.POSITIVE_INFINITY);
            if (e.isJsonObject()) {
                PackReader o = new PackReader(r.sink, at, (JsonObject) e);
                item = o.required("item", "an item's id");
                JsonElement n = o.get("count");
                Range c = n == null ? null : atLeast(n, r.range(o.at("count"), n, 0, 1e6, false));
                if (c != null) want = c;
                o.done(true);
            } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
                item = e.getAsString();
            } else {
                r.sink.error(at, "expected an item's id or { \"item\": …, \"count\": … }, got " + PackReader.shown(e));
                return null;
            }
            String id = item == null ? null : PackReader.tagged(r.sink, at, item, "an item", "minecraft");
            if (id == null) return null;
            Range n = want;
            return new Made(BAGS, n.min() == 1 && n.max() == Double.POSITIVE_INFINITY ? id : id + " " + n, f -> n.has(f.count(key, id)),
                    f -> Range.number(f.count(key, id)) + " " + id);
        });
        return each == null || each.isEmpty() ? null : together(key, each, BAGS);
    }

    /** { "x": 100, "z": -40, "y": 64, "blocks": { "max": 200 } }: across, or in all with a y; "dimension" too, else in any */
    private static @Nullable Condition distance(PackReader r, String key) {
        PackReader o = r.object(key, "{ \"x\": …, \"z\": …, \"blocks\": { \"max\": 200 } }");
        if (o == null) return null;
        Double x = o.number("x", -3e7, 3e7), y = o.number("y", -4096, 4096), z = o.number("z", -3e7, 3e7);
        Range want = o.range("blocks", 0, 1e8);
        String dimension = o.id("dimension", "a dimension", "minecraft");
        o.done(true);
        if (x == null || z == null || want == null) {
            if (!r.sink.failed) r.error(key, "expected \"x\", \"z\" and \"blocks\"");
            return null;
        }
        Predicate<Facts> there = f -> dimension == null || f.is("dimension", dimension);
        java.util.function.ToDoubleFunction<Facts> far = f -> {
            double dx = f.count(key, "x") - x, dz = f.count(key, "z") - z, dy = y == null ? 0 : f.count(key, "y") - y;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        };
        return new Made(NUMBERS, key + " " + Range.number(x) + (y == null ? "" : " " + Range.number(y)) + " " + Range.number(z) + ": " + want
                + (dimension == null ? "" : " in " + dimension), f -> there.test(f) && want.has(far.applyAsDouble(f)),
                f -> there.test(f) ? Range.number(Math.rint(far.applyAsDouble(f))) : "another dimension");
    }

    /** the farthest blocks_near looks */
    static final int REACH = 32;

    /** { "block": "hbm:machine_reactor", "radius": 16, "count": 1 }: that many of these blocks (#…: of a tag) this near */
    private static @Nullable Condition blocksNear(PackReader r, String key) {
        PackReader o = r.object(key, "{ \"block\": …, \"radius\": 16 }");
        if (o == null) return null;
        List<String> blocks = o.ids("block", "a block", "minecraft", true);
        Integer radius = o.whole("radius", 1, REACH);
        JsonElement n = o.get("count");
        Range c = n == null ? new Range(1, Double.POSITIVE_INFINITY) : atLeast(n, r.range(o.at("count"), n, 0, 1e6, false));
        o.done(true);
        if (blocks == null || blocks.isEmpty() || c == null) {
            if (!r.sink.failed) r.error(key, "expected \"block\": a block's id, a tag of blocks or a list of them");
            return null;
        }
        int within = radius == null ? 16 : radius;
        // one id a question for the version: the radius, then the blocks
        String ask = within + " " + String.join(" ", blocks);
        return new Made(PLACE + 1, key + ": " + String.join(" or ", blocks) + " within " + within + (c.min() == 1 && c.max() == Double.POSITIVE_INFINITY ? "" : ", " + c),
                f -> c.has(f.count(key, ask)), f -> Range.number(f.count(key, ask)));
    }

    /** quests of FTB Quests by their ids (as its editor copies them), each done by the player's team; a chapter's id: the whole of it */
    private static Condition.Type questsDone() {
        return (r, key) -> {
            List<String> want = r.strings(key, "a quest's or a chapter's id, as FTB Quests' editor copies it (16 hex digits)");
            if (want == null || want.isEmpty()) return null;
            for (String w : want) if (!w.matches("[0-9A-Fa-f]{1,16}")) {
                r.error(key, "expected a quest's or a chapter's id, as FTB Quests' editor copies it (16 hex digits), got \"" + w + "\"");
                return null;
            }
            return new Made(NUMBERS, key + ": " + String.join(" and ", want), f -> {
                for (String s : want) if (!f.is(key, s)) return false;
                return true;
            }, f -> which(f, key, want));
        };
    }
}
