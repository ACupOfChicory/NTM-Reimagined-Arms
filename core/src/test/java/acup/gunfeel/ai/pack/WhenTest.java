package acup.gunfeel.ai.pack;

import static acup.gunfeel.ai.pack.PackFixture.only;
import static acup.gunfeel.ai.pack.PackFixture.when;
import static acup.gunfeel.ai.pack.PackFixture.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.pack.PackFixture.Now;

// A raid's conditions: every one of them so and not so, their joins, the cheap ones first, and what is told of each.
class WhenTest {
    /** a condition as an author writes it, what is so where it holds, what is so where it does not */
    private record Case(String json, Now yes, Now no) {
    }

    private static Now now() {
        return new Now();
    }

    private static final Map<String, List<Case>> CASES = new LinkedHashMap<>();

    private static void of(String name, String value, Now yes, Now no) {
        CASES.computeIfAbsent(name, k -> new ArrayList<>()).add(new Case("{ \"" + name + "\": " + value + " }", yes, no));
    }

    static {
        String q = "\"";
        of("dimension", "\"overworld\"", now().so("dimension", "minecraft:overworld"), now().so("dimension", "minecraft:the_nether"));
        of("time", "\"night\"", now().number("time", 13000), now().number("time", 12999));
        of("time", "\"day\"", now().number("time", 23500), now().number("time", 22999));
        of("time", "{ \"min\": 22000, \"max\": 2000 }", now().number("time", 100), now().number("time", 3000));
        of("day", "{ \"min\": 20 }", now().number("day", 20), now().number("day", 19));
        of("moon_phase", "0", now().number("moon_phase", 0), now().number("moon_phase", 4));
        of("raining", "true", now().flag("raining", true), now());
        of("raining", "false", now(), now().flag("raining", true));
        of("thundering", "true", now().flag("thundering", true), now());
        of("difficulty", "[\"normal\", \"hard\"]", now().so("difficulty", "hard"), now().so("difficulty", "easy"));
        of("players_online", "{ \"min\": 2 }", now().number("players_online", 2), now().number("players_online", 1));
        of("y", "{ \"max\": 40 }", now().number("y", 12), now().number("y", 64));
        of("light", "{ \"max\": 7 }", now().number("light", 7), now().number("light", 8));
        of("can_see_sky", "true", now().flag("can_see_sky", true), now());
        of("biomes", "[\"desert\", \"#minecraft:is_forest\"]", now().so("biomes", "#minecraft:is_forest"), now().so("biomes", "minecraft:plains"));
        of("structures", "\"#minecraft:village\"", now().so("structures", "#minecraft:village"), now());
        // worn together: one piece alone is not enough
        of("wears", "[\"hbm:steel_helmet\", \"hbm:steel_plate\"]", now().so("wears", "hbm:steel_helmet", "hbm:steel_plate"), now().so("wears", "hbm:steel_plate"));
        of("holds", "[\"hbm:gun_g3\", \"hbm:gun_stg77\"]", now().so("holds", "hbm:gun_stg77"), now());
        of("has", "[\"clock\", { \"item\": \"#c:ingots/steel\", \"count\": 8 }]", now().count("has", "minecraft:clock", 1).count("has", "#c:ingots/steel", 9),
                now().count("has", "minecraft:clock", 1).count("has", "#c:ingots/steel", 7));
        of("has", "{ \"item\": \"clock\", \"count\": { \"max\": 0 } }", now(), now().count("has", "minecraft:clock", 1));
        of("health", "{ \"min\": 10 }", now().number("health", 10), now().number("health", 9.5));
        of("food", "{ \"max\": 6 }", now().number("food", 6), now().number("food", 7));
        of("level", "{ \"min\": 30 }", now().number("level", 31), now().number("level", 2));
        of("effects", "\"minecraft:poison\"", now().so("effects", "minecraft:poison"), now());
        of("gamemode", "\"survival\"", now().so("gamemode", "survival"), now().so("gamemode", "adventure"));
        of("team", "\"red\"", now().so("team", "red"), now().so("team", "blue"));
        of("radiation", "{ \"min\": 200 }", now().number("radiation", 250), now().number("radiation", 0));
        of("bed_distance", "{ \"min\": 100 }", now().number("bed_distance", 300), now().number("bed_distance", 10));
        // no bed: neither near nor far
        of("bed_distance", "{ \"max\": 100 }", now().number("bed_distance", 10), now());
        of("distance_to", "{ \"x\": 100, \"z\": 0, \"blocks\": { \"max\": 50 } }", now().count("distance_to", "x", 60), now().count("distance_to", "x", 160));
        of("distance_to", "{ \"x\": 0, \"y\": 0, \"z\": 0, \"dimension\": \"the_nether\", \"blocks\": { \"max\": 50 } }", now().so("dimension", "minecraft:the_nether"),
                now().so("dimension", "minecraft:overworld"));
        of("play_hours", "{ \"min\": 5 }", now().number("play_hours", 5.5), now().number("play_hours", 1));
        of("deaths", "{ \"max\": 3 }", now().number("deaths", 0), now().number("deaths", 4));
        of("kills", "50", now().count("kills", null, 51), now().count("kills", null, 49));
        of("kills", "{ \"zombie\": 10, \"#minecraft:raiders\": { \"max\": 0 } }", now().count("kills", "minecraft:zombie", 10),
                now().count("kills", "minecraft:zombie", 10).count("kills", "#minecraft:raiders", 1));
        of("stats", "{ \"minecraft.crafted:minecraft.clock\": 2 }", now().count("stats", "minecraft.crafted:minecraft.clock", 2),
                now().count("stats", "minecraft.crafted:minecraft.clock", 1));
        of("advancements", "[\"story/mine_stone\", \"story/smelt_iron\"]", now().so("advancements", "minecraft:story/mine_stone", "minecraft:story/smelt_iron"),
                now().so("advancements", "minecraft:story/mine_stone"));
        of("recipes", "\"minecraft:clock\"", now().so("recipes", "minecraft:clock"), now());
        of("stage", "[\"steel_age\", \"Atom Age\"]", now().so("stage", "Atom Age"), now());
        of("tag", "\"hunted\"", now().so("tag", "hunted"), now());
        of("scores", "{ \"fame\": { \"min\": -5, \"max\": 5 } }", now().count("scores", "fame", -1), now().count("scores", "fame", 6));
        of("quests", "[\"0A1B2C3D4E5F6071\"]", now().so("quests", "0A1B2C3D4E5F6071"), now());
        of("raids_came", "{ \"x\": 1 }", now().count("raids_came", "mypack:x", 1), now());
        of("raids_won", "2", now().count("raids_won", null, 2), now().count("raids_won", null, 1));
        of("raids_lost", "{ \"example:steel_hunters\": { \"max\": 0 } }", now(), now().count("raids_lost", "example:steel_hunters", 1));
        // never came: no number of days
        of("days_since_raid", "{ \"x\": 5 }", now().count("days_since_raid", "mypack:x", 6), now().count("days_since_raid", "mypack:x", Double.NaN));
        of("raid_active", "\"x\"", now().so("raid_active", "mypack:x"), now());
        of("blocks_near", "{ \"block\": [\"hbm:machine_reactor\", \"stone\"], \"radius\": 8, \"count\": 2 }",
                now().count("blocks_near", "8 hbm:machine_reactor minecraft:stone", 2), now().count("blocks_near", "8 hbm:machine_reactor minecraft:stone", 1));
        of("chunk_radiation", "{ \"min\": 1 }", now().number("chunk_radiation", 3), now().number("chunk_radiation", 0));
        of("pollution", "{ \"soot\": 10 }", now().count("pollution", "soot", 12), now().count("pollution", "soot", 9));
        of("predicate", "\"stormy\"", now().so("predicate", "mypack:stormy"), now());
        of("function", "\"mypack:is_due\"", now().so("function", "mypack:is_due"), now());
    }

    @Test
    void everyConditionIsSoAndIsNotSo() {
        assertEquals(new TreeSet<>(Conditions.names()), new TreeSet<>(CASES.keySet()), "each condition has its case here");
        CASES.forEach((name, cases) -> {
            for (Case c : cases) {
                When w = when(c.json);
                assertTrue(w.test(c.yes), c.json);
                assertFalse(w.test(c.no), c.json);
                for (Now n : List.of(c.yes, c.no)) {
                    List<When.Line> out = new ArrayList<>();
                    assertEquals(w.test(n), w.explain(n, out), c.json);
                    assertEquals(1, out.size(), c.json);
                    assertTrue(out.get(0).wanted().startsWith(name), out.get(0).wanted());
                    assertFalse(out.get(0).now().isBlank(), c.json + ": what is so is told");
                }
            }
        });
    }

    @Test
    void theExampleComesInSteelAtNightAndNotWithAnyOneOfItOtherwise() {
        When w = PackFixture.pack(PackFixture.examples()).raids.get("example:steel_hunters").when();
        assertTrue(w.test(PackFixture.steelAtNight()));
        assertFalse(w.test(PackFixture.steelAtNight().number("time", 6000)));
        Now n = PackFixture.steelAtNight();
        n.is.remove("dimension minecraft:overworld");
        assertFalse(w.test(n));
        for (String piece : List.of("helmet", "plate", "legs", "boots")) {
            n = PackFixture.steelAtNight();
            n.is.remove("wears hbm:steel_" + piece);
            assertFalse(w.test(n), "without the " + piece);
        }
    }

    @Test
    void blocksJoinTheirConditions() {
        When w = when("{ \"raining\": true, \"any_of\": [ { \"day\": 3 }, { \"stage\": \"a\", \"not\": { \"stage\": \"b\", \"tag\": \"c\" } } ] }");
        assertFalse(w.test(now().flag("raining", true)));
        assertTrue(w.test(now().flag("raining", true).number("day", 3)));
        assertTrue(w.test(now().flag("raining", true).so("stage", "a")));
        assertTrue(w.test(now().flag("raining", true).so("stage", "a", "b")), "not both of them");
        assertFalse(w.test(now().flag("raining", true).so("stage", "a", "b").so("tag", "c")));
        assertFalse(w.test(now().number("day", 3)), "all of a block together");
        w = when("{ \"all_of\": [ { \"raining\": true }, { \"any_of\": [ { \"day\": 1 }, { \"day\": 2 } ] } ] }");
        assertTrue(w.test(now().flag("raining", true).number("day", 2)));
        assertFalse(w.test(now().flag("raining", true).number("day", 4)));
        assertTrue(When.ALWAYS.test(now()));
    }

    @Test
    void theCheapAreAskedFirstAndTheRestNotOnceOneIsNotSo() {
        When w = when("{ \"function\": \"f\", \"structures\": \"mineshaft\", \"has\": \"clock\", \"dimension\": \"the_nether\", \"radiation\": { \"min\": 5 } }");
        Now n = now().number("radiation", 6);
        assertFalse(w.test(n));
        assertEquals(List.of("dimension"), n.asked);
        n.so("dimension", "minecraft:the_nether").count("has", "minecraft:clock", 1);
        n.asked.clear();
        assertFalse(w.test(n));
        assertEquals(List.of("dimension", "radiation", "has", "structures"), n.asked, "no function run");
    }

    @Test
    void eachIsToldAsWrittenWithWhatIsSo() {
        When w = when("{ \"has\": { \"item\": \"clock\", \"count\": 2 }, \"time\": \"night\", \"any_of\": [ { \"thundering\": true }, { \"not\": { \"day\": { \"max\": 3 } } } ] }");
        List<When.Line> out = new ArrayList<>();
        assertFalse(w.explain(now().number("time", 6000).number("day", 2).count("has", "minecraft:clock", 5), out));
        assertEquals(List.of(new When.Line(0, true, "has: minecraft:clock 2 or more", "5 minecraft:clock"), new When.Line(0, false, "time: night", "6000 (day)"),
                new When.Line(0, false, "any of", ""), new When.Line(1, false, "all of", ""), new When.Line(2, false, "thundering: true", "false"),
                new When.Line(1, false, "all of", ""), new When.Line(2, false, "not", ""), new When.Line(3, true, "day: up to 3", "2")), out);
    }

    @Test
    void aConditionNobodyKnowsKeepsTheRaidAway() {
        // left out, it would let the raid come at any time
        BotPack p = with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"when\": { \"any_of\": [ { \"tiem\": \"night\" } ] } }");
        assertEquals("error: bot_raid/x.json, when.any_of[0].tiem: there is no such condition (did you mean \"time\"?)", only(p));
        assertNull(p.raids.get("mypack:x"));
        assertEquals("error: bot_raid/x.json, when.day: min 9 is more than max 3",
                only(with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"when\": { \"day\": { \"min\": 9, \"max\": 3 } } }")));
        assertEquals("error: bot_raid/x.json, when.time: expected \"day\", \"night\" or { \"min\": …, \"max\": … } in ticks 0 to 23999, got \"nigth\" (did you mean \"night\"?)",
                only(with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"when\": { \"time\": \"nigth\" } }")));
        assertEquals("error: bot_raid/x.json, when.has.cuont: unknown field (did you mean \"count\"?); the fields here: count, item",
                only(with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"when\": { \"has\": { \"item\": \"clock\", \"cuont\": 2 } } }")));
    }

    @Test
    void anotherModMayBringItsOwn() {
        Conditions.register("othermod:luck", (r, key) -> {
            Range want = r.range(key, 0, 100);
            return want == null ? null : new Condition() {
                @Override public boolean test(Facts f) { return want.has(f.number(key)); }
                @Override public String wanted() { return key + ": " + want; }
                @Override public String now(Facts f) { return Range.number(f.number(key)); }
                @Override public int cost() { return 0; }
            };
        });
        try {
            When w = when("{ \"othermod:luck\": { \"min\": 7 } }");
            assertTrue(w.test(now().number("othermod:luck", 8)));
            assertFalse(w.test(now().number("othermod:luck", 6)));
        } finally {
            Conditions.forget("othermod:luck");
        }
    }
}
