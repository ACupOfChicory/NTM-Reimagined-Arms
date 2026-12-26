package acup.gunfeel.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.ai.pack.PackFixture.Now;
import acup.gunfeel.ai.pack.RaidRules.Asked;
import acup.gunfeel.ai.pack.RaidRules.Room;
import acup.gunfeel.ai.pack.RaidRules.Throw;

// When a raid may come: its conditions, its cooldown, its limits, the server's room and its chance, each alone enough to
// keep it away; what the world remembers of it over a save; and when it is over.
class RaidRulesTest {
    private static final String ANN = "ann", BOB = "bob";
    private static final Room FREE = new Room(48, 24, 0, 0);
    private static final long DAY = When.DAY;

    private static BotPack on(String raid) {
        PackFiles f = PackFixture.examples();
        String text = PackFixture.text("bot_raid", raid).replace("\"enabled\": false", "\"enabled\": true");
        assertTrue(text.contains("\"enabled\": true"));
        PackFixture.put(f, "bot_raid", "example:" + raid, text);
        BotPack p = PackFixture.pack(f);
        assertEquals(List.of(), p.problems);
        return p;
    }

    /** the example of the authors' page, turned on: at night, in steel, once in three days */
    private static final BotPack PACK = on("steel_hunters");
    private static final BotRaid RAID = PACK.raids.get("example:steel_hunters");

    private static Asked asked(String player, @Nullable String out, Now facts, Room room, long clock) {
        return new Asked(player, out, facts, room, clock);
    }

    private static boolean may(RaidBook b, Asked a) {
        boolean may = RaidRules.may(PACK, RAID, b, a, PackFixture.random(1), Throw.DAILY);
        List<When.Line> out = new ArrayList<>();
        assertEquals(may, RaidRules.explain(PACK, RAID, b, a, out), "what is told says the same: " + out);
        assertEquals(may, out.stream().filter(l -> l.depth() == 0).allMatch(When.Line::ok));
        return may;
    }

    private static Now steel() {
        return PackFixture.steelAtNight();
    }

    @Test
    void theExampleComesWhenAllIsRightAndNotWithAnyOneThingWrong() {
        long now = 30 * DAY + 14000;
        assertTrue(may(new RaidBook(), asked(ANN, null, steel(), FREE, now)));
        assertFalse(may(new RaidBook(), asked(ANN, "in creative", steel(), FREE, now)));
        assertFalse(may(new RaidBook(), asked(ANN, null, steel().number("time", 6000), FREE, now)), "by day");
        Now bare = steel();
        bare.is.remove("wears hbm:steel_boots");
        assertFalse(may(new RaidBook(), asked(ANN, null, bare, FREE, now)));
        // four mobs: three zombies and their commander
        assertTrue(may(new RaidBook(), asked(ANN, null, steel(), new Room(48, 24, 44, 0), now)));
        assertFalse(may(new RaidBook(), asked(ANN, null, steel(), new Room(48, 24, 45, 0), now)), "the world is full");
        assertFalse(may(new RaidBook(), asked(ANN, null, steel(), new Room(48, 24, 0, 21), now)), "the player has enough");
        // as shipped it is off
        BotPack off = PackFixture.pack(PackFixture.examples());
        assertFalse(RaidRules.may(off, off.raids.get("example:steel_hunters"), new RaidBook(), asked(ANN, null, steel(), FREE, now), PackFixture.random(1), Throw.DAILY));
    }

    @Test
    void theCooldownIsEachPlayersAndTheLimitTheWorlds() {
        long now = 30 * DAY + 14000;
        RaidBook b = new RaidBook();
        RaidBook.Active a = b.came(b.number(), RAID, ANN, "minecraft:overworld", 5000, now, 4);
        assertFalse(may(b, asked(BOB, null, steel(), FREE, now)), "one of it is on");
        b.ended(a, RaidBook.Over.WON);
        assertTrue(may(b, asked(BOB, null, steel(), FREE, now)));
        assertFalse(may(b, asked(ANN, null, steel(), FREE, now)));
        assertFalse(may(b, asked(ANN, null, steel(), FREE, now + 3 * DAY - 1)));
        assertTrue(may(b, asked(ANN, null, steel(), FREE, now + 3 * DAY)));
        // the clock set back: three days from then, not from days to come
        assertFalse(may(b, asked(ANN, null, steel(), FREE, 0)));
        assertTrue(may(b, asked(ANN, null, steel(), FREE, 3 * DAY)));
    }

    @Test
    void aCooldownOfTheWorldIsForAll() {
        BotPack p = on("fallout_siege");
        BotRaid r = p.raids.get("example:fallout_siege");
        RaidBook b = new RaidBook();
        List<When.Line> out = new ArrayList<>();
        b.ended(b.came(b.number(), r, ANN, "minecraft:overworld", 0, 0, 4), RaidBook.Over.TIME);
        RaidRules.explain(p, r, b, asked(BOB, null, new Now(), FREE, DAY / 2), out);
        assertTrue(out.stream().anyMatch(l -> !l.ok() && l.wanted().startsWith("cooldown: ") && l.wanted().endsWith("the whole world") && l.now().equals("it came 0.50 days ago")),
                out.toString());
    }

    @Test
    void theChanceIsThrownOnceADay() {
        BotPack p = PackFixture.with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"chance\": 0.5, \"cooldown\": { \"days\": 0 } }");
        BotRaid r = p.raids.get("mypack:x");
        RaidBook b = new RaidBook();
        GameRandom rng = PackFixture.random(3);
        int lucky = 0;
        for (int day = 0; day < 400; day++) {
            boolean first = RaidRules.may(p, r, b, asked(ANN, null, new Now(), FREE, day * DAY), rng, Throw.DAILY);
            // looked at every few seconds, the day keeps its throw
            for (int i = 1; i < 5; i++) assertEquals(first, RaidRules.may(p, r, b, asked(ANN, null, new Now(), FREE, day * DAY + i * 100), rng, Throw.DAILY));
            if (first) lucky++;
        }
        assertEquals(200, lucky, 40);
        // at an event it is thrown each time
        int came = 0;
        for (int i = 0; i < 400; i++) if (RaidRules.may(p, r, b, asked(ANN, null, new Now(), FREE, 0), rng, Throw.NOW)) came++;
        assertEquals(200, came, 40);
    }

    @Test
    void whatTheWorldRemembersIsSavedWithIt() {
        RaidBook b = new RaidBook();
        assertTrue(Double.isNaN(b.days(null, ANN, 0)));
        b.ended(b.came(b.number(), RAID, ANN, "minecraft:overworld", 10, DAY, 4), RaidBook.Over.WON);
        b.ended(b.came(b.number(), RAID, ANN, "minecraft:overworld", 20, 2 * DAY, 4), RaidBook.Over.GONE);
        RaidBook.Active on = b.came(b.number(), RAID, BOB, "minecraft:the_nether", 30, 3 * DAY, 4);
        b.fell(on.number, true);
        b.luck("example:fallout_siege", BOB, 3, false);
        b.send(new RaidBook.Due("example:fallout_siege", ANN, 900, 2100, true));
        assertTrue(b.changed());
        assertFalse(b.changed());
        RaidBook c = RaidBook.read(b.write());
        assertEquals(b.write(), c.write());
        String id = RAID.id();
        assertEquals(2, c.count(RaidBook.What.CAME, id, ANN));
        assertEquals(1, c.count(RaidBook.What.WON, id, ANN));
        assertEquals(1, c.count(RaidBook.What.LOST, null, ANN));
        assertEquals(3, c.count(RaidBook.What.CAME, null, null));
        assertEquals(2, c.days(id, ANN, 4 * DAY));
        assertEquals(1, c.days(id, null, 4 * DAY));
        assertEquals(3, c.active(on.number).left());
        assertEquals(3, c.mobs(BOB));
        assertEquals(0, c.mobs(ANN));
        assertEquals(Boolean.FALSE, c.luck("example:fallout_siege", BOB, 3));
        assertNull(c.luck("example:fallout_siege", BOB, 4));
        assertEquals(4, c.number(), "no number is given twice");
        assertEquals(List.of(), c.due(899));
        assertEquals(1, c.due(900).size());
        assertEquals(List.of(), c.due(900));
        // one that found no place is tried again for a minute
        RaidBook.Due d = new RaidBook.Due(id, ANN, 100, 0, true);
        int tries = 0;
        for (RaidBook.Due n = d; n != null; n = n.again(n.at())) tries++;
        assertEquals(1 + RaidBook.Due.TRIES / RaidBook.Due.AGAIN, tries);
        // many things at once send for it once; the next of a chain waits for its player, an event's does not
        for (int i = 0; i < 9; i++) c.send(new RaidBook.Due(id, ANN, 100 + i, 0, true));
        c.send(new RaidBook.Due(id, ANN, 100, 0, false));
        assertEquals(2, c.due(5000).size());
        assertNull(d.away(100));
        assertEquals(new RaidBook.Due(id, ANN, 100 + RaidBook.Due.AGAIN, 0, false), new RaidBook.Due(id, ANN, 100, 0, false).away(100));
        assertEquals(0, RaidBook.read("{ broken").active().size());
    }

    @Test
    void aRaidIsOverWithTheLastOfItOrItsTimeOrItsPlayerGone() {
        RaidBook b = new RaidBook();
        RaidBook.Active a = b.came(b.number(), RAID, ANN, "minecraft:overworld", 1000, 0, 2);
        assertNull(b.over(a, 1100, 60));
        b.fell(a.number, true);
        assertNull(b.over(a, 1200, 60));
        b.fell(a.number, true);
        assertEquals(RaidBook.Over.WON, b.over(a, 1300, Double.NaN));
        a = b.came(b.number(), RAID, ANN, "minecraft:overworld", 1000, 0, 2);
        assertEquals(RaidBook.Over.TIME, b.over(a, 1000 + 20 * 1200, 5));
        // gone for a while and back: it goes on
        assertNull(b.over(a, 2000, 193));
        assertNull(b.over(a, 2500, Double.NaN));
        assertNull(b.over(a, 2550, 192));
        assertNull(b.over(a, 2600, 500));
        assertNull(b.over(a, 2600 + RaidBook.AWAY - 1, 500));
        assertEquals(RaidBook.Over.GONE, b.over(a, 2600 + RaidBook.AWAY, 500));
        // taken away by a command, not beaten
        b.fell(a.number, false);
        b.fell(a.number, false);
        assertEquals(RaidBook.Over.GONE, b.over(a, 2600, 5));
    }

    @Test
    void theGroupsOfOneComingAreRolled() {
        BotPack p = on("fallout_siege");
        BotRaid r = p.raids.get("example:fallout_siege");
        int patrols = 0;
        GameRandom rng = PackFixture.random(5);
        for (int i = 0; i < 1000; i++) {
            List<BotGroup> g = RaidRules.roll(p, r, rng);
            assertEquals(2, g.stream().filter(x -> x.id().equals("example:zombie_guard")).count());
            patrols += g.size() - 2;
        }
        assertEquals(500, patrols, 60);
        // every chance failed: a raid of nobody is none
        BotPack few = PackFixture.with("bot_raid", "x", "{ \"groups\": [ { \"group\": \"example:night_patrol\", \"chance\": 0 } ] }");
        assertEquals(1, RaidRules.roll(few, few.raids.get("mypack:x"), rng).size());
        assertEquals(4, RaidRules.most(PACK, RAID));
        // two guards of 4 to 6 and a patrol of 4: more in all than in the biggest of them
        assertEquals(6, RaidRules.biggest(p, r));
        assertTrue(RaidRules.most(p, r) > 6);
    }

    @Test
    void anotherModMayForbidARaid() {
        RaidEvents no = new RaidEvents() {
            @Override
            public boolean coming(BotRaid raid, Object player, Object level) {
                return !raid.id().equals(RAID.id());
            }
        };
        assertTrue(RaidEvents.mayCome(RAID, ANN, this));
        RaidEvents.LISTENERS.add(no);
        try {
            assertFalse(RaidEvents.mayCome(RAID, ANN, this));
        } finally {
            RaidEvents.LISTENERS.remove(no);
        }
    }
}
