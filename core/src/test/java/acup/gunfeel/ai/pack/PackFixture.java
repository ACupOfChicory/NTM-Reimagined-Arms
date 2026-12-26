package acup.gunfeel.ai.pack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameRandom;

/** The example files of the mod's own jar (data/example) and an author's few, for the tests of the pack. */
final class PackFixture {
    static final String[][] EXAMPLES = {{"bot_tier", "conscript"}, {"bot_tier", "veteran"}, {"bot_faction", "undead"}, {"bot_group", "night_patrol"},
            {"bot_group", "zombie_guard"}, {"bot_raid", "steel_hunters"}, {"bot_raid", "fallout_siege"},
            {"bot_faction", "fbi"}, {"bot_group", "fbi_agents"}, {"bot_takeover", "ntm_fbi_raid"}};

    private PackFixture() {
    }

    static PackFiles.Kind kind(String folder) {
        for (PackFiles.Kind k : PackFiles.Kind.values()) if (k.folder.equals(folder)) return k;
        throw new AssertionError(folder);
    }

    static PackFiles examples() {
        PackFiles f = new PackFiles();
        for (String[] e : EXAMPLES) put(f, e[0], "example:" + e[1], text(e[0], e[1]));
        return f;
    }

    static String text(String folder, String name) {
        try {
            return Files.readString(Path.of("src/main/resources/data/example/ntmgunfeel", folder, name + ".json"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    static void put(PackFiles f, String folder, String id, String text) {
        f.put(kind(folder), id, folder + "/" + id.substring(id.indexOf(':') + 1) + ".json", text);
    }

    static BotPack pack(PackFiles f) {
        return BotPack.read(f, PackKnown.ALL);
    }

    /** the examples with one file more, mypack:&lt;name&gt; */
    static BotPack with(String folder, String name, String text) {
        PackFiles f = examples();
        put(f, folder, "mypack:" + name, text);
        return pack(f);
    }

    static String only(BotPack p) {
        if (p.problems.size() != 1) throw new AssertionError("one problem expected: " + p.problems);
        return p.problems.get(0).toString();
    }

    /** a raid of the example's group with these fields besides */
    static BotRaid raid(String fields) {
        BotPack p = with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"]" + (fields.isEmpty() ? "" : ", " + fields) + " }");
        if (!p.problems.isEmpty()) throw new AssertionError(fields + ": " + p.problems);
        return p.raids.get("mypack:x");
    }

    static When when(String block) {
        return raid("\"when\": " + block).when();
    }

    static GameRandom random(long seed) {
        java.util.Random r = new java.util.Random(seed);
        return new GameRandom() {
            @Override public long nextLong() { return r.nextLong(); }
            @Override public float nextFloat() { return r.nextFloat(); }
            @Override public double nextDouble() { return r.nextDouble(); }
            @Override public double nextGaussian() { return r.nextGaussian(); }
            @Override public boolean nextBoolean() { return r.nextBoolean(); }
            @Override public int nextInt(int bound) { return r.nextInt(bound); }
        };
    }

    /** what is so of a player, each fact as a test sets it */
    static final class Now implements Facts {
        final Map<String, Boolean> flags = new HashMap<>();
        final Map<String, Double> numbers = new HashMap<>(), counts = new HashMap<>();
        final Set<String> is = new HashSet<>();
        /** the conditions asked, in turn */
        final List<String> asked = new ArrayList<>();

        Now flag(String what, boolean v) {
            flags.put(what, v);
            return this;
        }

        Now number(String what, double v) {
            numbers.put(what, v);
            return this;
        }

        Now count(String what, @Nullable String id, double v) {
            counts.put(what + " " + id, v);
            return this;
        }

        Now so(String what, String... ids) {
            for (String id : ids) is.add(what + " " + id);
            return this;
        }

        @Override
        public boolean flag(String what) {
            asked.add(what);
            return flags.getOrDefault(what, false);
        }

        @Override
        public double number(String what) {
            asked.add(what);
            return numbers.getOrDefault(what, Double.NaN);
        }

        @Override
        public boolean is(String what, String id) {
            asked.add(what);
            return is.contains(what + " " + id);
        }

        @Override
        public double count(String what, @Nullable String id) {
            asked.add(what);
            return counts.getOrDefault(what + " " + id, 0.0);
        }

        @Override
        public @Nullable String now(String what) {
            return null;
        }

        @Override
        public Object player() {
            return this;
        }

        @Override
        public Object level() {
            return this;
        }
    }

    /** at night in the overworld in a suit of steel: what the example raid wants */
    static Now steelAtNight() {
        return new Now().so("dimension", "minecraft:overworld").number("time", 14000).number("day", 30)
                .so("wears", "hbm:steel_helmet", "hbm:steel_plate", "hbm:steel_legs", "hbm:steel_boots");
    }
}
