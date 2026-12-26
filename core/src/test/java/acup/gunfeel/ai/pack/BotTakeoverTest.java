package acup.gunfeel.ai.pack;

import static acup.gunfeel.ai.pack.PackFixture.only;
import static acup.gunfeel.ai.pack.PackFixture.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.pack.BotTakeover.Met;

// Mobs that come by themselves made a group's as they appear: which of them, how they came, the conditions, the chance,
// the room; what is told of one left as it was; the FBI example.
class BotTakeoverTest {
    /** a mob that appeared: its kind, how, what is so of the nearest player (null: none), the room */
    private record Mob(String kind, String spawned, @Nullable Facts facts, int room) implements BotTakeover.Seen {
        @Override
        public boolean is(String k) {
            return k.equals(kind) || k.equals("#minecraft:zombies") && kind.contains("zombie");
        }

        @Override
        public String roomNow() {
            return "48 of 48";
        }
    }

    private static Mob zombie(PackFixture.Now now) {
        return new Mob("minecraft:zombie", "natural", now, 5);
    }

    private static BotPack takeover(String fields) {
        BotPack p = with("bot_takeover", "x", "{ \"group\": \"example:zombie_guard\", " + fields + " }");
        assertEquals(List.of(), p.problems, fields);
        assertTrue(p.takes);
        return p;
    }

    private static @Nullable Met meet(BotPack p, Mob m) {
        return BotTakeover.meet(p, m, PackFixture.random(3));
    }

    @Test
    void theFbiExampleIsOffAndOnceOnTakesTheRaidsAgentsAlone() {
        PackFiles f = PackFixture.examples();
        Mob agent = new Mob("hbm:entity_fbi", "event", null, 5);
        BotPack off = PackFixture.pack(f);
        assertFalse(off.takes);
        assertNull(meet(off, agent));
        PackFixture.put(f, "bot_takeover", "example:ntm_fbi_raid", PackFixture.text("bot_takeover", "ntm_fbi_raid").replace("\"enabled\": false", "\"enabled\": true"));
        BotPack p = PackFixture.pack(f);
        Met met = meet(p, agent);
        assertTrue(met.taken());
        assertTrue(met.by().hunt());
        BotGroup g = p.groups.get(met.by().group());
        assertEquals("example:fbi", g.side());
        // it keeps NTM's gun and armour: the group names none
        BotKit kit = p.kit(g, BotPack.member(g, "hbm:entity_fbi"), "hbm:entity_fbi");
        assertNull(kit.weapons());
        assertNull(kit.armor());
        assertEquals(BotFaction.Relation.HOSTILE, p.player("example:fbi", null));
        assertEquals(BotFaction.Relation.ALLY, p.between("example:fbi", null, "example:fbi", null));
        assertNull(meet(p, zombie(new PackFixture.Now())));
        assertEquals("it appeared by command", meet(p, new Mob("hbm:entity_fbi", "command", null, 5)).why());
    }

    @Test
    void everyRuleLetsAMobInAndKeepsItOut() {
        PackFixture.Now night = new PackFixture.Now().number("time", 14000), day = new PackFixture.Now().number("time", 6000);
        BotPack p = takeover("\"mobs\": [\"husk\", \"#minecraft:zombies\"], \"spawned\": [\"natural\", \"spawner\"], \"when\": { \"time\": \"night\" }");
        assertTrue(meet(p, zombie(night)).taken());
        assertTrue(meet(p, new Mob("minecraft:husk", "spawner", night, 1)).taken());
        assertNull(meet(p, new Mob("minecraft:skeleton", "natural", night, 5)), "nothing is about it");
        assertEquals("it appeared by spawn_egg", meet(p, new Mob("minecraft:zombie", "spawn_egg", night, 5)).why());
        assertEquals("the conditions did not hold", meet(p, zombie(day)).why());
        assertEquals("there was no player in its dimension", meet(p, new Mob("minecraft:zombie", "natural", null, 5)).why());
        assertEquals("there was no room: 48 of 48", meet(p, new Mob("minecraft:zombie", "natural", night, 0)).why());
        // no conditions: no player is needed
        assertTrue(meet(takeover("\"mobs\": \"zombie\""), new Mob("minecraft:zombie", "unknown", null, 1)).taken());
        assertEquals("its chance (0%) failed", meet(takeover("\"mobs\": \"zombie\", \"chance\": 0"), zombie(night)).why());
        BotPack half = takeover("\"mobs\": \"zombie\", \"chance\": 0.25");
        int taken = 0;
        var rng = PackFixture.random(5);
        for (int i = 0; i < 1000; i++) if (BotTakeover.meet(half, zombie(night), rng).taken()) taken++;
        assertEquals(250, taken, 50);
    }

    @Test
    void theFirstWhoseRulesHoldHasIt() {
        PackFiles f = PackFixture.examples();
        PackFixture.put(f, "bot_takeover", "mypack:a", "{ \"mobs\": \"zombie\", \"group\": \"example:zombie_guard\", \"when\": { \"time\": \"night\" } }");
        PackFixture.put(f, "bot_takeover", "mypack:b", "{ \"mobs\": \"zombie\", \"group\": \"example:night_patrol\" }");
        PackFixture.put(f, "bot_takeover", "mypack:c", "{ \"mobs\": \"zombie\", \"group\": \"example:night_patrol\", \"enabled\": false }");
        BotPack p = PackFixture.pack(f);
        assertEquals("mypack:a", meet(p, zombie(new PackFixture.Now().number("time", 14000))).by().id());
        assertEquals("mypack:b", meet(p, zombie(new PackFixture.Now().number("time", 100))).by().id());
    }

    @Test
    void theAuthorIsToldEachRuleAndWhatIsSo() {
        BotPack p = takeover("\"mobs\": \"zombie\", \"spawned\": \"natural\", \"when\": { \"time\": \"night\" }, \"chance\": 0.5");
        List<When.Line> out = new ArrayList<>();
        assertFalse(p.takeovers.get("mypack:x").explain(new Mob("minecraft:zombie", "natural", new PackFixture.Now().number("time", 6000), 0), out));
        assertEquals(List.of(new When.Line(0, true, "enabled: true", "true"), new When.Line(0, true, "mobs: minecraft:zombie", "minecraft:zombie"),
                new When.Line(0, true, "spawned: natural", "natural"), new When.Line(0, false, "room for one more mob of a group", "48 of 48"),
                new When.Line(0, false, "time: night", "6000 (day)"), new When.Line(0, true, "chance: 50%", "thrown once, as the mob appears")), out);
        out.clear();
        assertTrue(p.takeovers.get("mypack:x").explain(zombie(new PackFixture.Now().number("time", 14000)), out));
    }

    @Test
    void aMistakeIsToldWithItsPlace() {
        assertEquals("error: bot_takeover/x.json, group: is missing: expected a group's id", only(with("bot_takeover", "x", "{ \"mobs\": \"zombie\" }")));
        assertEquals("error: bot_takeover/x.json, group: there is no group mypack:guard (or its own file has a mistake)",
                only(with("bot_takeover", "x", "{ \"mobs\": \"zombie\", \"group\": \"guard\" }")));
        assertEquals("error: bot_takeover/x.json, mobs: expected a mob's id, a tag of mobs or a list of them", only(with("bot_takeover", "x", "{ \"group\": \"example:zombie_guard\" }")));
        String way = only(with("bot_takeover", "x", "{ \"mobs\": \"zombie\", \"group\": \"example:zombie_guard\", \"spawned\": \"naturel\" }"));
        assertTrue(way.startsWith("error: bot_takeover/x.json, spawned: expected one of natural, ") && way.endsWith("got \"naturel\" (did you mean \"natural\"?)"), way);
    }
}
