package acup.ntmarms.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import acup.ntmarms.GameRandom;
import acup.ntmarms.ai.pack.PackFixture.Now;

// What an operator is told of an author's files, word for word as 26.2's AiPackCommand, AiPack and AiTakeover told it, and
// the pieces of theirs that are core's now: the book in pieces, the group's mobs, the facts every version answers alike.
class PackWordsTest {
    private static final class Heard implements PackWords.Out {
        final List<String> lines = new ArrayList<>();

        @Override public void say(String line, boolean others) { lines.add((others ? "all: " : "") + line); }
        @Override public void no(String line) { lines.add("no: " + line); }
        @Override public void rule(String line, boolean ok) { lines.add((ok ? "green: " : "red: ") + line); }
        @Override public void problem(PackProblem p) { lines.add("problem: " + PackLoad.line(p)); }
    }

    private static BotPack broken() {
        PackFiles f = PackFixture.examples();
        for (int i = 0; i < 7; i++) PackFixture.put(f, "bot_tier", "mypack:t" + i, i == 3 ? "{ \"nonsense\": 1 }" : "{ \"dangr\": ");
        return PackFixture.pack(f);
    }

    @Test
    void theRecordsAndTheProblems() {
        BotPack p = broken();
        List<String> was = new ArrayList<>();
        was.add(p.counts());
        for (var t : p.tiers.values()) was.add("tier " + t.id() + (t.danger() == 0 ? "" : ", danger " + t.danger()) + (t.mobs().isEmpty() ? "" : ": " + String.join(", ", t.mobs())));
        for (var f : p.factions.values()) was.add("faction " + f.id() + ": " + f.name());
        for (var g : p.groups.values()) {
            List<String> who = new ArrayList<>();
            for (var m : g.members()) who.add(m.count() + " " + m.entity());
            was.add("group " + g.id() + ": " + String.join(", ", who));
        }
        for (var r : p.raids.values()) was.add("raid " + r.id() + (r.enabled() ? "" : " (off)"));
        for (var t : p.takeovers.values()) was.add("takeover " + t.id() + (t.enabled() ? "" : " (off)") + ": " + String.join(", ", t.mobs()) + " into " + t.group());
        Heard h = new Heard();
        assertEquals(p.tiers.size() + p.factions.size() + p.groups.size() + p.raids.size() + p.takeovers.size(), PackWords.records(h, p));
        assertEquals(was, h.lines);

        was.clear();
        h.lines.clear();
        int errors = 0;
        for (PackProblem x : p.problems) {
            if (x.error()) errors++;
            was.add("problem: Arms pack: " + x);
        }
        was.add(p.counts() + "; " + errors + " mistakes, " + (p.problems.size() - errors) + " warnings");
        assertEquals(errors, PackWords.problems(h, p));
        assertEquals(was, h.lines);
        assertTrue(errors > 5, "more than are told at once: " + p.problems);

        for (boolean warnings : new boolean[] {true, false}) {
            List<PackProblem> of = p.problems.stream().filter(x -> warnings || x.error()).toList();
            List<String> chat = new ArrayList<>();
            for (int i = 0; i < Math.min(5, of.size()); i++) chat.add("Arms pack: " + of.get(i));
            if (of.size() > 5) chat.add((of.size() - 5) + " more: /armsai pack check");
            assertEquals(chat, PackLoad.told(p, warnings).stream().map(PackLoad.Line::text).toList());
        }
        assertEquals(List.of(), PackLoad.told(BotPack.EMPTY, true));
        assertEquals("there is no raid a:b (/armsai pack list has them, /armsai pack check what is wrong with the files)", PackWords.none("raid", "a:b"));
    }

    @Test
    void theFilesOfALoadAreReadOnceAtTheFirstNeed() {
        BotPack before = BotPack.current();
        try {
            PackLoad.take(PackFixture.examples(), id -> true);
            assertTrue(PackLoad.fresh());
            BotPack p = PackLoad.current(PackKnown.ALL);
            assertEquals(PackFixture.pack(PackFixture.examples()).counts(), p.counts());
            assertTrue(!PackLoad.fresh() && PackLoad.current(PackKnown.ALL) == p && BotPack.current() == p);
        } finally {
            BotPack.set(before);
        }
    }

    @Test
    void theRaidsAndTheRules() {
        BotPack pack = PackFixture.pack(PackFixture.examples());
        RaidRunnerTest.Fake g = new RaidRunnerTest.Fake(pack, 5);
        RaidRunner<RaidRunnerTest.Player, RaidRunnerTest.Bot> run = new RaidRunner<>(g, g.book);
        RaidRunnerTest.Player ann = new RaidRunnerTest.Player("ann", 1, new double[] {0, 64, 0}, PackFixture.steelAtNight(), new boolean[] {true, false});
        g.in.add(ann);
        g.tick = 1600;
        BotRaid r = pack.raids.get("example:steel_hunters");
        List<When.Line> lines = new ArrayList<>();
        boolean comes = RaidRules.explain(pack, r, g.book, run.asked(ann), lines);
        List<String> was = new ArrayList<>(), on = new ArrayList<>();
        r.on().forEach(t -> on.add(t.toString()));
        was.add(r.id() + " and the ann, looked at " + String.join(", ", on) + ":");
        for (When.Line l : lines)
            was.add((l.ok() ? "green: " : "red: ") + "  ".repeat(l.depth() + 1) + (l.ok() ? "yes  " : "NO   ") + l.wanted() + (l.now().isEmpty() ? "" : "  (now: " + l.now() + ")"));
        was.add(comes ? "it may come" : "it does not come");
        Heard h = new Heard();
        assertEquals(comes ? 1 : 0, PackWords.check(h, run, r, ann));
        assertEquals(was, h.lines);

        h.lines.clear();
        assertEquals(0, PackWords.start(h, run, r, List.of(ann), null, true));
        assertEquals(List.of("no: example:steel_hunters does not come to the ann: /armsai raid check example:steel_hunters the ann"), h.lines);
        BotPack before = BotPack.current();
        BotPack.set(pack);
        try {
            h.lines.clear();
            int n = PackWords.start(h, run, r, List.of(ann), new double[] {30, 64, 0}, false);
            assertEquals(List.of("all: example:steel_hunters comes to the ann: " + n + " mobs"), h.lines);
            assertTrue(n > 0);
            h.lines.clear();
            assertEquals(1, PackWords.raids(h, run));
            assertEquals("on: example:steel_hunters at the ann in minecraft:overworld, " + n + " of " + n + " left, over in "
                    + String.format(java.util.Locale.ROOT, "%.1f", r.end().ticks() / 1200.0) + " min", h.lines.get(0));
            assertEquals("example:steel_hunters (off): came 1, beaten 0", h.lines.get(h.lines.size() - 1));
            h.lines.clear();
            assertEquals(1, PackWords.stop(h, run, r));
            assertEquals(0, PackWords.stop(h, run, null));
            assertEquals(List.of("all: 1 raid is over: the mobs leave as nobody looks", "no: no such raid is on"), h.lines);
        } finally {
            BotPack.set(before);
        }
        h.lines.clear();
        assertEquals(3, PackWords.spawn(h, run, pack.groups.get("example:night_patrol"), List.of("a", "b"), (at, most, why) -> {
            if (at.equals("a")) return 3;
            why.add("a zombie is no mob");
            return 0;
        }));
        assertEquals(List.of("no: a zombie is no mob", "all: 3 of example:night_patrol"), h.lines);
        h.lines.clear();
        PackWords.took(h, 1, List.of("x"), null);
        PackWords.took(h, 2, List.of(), pack.groups.get("example:night_patrol"));
        PackWords.took(h, 0, List.of(), null);
        PackWords.released(h, 2);
        PackWords.released(h, 0);
        assertEquals(List.of("no: x", "all: 1 AI mob", "all: 2 AI mobs of example:night_patrol", "no: none of those is a mob", "all: 2 let go", "no: none of those is an AI mob"), h.lines);
    }

    @Test
    void theTakeoversCount() {
        BotTakeover t = PackFixture.pack(PackFixture.examples()).takeovers.get("example:ntm_fbi_raid");
        Map<String, Map<String, Integer>> told = new TreeMap<>();
        TakeoverCount c = new TakeoverCount();
        for (String why : new String[] {null, "its chance (50%) failed", null, "there was no room: 48 of 48 (aiRaidBots)", "there was no room: 49 of 48 (aiRaidBots)", null}) {
            told.computeIfAbsent(t.id(), k -> new TreeMap<>()).merge(why == null ? "" : why.startsWith("there was no room") ? "there was no room" : why, 1, Integer::sum);
            assertEquals(t.id() + ": " + (why == null ? "taken" : why), c.met(t, why));
            assertEquals(old(told, t), c.told(t));
        }
        assertEquals(3, c.took(t));
        c.clear();
        assertEquals("took 0", c.told(t));
        assertEquals("unknown", BotTakeover.way(null));
        assertEquals("spawn_egg", BotTakeover.way("SPAWN_ITEM_USE"));
        assertEquals("natural", BotTakeover.way("NATURAL"));
        assertEquals("unknown", BotTakeover.way("LOAD"));
    }

    private static String old(Map<String, Map<String, Integer>> told, BotTakeover t) {
        Map<String, Integer> of = told.getOrDefault(t.id(), Map.of());
        int left = 0;
        List<String> why = new ArrayList<>();
        for (var e : of.entrySet()) if (!e.getKey().isEmpty()) {
            left += e.getValue();
            why.add(e.getKey() + ": " + e.getValue());
        }
        return "took " + of.getOrDefault("", 0) + (left == 0 ? "" : ", left " + left + " as they were (" + String.join(", ", why) + ")");
    }

    @Test
    void theExamplesAreWrittenOnceAndAnAuthorsOwnIsLeft(@TempDir Path game) throws IOException {
        Heard h = new Heard();
        Path own = game.resolve("config/ntmarms/pack/data/example/ntmarms/bot_tier/veteran.json");
        Files.createDirectories(own.getParent());
        Files.writeString(own, "mine");
        assertEquals(PackWords.EXAMPLES.size() - 1, PackWords.examples(h, game, "/reload"));
        assertEquals("mine", Files.readString(own));
        assertEquals(0, PackWords.examples(h, game, "/reload"));
        assertEquals("all: 10 example files written to config/ntmarms/pack: change them, set a raid's (a takeover's, the balance's) \"enabled\" to true, then /reload", h.lines.get(0));
        assertEquals(0, PackWords.balance(h, game));
        assertTrue(Files.size(game.resolve("config/ntmarms/balance-list.txt")) > 1000);
        assertEquals("every item of the balance is in config/ntmarms/balance-list.txt, 0 changed by this server's files", h.lines.get(2));
    }

    @Test
    void aGroupIsMadeAsBefore() {
        BotGroup g = PackFixture.pack(PackFixture.examples()).groups.get("example:night_patrol");
        for (int seed = 0; seed < 200; seed++) for (int most : new int[] {1, 3, 48}) {
            List<String> one = new ArrayList<>(), two = new ArrayList<>(), why = new ArrayList<>(), not = new ArrayList<>();
            GameRandom a = PackFixture.random(seed), b = PackFixture.random(seed);
            int[] counts = new int[g.members().size()];
            int all = 0;
            for (int i = 0; i < counts.length; i++) all += counts[i] = g.members().get(i).count().roll(a);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < counts.length; i++) {
                BotGroup.Member member = g.members().get(i);
                for (int k = 0; k < counts[i] && out.size() < most; k++) {
                    BotGroup.Made<String> t = made(a, one, member, Math.max(1, Math.min(all, most)));
                    if (t.bot() != null) out.add(t.bot());
                    else if (!why.contains(member.entity() + " " + t.why())) why.add(member.entity() + " " + t.why());
                }
            }
            assertEquals(out, g.make(b, most, (m, count) -> made(b, two, m, count), not));
            assertEquals(one, two);
            assertEquals(why, not);
        }
    }

    private static BotGroup.Made<String> made(GameRandom rng, List<String> asked, BotGroup.Member m, int count) {
        asked.add(m.entity() + " " + count);
        return rng.nextInt(3) == 0 ? new BotGroup.Made<>(null, "found no free place to stand") : new BotGroup.Made<>(m.entity(), null);
    }

    @Test
    void theBookInPieces() {
        RaidBook book = new RaidBook();
        for (int i = 0; i < 600; i++) book.send(new RaidBook.Due("mypack:raid_" + i, "00000000-0000-0000-0000-000000000000", i, 0, false));
        String all = book.write();
        List<String> pieces = book.pieces();
        assertEquals(all, String.join("", pieces));
        assertEquals((all.length() + 16383) / 16384, pieces.size());
        assertTrue(pieces.size() > 2 && pieces.get(0).length() == 16384);
        assertEquals(all, RaidBook.read(pieces).write());
    }

    @Test
    void theHourAndThePastAreTheSameForEveryVersion() {
        RaidBook book = new RaidBook();
        BotRaid r = PackFixture.pack(PackFixture.examples()).raids.get("example:steel_hunters");
        book.ended(book.came(book.number(), r, "ann", "minecraft:overworld", 0, 3 * When.DAY, 4), RaidBook.Over.TIME);
        book.came(book.number(), r, "bob", "minecraft:overworld", 0, 5 * When.DAY, 4);
        long clock = 21 * When.DAY + 13500;
        Now own = new Now().number("y", 70).so("dimension", "minecraft:overworld").count("has", "minecraft:dirt", 3);
        Facts f = new BookFacts(book, "ann") {
            @Override protected long clock() { return clock; }
            @Override protected double gameNumber(String c) { return own.number(c); }
            @Override protected boolean gameIs(String c, String id) { return own.is(c, id); }
            @Override protected double gameCount(String c, @Nullable String id) { return own.count(c, id); }
            @Override public boolean flag(String c) { return false; }
            @Override public @Nullable String now(String c) { return null; }
            @Override public Object player() { return this; }
            @Override public Object level() { return this; }
        };
        assertEquals(13500, f.number("time"));
        assertEquals(21, f.number("day"));
        assertEquals(5, f.number("moon_phase"));
        assertEquals(70, f.number("y"));
        assertTrue(f.is("raid_active", r.id()) && !f.is("raid_active", "a:b") && f.is("dimension", "minecraft:overworld"));
        assertEquals(1, f.count("raids_came", r.id()));
        assertEquals(1, f.count("raids_lost", null));
        assertEquals(0, f.count("raids_won", null));
        assertEquals(18.5625, f.count("days_since_raid", null));
        assertEquals(3, f.count("has", "minecraft:dirt"));
        assertEquals(List.of("y", "dimension", "has"), own.asked);
    }
}
