package acup.gunfeel.ai.pack;

import static acup.gunfeel.ai.pack.PackFixture.only;
import static acup.gunfeel.ai.pack.PackFixture.with;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.gunfeel.ai.AiProfile;
import acup.gunfeel.ai.AiSkill;
import acup.gunfeel.ai.pack.BotFaction.Relation;

// A modpack author's files read as tiers, factions, groups and raids: the mod's own examples stand; a mistake is told
// with its file, its place and what was expected, and drops its record alone.
class BotPackTest {
    @Test
    void theExamplesOfTheJarStandAndTheirRaidsAreOff() {
        BotPack p = PackFixture.pack(PackFixture.examples());
        assertEquals(List.of(), p.problems);
        assertEquals("2 tiers, 2 factions, 3 groups, 2 raids (2 off), 1 takeover (1 off)", p.counts());
        for (BotRaid r : p.raids.values()) assertFalse(r.enabled(), r.id());
        assertFalse(p.live || p.takes, "nothing is looked at");
        BotTier v = p.tiers.get("example:veteran");
        assertEquals(3, v.danger());
        assertEquals(AiSkill.VETERAN, v.kit().skill());
        assertEquals(List.of(new BotKit.Weapon("hbm:gun_g3", 3, null), new BotKit.Weapon("hbm:gun_stg77", 1, null)), v.kit().weapons());
        assertArrayEquals(new String[] {"hbm:steel_helmet", "hbm:steel_plate", "hbm:steel_legs", "hbm:steel_boots"}, v.kit().armor());
        assertEquals(5, v.kit().magazines());
        assertEquals(2, v.kit().grenades());
        assertEquals(1.5, v.kit().health());
        assertNull(v.kit().smokes());
        BotRaid s = p.raids.get("example:steel_hunters");
        assertEquals(new BotRaid.Cooldown(3, false), s.cooldown());
        assertEquals(new BotRaid.Spawn(48, 80, true), s.spawn());
        assertEquals(new BotRaid.Limit(1, 0), s.limit());
        assertEquals(20, s.end().minutes());
        assertTrue(s.timed());
        BotRaid f = p.raids.get("example:fallout_siege");
        assertEquals(List.of(new BotRaid.Part("example:zombie_guard", new Range(2, 2), 1), new BotRaid.Part("example:night_patrol", Range.ONE, 0.5)), f.groups());
        assertTrue(f.cooldown().world());
        assertEquals(0.25, f.chance());
    }

    @Test
    void aTierIsTheMembersThenTheGroupsThenTheMobsOwn() {
        PackFiles f = PackFixture.examples();
        PackFixture.put(f, "bot_tier", "mypack:walker", "{ \"mobs\": [\"zombie\"], \"skill\": \"regular\" }");
        PackFixture.put(f, "bot_group", "mypack:loose", "{ \"members\": [ { \"entity\": \"minecraft:zombie\", \"grenades\": 4 } ] }");
        BotPack p = PackFixture.pack(f);
        assertEquals(List.of(), p.problems);
        // the same zombie: a recruit in one group, a veteran in the other, its type's own in a group with no tier and with none
        BotGroup patrol = p.groups.get("example:night_patrol"), guard = p.groups.get("example:zombie_guard"), loose = p.groups.get("mypack:loose");
        assertEquals("example:conscript", p.tier(patrol, patrol.members().get(0), "minecraft:zombie").id());
        assertEquals("example:veteran", p.tier(patrol, patrol.members().get(1), "minecraft:skeleton").id());
        assertEquals("example:veteran", p.tier(guard, guard.members().get(0), "minecraft:zombie").id());
        assertEquals("mypack:walker", p.tier(loose, loose.members().get(0), "minecraft:zombie").id());
        assertEquals("mypack:walker", p.tier(null, null, "minecraft:zombie").id());
        assertNull(p.tier(null, null, "minecraft:husk"));
        // the line's own fields over its tier's
        BotKit k = p.kit(loose, loose.members().get(0), "minecraft:zombie");
        assertEquals(AiSkill.REGULAR, k.skill());
        assertEquals(4, k.grenades());
        assertTrue(patrol.members().get(1).leader());
        assertEquals("Commander", patrol.members().get(1).name());
        assertEquals("mypack:loose", loose.side(), "a group with no faction is a side of its own");
        assertEquals("example:undead", patrol.side());
    }

    @Test
    void sensesGoOverTheSoldiersOwn() {
        BotPack p = with("bot_tier", "owl", "{ \"senses\": { \"view_range\": 64, \"reaction_ticks\": 20, \"search_seconds\": 10 } }");
        AiProfile was = AiProfile.SOLDIER, is = p.tiers.get("mypack:owl").kit().senses().over(was);
        assertEquals(64, is.viewRange());
        assertEquals(20, is.reaction());
        assertEquals(200, is.search());
        assertEquals(was.hold(), is.hold());
        assertEquals(was.fov(), is.fov());
        assertEquals(was, BotKit.Senses.NONE.over(was));
    }

    @Test
    void aMistakeIsToldWithItsPlaceAndDropsItsRecordAlone() {
        BotPack p = with("bot_tier", "x", "{ \"skill\": \"veteren\" }");
        assertEquals("error: bot_tier/x.json, skill: expected one of recruit, regular, veteran, got \"veteren\" (did you mean \"veteran\"?)", only(p));
        assertFalse(p.tiers.containsKey("mypack:x"));
        assertEquals(2, p.tiers.size());

        assertEquals("error: bot_tier/x.json, weapons[1].weight: expected a number 0.00 to 1000000, got -2",
                only(with("bot_tier", "x", "{ \"weapons\": [\"hbm:gun_g3\", { \"item\": \"hbm:gun_g3\", \"weight\": -2 }] }")));
        assertEquals("error: bot_tier/x.json, magazines: expected a whole number of magazines or \"infinite\", got \"many\"",
                only(with("bot_tier", "x", "{ \"magazines\": \"many\" }")));
        assertEquals("error: bot_group/x.json, tier: there is no tier mypack:conscript (or its own file has a mistake)",
                only(with("bot_group", "x", "{ \"tier\": \"conscript\", \"members\": [ { \"entity\": \"zombie\" } ] }")));
        assertEquals("error: bot_group/x.json, members[0].entity: is missing: expected a mob's id, as minecraft:zombie",
                only(with("bot_group", "x", "{ \"members\": [ { \"count\": 2 } ] }")));
        assertEquals("error: bot_group/x.json, members: expected a list of at least one { \"entity\": …, \"count\": … }", only(with("bot_group", "x", "{ }")));
        assertTrue(only(with("bot_tier", "x", "{ \"armor\": \"stel\" }")).startsWith("error: bot_tier/x.json, armor: unknown armour set 'stel'; sets: "));
        assertEquals("error: bot_raid/x.json, groups[0]: there is no group example:night_patrl (did you mean \"example:night_patrol\"?) (or its own file has a mistake)",
                only(with("bot_raid", "x", "{ \"groups\": [\"example:night_patrl\"] }")));
        assertEquals("error: bot_faction/x.json, format: is of a newer version of the mod: this one reads format 1", only(with("bot_faction", "x", "{ \"format\": 2 }")));
        assertEquals("warning: bot_faction/x.json, relations: there is no faction example:undeed (did you mean \"example:undead\"?)",
                only(with("bot_faction", "x", "{ \"relations\": { \"example:undeed\": \"ally\" } }")));
    }

    @Test
    void everyMistakeOfAFileIsToldAtOnce() {
        BotPack p = with("bot_tier", "x", "{ \"skill\": 3, \"grenades\": 1.5, \"role\": \"cook\" }");
        assertEquals(3, p.problems.size(), p.problems.toString());
    }

    @Test
    void aFieldNobodyKnowsIsAWarning() {
        BotPack p = with("bot_raid", "x", "{ \"groups\": [\"example:night_patrol\"], \"coldown\": { \"days\": 2 }, \"_note\": \"mine\" }");
        assertEquals("warning: bot_raid/x.json, coldown: unknown field (did you mean \"cooldown\"?), left out", only(p));
        assertNotNull(p.raids.get("mypack:x"));
    }

    @Test
    void noJsonIsToldWithItsLine() {
        String s = only(with("bot_tier", "x", "{\n  \"danger\": 1\n  \"skill\": \"recruit\"\n}"));
        assertTrue(s.startsWith("error: bot_tier/x.json: is no JSON: ") && s.contains("line 3") && !s.contains("\n"), s);
        assertTrue(only(with("bot_tier", "x", "[]")).startsWith("error: bot_tier/x.json: expected a JSON object"));
    }

    @Test
    void whatTheGameHasNotIsTold() {
        PackKnown known = new PackKnown() {
            @Override public boolean item(String id) { return !id.contains("mithril"); }
            @Override public @Nullable String gun(String id, @Nullable String ammo) { return id.equals("hbm:gun_g3") ? null : "there is no item " + id; }
            @Override public @Nullable String mob(String id) { return id.equals("minecraft:wither_skeleton") ? id + " is taller than 2 blocks" : null; }
            @Override public @Nullable String condition(String name) { return name.equals("quests") ? "needs FTB Quests" : null; }
        };
        PackFiles f = new PackFiles();
        PackFixture.put(f, "bot_tier", "mypack:a", "{ \"weapons\": [\"g3\", \"gun_g3\"] }");
        PackFixture.put(f, "bot_tier", "mypack:b", "{ \"armor\": { \"head\": \"mypack:mithril_helmet\", \"chest\": \"steel\" } }");
        PackFixture.put(f, "bot_group", "mypack:c", "{ \"members\": [ { \"entity\": \"wither_skeleton\" } ] }");
        PackFixture.put(f, "bot_group", "mypack:d", "{ \"members\": [ { \"entity\": \"zombie\" } ] }");
        PackFixture.put(f, "bot_raid", "mypack:e", "{ \"groups\": \"d\", \"when\": { \"quests\": \"12AB\" } }");
        BotPack p = BotPack.read(f, known);
        assertEquals(List.of("error: bot_tier/a.json, weapons[0]: there is no item hbm:g3", "error: bot_tier/b.json, armor: there is no item mypack:mithril_helmet",
                "error: bot_group/c.json, members[0].entity: minecraft:wither_skeleton is taller than 2 blocks", "error: bot_raid/e.json, when.quests: needs FTB Quests"),
                p.problems.stream().map(Object::toString).toList());
    }

    @Test
    void aFileLeftOutByItsOwnConditionsIsNotRead() {
        PackFiles f = PackFixture.examples();
        PackFixture.put(f, "bot_raid", "example:steel_hunters", "{ \"neoforge:conditions\": [ { \"type\": \"neoforge:never\" } ] }");
        PackFixture.put(f, "bot_tier", "mypack:a", "{ \"neoforge:conditions\": [ { \"type\": \"neoforge:always\" } ] }");
        PackFixture.put(f, "bot_tier", "mypack:b", "{ \"neoforge:conditions\": 3 }");
        f.leaveOut(json -> {
            if (!json.get("neoforge:conditions").isJsonArray()) throw new IllegalArgumentException("no list");
            return !json.toString().contains("never");
        });
        BotPack p = PackFixture.pack(f);
        assertEquals("3 tiers, 2 factions, 3 groups, 1 raid (1 off), 1 takeover (1 off)", p.counts());
        assertEquals("error: bot_tier/b.json, neoforge:conditions: no list", only(p));
    }

    @Test
    void theGamesFolderIsReadLastAndAMisplacedFileIsTold(@TempDir Path game) throws IOException {
        Path data = game.resolve(PackFiles.FOLDER).resolve("data");
        write(data.resolve("example/ntmgunfeel/bot_raid/steel_hunters.json"), "{ \"groups\": [\"example:night_patrol\"] }");
        write(data.resolve("mypack/ntmgunfeel/bot_tier/deep/er.json"), "{ }");
        write(data.resolve("mypack/ntmgunfeel/bot_tiers/a.json"), "{ }");
        write(data.resolve("mypack/bot_raid/a.json"), "{ }");
        write(data.resolve("mypack/ntmgunfeel/bot_tier/b.json.txt"), "{ }");
        write(data.resolve("mypack/ntmgunfeel/bot_tier/Big.json"), "{ }");
        PackFiles f = PackFixture.examples();
        f.readFolder(game);
        BotPack p = PackFixture.pack(f);
        assertTrue(p.raids.get("example:steel_hunters").enabled(), "the folder's file takes the place of the jar's");
        assertNotNull(p.tiers.get("mypack:deep/er"));
        List<String> told = p.problems.stream().map(Object::toString).toList();
        assertEquals(4, told.size(), told.toString());
        String at = "warning: config/ntmgunfeel/pack/data/mypack/";
        assertEquals(at + "bot_raid: not read: it belongs in data/mypack/ntmgunfeel/bot_raid", told.get(0));
        assertEquals(at + "ntmgunfeel/bot_tier/Big.json: not read: folders and names take small letters, digits, _ - and . only", told.get(1));
        assertEquals(at + "ntmgunfeel/bot_tier/b.json.txt: not read: its name must end in .json", told.get(2));
        assertEquals(at + "ntmgunfeel/bot_tiers: not read: the folders here are bot_tier, bot_faction, bot_group, bot_raid, bot_takeover, balance (did you mean \"bot_tier\"?)", told.get(3));
    }

    private static void write(Path f, String text) throws IOException {
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    @Test
    void sidesTakeEachOtherTheSameFromEitherEnd() {
        PackFiles f = PackFixture.examples();
        PackFixture.put(f, "bot_faction", "mypack:rangers", "{ \"relations\": { \"players\": \"ally\", \"example:undead\": \"hostile\", \"team:red\": \"neutral\" } }");
        PackFixture.put(f, "bot_faction", "mypack:wild", "{ \"default_relation\": \"hostile\" }");
        PackFixture.put(f, "bot_faction", "mypack:monks", "{ \"relations\": { \"players\": \"neutral\", \"team:red\": \"hostile\", \"wild\": \"ally\" } }");
        BotPack p = PackFixture.pack(f);
        assertEquals(List.of(), p.problems);
        String undead = "example:undead", rangers = "mypack:rangers", wild = "mypack:wild", monks = "mypack:monks", lone = "mypack:lone";
        // named by one of the two is enough
        both(p, Relation.HOSTILE, undead, rangers);
        both(p, Relation.ALLY, undead, undead);
        both(p, Relation.NEUTRAL, undead, monks);
        both(p, Relation.HOSTILE, wild, undead);
        both(p, Relation.ALLY, wild, monks);
        // a group's own side, and one with none
        both(p, Relation.NEUTRAL, lone, undead);
        both(p, Relation.NEUTRAL, null, undead);
        both(p, Relation.HOSTILE, null, wild);
        both(p, Relation.NEUTRAL, null, null);
        // a mob of a team of the game's and no side
        assertEquals(Relation.HOSTILE, p.between(monks, null, null, "red"));
        assertEquals(Relation.HOSTILE, p.between(null, "red", monks, null));
        assertEquals(Relation.NEUTRAL, p.between(rangers, null, null, "red"));
        // players
        assertEquals(Relation.HOSTILE, p.player(undead, null));
        assertEquals(Relation.ALLY, p.player(rangers, "blue"));
        assertEquals(Relation.NEUTRAL, p.player(rangers, "red"));
        assertEquals(Relation.HOSTILE, p.player(lone, null), "a side with no file fights players");
        assertEquals(Relation.HOSTILE, p.player(wild, null));
    }

    private static void both(BotPack p, Relation want, @Nullable String a, @Nullable String b) {
        assertEquals(want, p.between(a, null, b, null), a + " and " + b);
        assertEquals(want, p.between(b, null, a, null), b + " and " + a);
    }

    @Test
    void aWeaponIsDrawnByItsWeight() {
        BotKit k = PackFixture.pack(PackFixture.examples()).tiers.get("example:veteran").kit();
        int g3 = 0;
        acup.gunfeel.GameRandom rng = PackFixture.random(7);
        for (int i = 0; i < 4000; i++) if (k.weapon(rng).item().equals("hbm:gun_g3")) g3++;
        assertEquals(3000, g3, 150);
        assertNull(BotKit.NONE.weapon(rng));
    }
}
