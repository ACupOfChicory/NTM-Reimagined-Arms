package acup.ntmarms.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.BiPredicate;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.GameRandom;
import acup.ntmarms.ai.SpawnPlace;
import acup.ntmarms.ai.pack.PackFixture.Now;

// The raids of a server against the code they were taken out of (26.2's AiRaids, kept here as Old): the same worlds, the
// same players and mobs, days of them, and the same is asked, made and remembered.
class RaidRunnerTest {
    /** the raids of the world: one of each way of coming, and one after another */
    private static BotPack pack() {
        PackFiles f = PackFixture.examples();
        raid(f, "timed", "\"when\": { \"time\": \"night\" }, \"chance\": 0.5, \"cooldown\": { \"days\": 1 }, \"then\": { \"start\": [{ \"command\": \"say it came\" }],"
                + " \"win\": [{ \"raid\": \"mypack:next\", \"after_seconds\": 30 }], \"lose\": [{ \"command\": \"say lost\" }] }");
        raid(f, "next", "\"on\": [\"command\"], \"end\": { \"after_minutes\": 2, \"distance\": 60 }");
        raid(f, "craft", "\"on\": [{ \"event\": \"craft\", \"item\": \"hbm:gun_g3\" }], \"chance\": 0.7, \"limit\": { \"alive\": 2, \"bots\": 3 }, \"cooldown\": { \"days\": 0 }");
        raid(f, "biome", "\"on\": [\"enter_biome\", { \"event\": \"enter_structure\", \"structure\": \"minecraft:village\" }], \"spawn\": { \"hidden\": false }, \"cooldown\": { \"days\": 0.5 }, \"end\": { \"after_minutes\": 3 }");
        raid(f, "won", "\"on\": [{ \"event\": \"raid_won\", \"raid\": \"mypack:craft\" }, \"raid_lost\", \"enter_structure\"], \"cooldown\": { \"days\": 0 }, \"end\": { \"after_minutes\": 1 }");
        BotPack p = PackFixture.pack(f);
        assertEquals(List.of(), p.problems);
        return p;
    }

    private static void raid(PackFiles f, String name, String fields) {
        PackFixture.put(f, "bot_raid", "mypack:" + name, "{ \"enabled\": true, \"groups\": [\"example:night_patrol\"], " + fields + " }");
    }

    record Player(String id, int number, double[] at, Now facts, boolean[] is) {
    }

    record Bot(int number, int raid, boolean group, double[] at) {
        @Override
        public String toString() {
            return number + " of " + raid + " at " + at[0] + " " + at[2];
        }
    }

    /** a made-up server; every call that changes anything, or throws a die, is written down */
    static final class Fake implements RaidRunner.Game<Player, Bot> {
        final List<String> log = new ArrayList<>();
        final List<Player> in = new ArrayList<>();
        final List<Bot> bots = new ArrayList<>();
        final BotPack pack;
        final GameRandom rng, world;
        long tick;
        int number;

        Fake(BotPack pack, long seed) {
            this.pack = pack;
            rng = PackFixture.random(seed);
            world = PackFixture.random(seed + 1);
        }

        private static double far(double[] a, double[] b) {
            double x = a[0] - b[0], z = a[2] - b[2];
            return x * x + z * z;
        }

        @Override public BotPack pack() { return pack; }
        @Override public boolean on() { return tick % 5000 < 4900; }
        @Override public long tick() { return tick; }
        @Override public int beat() { return (int) tick + 7; }
        @Override public long clock() { return tick * 9; }
        @Override public List<Player> players() { return new ArrayList<>(in); }
        @Override public @Nullable Player player(String id) { for (Player p : in) if (p.id.equals(id)) return p; return null; }
        @Override public String id(Player p) { return p.id; }
        @Override public String name(Player p) { return "the " + p.id; }
        @Override public int number(Player p) { return p.number; }
        @Override public boolean alive(Player p) { return p.is[0]; }
        @Override public GameRandom random(Player p) { return rng; }
        @Override public @Nullable String out(Player p) { return RaidRules.out(on(), false, p.is[0], p.is[1], false); }
        @Override public Facts facts(Player p) { return p.facts.number("time", clock() % When.DAY); }
        @Override public boolean structure(Facts facts) { return facts.is("structures", "any"); }
        @Override public Object level(Player p) { return this; }
        @Override public String dimension(Player p) { return "minecraft:overworld"; }
        @Override public GameRandom levelRandom(Player p) { return world; }
        @Override public boolean ticks(Player p, double x, double z, double round) { return Math.abs(x) + round < 500; }
        @Override public double away(Player p, double[] at) { return Math.sqrt(far(p.at, at)); }
        @Override public Object mob(Bot b) { return b; }
        @Override public int raid(Bot b) { return b.raid; }
        @Override public int loose() { int n = 0; for (Bot b : bots) if (b.group && b.raid == 0) n++; return n; }
        @Override public Iterable<Bot> beside(Player p) { return bots; }
        @Override public List<Bot> all() { return new ArrayList<>(bots); }
        @Override public Iterable<Player> watchers(Bot b) { return in; }
        @Override public double apart(Player p, Bot b) { return far(p.at, b.at); }
        @Override public boolean sees(Player p, Bot b, boolean looks) { log.add("sees " + p.id + b.number + looks); return ((tick / 20 + b.number) & (looks ? 3 : 1)) == 0; }

        @Override
        public Action.Deeds deeds(Player p) {
            return new Action.Deeds() {
                @Override public void command(String line) { log.add(tick + " " + p.id + " runs " + line); if (p.number == 2) throw new IllegalStateException("a command that fails"); }
                @Override public void function(String id) { }
                @Override public void message(com.google.gson.JsonElement text) { }
                @Override public void loot(String table) { }
                @Override public void tag(String name, boolean on) { }
                @Override public void raid(String id, long ticks, boolean check) { book.send(new RaidBook.Due(id, p.id, tick + Math.max(1, ticks), 0, check)); }
                @Override public Object player() { return p; }
                @Override public Object level() { return Fake.this; }
            };
        }

        RaidBook book = new RaidBook();

        @Override
        public double @Nullable [] place(Player p, BotRaid.Spawn spawn, double round) {
            log.add(tick + " a place for " + p.id + " " + spawn + " " + round);
            return world.nextInt(4) == 0 ? null : new double[] {p.at[0] + spawn.min(), 64, p.at[2]};
        }

        @Override
        public List<Bot> spawn(Player p, double[] at, BotGroup g, int raid, int most, List<String> why) {
            List<Bot> out = g.make(world, most, (m, count) -> {
                if (world.nextInt(5) == 0) return new BotGroup.Made<>(null, "found no free place to stand");
                return new BotGroup.Made<>(new Bot(++number, raid, true, new double[] {at[0] + number % 5, 64, at[2] + count}), null);
            }, why);
            bots.addAll(out);
            log.add(tick + " " + g.id() + " for raid " + raid + ": " + out.size() + " of " + most + " " + why);
            return out;
        }

        @Override public void hunt(Player p, List<Bot> b) { log.add(tick + " " + b.size() + " hunt " + p.id); }
        @Override public void remove(Bot b) { log.add(tick + " " + b.number + " leaves"); bots.remove(b); }
    }

    interface Raids {
        void tick();

        void happened(Player p, String event, BiPredicate<String, String> is);

        void left(String player);

        void gone(int raid, boolean killed);

        int stop(@Nullable String raid);

        String bring(Player p, BotRaid r, double @Nullable [] at);
    }

    /** the same story told to either: players come, walk, die and go, make things and kill */
    private static void story(Fake g, Raids r, long seed) {
        Random s = new Random(seed);
        Map<String, Player> all = new TreeMap<>();
        for (int i = 0; i < 4; i++)
            all.put("p" + i, new Player("p" + i, i, new double[] {i * 40, 64, 0}, new Now().so("biomes", "minecraft:plains"), new boolean[] {true, false}));
        for (; g.tick < 16000; g.tick++) {
            Player p = all.get("p" + s.nextInt(4));
            switch (s.nextInt(60)) {
                case 0 -> { if (!g.in.contains(p)) g.in.add(p); }
                case 1 -> { if (s.nextInt(6) == 0 && g.in.remove(p)) r.left(p.id); }
                case 2 -> p.is[0] = s.nextInt(4) != 0;
                case 3 -> p.is[1] = s.nextInt(6) == 0;
                case 4, 5, 6 -> { p.at[0] = s.nextInt(700) - 350; p.at[2] = s.nextInt(200); }
                case 7 -> { if (g.in.contains(p)) r.happened(p, "craft", (f, id) -> f.equals("item") && id.equals(s.nextBoolean() ? "hbm:gun_g3" : "minecraft:dirt")); }
                case 8 -> { if (s.nextBoolean()) p.facts.is.add("structures any"); else p.facts.is.remove("structures any"); }
                case 9 -> { if (s.nextBoolean()) p.facts.is.add("structures minecraft:village"); else p.facts.is.remove("structures minecraft:village"); }
                case 10, 11, 12, 13 -> {
                    if (!g.bots.isEmpty()) {
                        Bot b = g.bots.remove(s.nextInt(g.bots.size()));
                        if (b.raid != 0) r.gone(b.raid, s.nextInt(5) != 0);
                    }
                }
                case 14 -> { if (s.nextInt(10) == 0) g.log.add("stopped " + r.stop(s.nextBoolean() ? null : "mypack:timed")); }
                case 15 -> {
                    if (g.in.contains(p) && s.nextInt(4) == 0)
                        g.log.add(r.bring(p, g.pack.raids.get("mypack:next"), s.nextBoolean() ? null : new double[] {s.nextInt(1200) - 600, 64, 3}));
                }
                case 16 -> { if (s.nextInt(5) == 0) g.bots.add(new Bot(++g.number, 0, true, new double[] {0, 64, 0})); }
                default -> { }
            }
            r.tick();
            if (g.tick % 500 == 0) g.log.add(g.book.changed() + " " + g.book.write());
        }
    }

    @Test
    void theRaidsGoAsTheyDid() {
        BotPack pack = pack();
        BotPack before = BotPack.current();
        BotPack.set(pack);
        try {
            int came = 0, won = 0, lost = 0, none = 0, forbidden = 0;
            RaidEvents nay = new RaidEvents() {
                @Override
                public boolean coming(BotRaid raid, Object player, Object level) {
                    return ((Fake) level).tick % 11 != 0;
                }

                @Override
                public void came(BotRaid raid, Object player, List<?> mobs) {
                    ((Player) player).facts.asked.add("came " + raid.id() + " " + mobs);
                }
            };
            RaidEvents.LISTENERS.add(nay);
            try {
                for (long seed = 0; seed < 12; seed++) {
                    Fake a = new Fake(pack, seed), b = new Fake(pack, seed);
                    story(a, new Old(a), seed);
                    RaidRunner<Player, Bot> run = new RaidRunner<>(b, b.book);
                    story(b, new Raids() {
                        @Override public void tick() { run.tick(); }
                        @Override public void happened(Player p, String event, BiPredicate<String, String> is) { run.happened(p, event, is); }
                        @Override public void left(String player) { run.left(player); }
                        @Override public void gone(int raid, boolean killed) { run.gone(raid, killed); }
                        @Override public int stop(@Nullable String raid) { return run.stop(raid); }
                        @Override public String bring(Player p, BotRaid r, double @Nullable [] at) { return run.bring(p, r, at).toString(); }
                    }, seed);
                    assertEquals(a.log, b.log);
                    for (int i = 0; i < a.in.size(); i++) assertEquals(a.in.get(i).facts.asked, b.in.get(i).facts.asked);
                    came += b.book.count(RaidBook.What.CAME, null, null);
                    won += b.book.count(RaidBook.What.WON, null, null);
                    lost += b.book.count(RaidBook.What.LOST, null, null);
                    for (String l : b.log) {
                        if (l.contains("no place to come in at")) none++;
                        if (l.contains("another mod forbade it")) forbidden++;
                    }
                }
            } finally {
                RaidEvents.LISTENERS.remove(nay);
            }
            assertTrue(came > 100 && won > 20 && lost > 20 && none > 0 && forbidden > 0, "there was something to compare: " + came + " " + won + " " + lost + " " + none + " " + forbidden);
        } finally {
            BotPack.set(before);
        }
    }

    // ------------------------------------------------------------------ 26.2's AiRaids as it was, on the same made-up server

    private static final class Old implements Raids {
        private static final int LOOK = 100, WORLD = 48, PLAYER = 24;
        private static final double LEAVE_FAR = 96, LEAVE_NEAR = 24;
        private final Map<String, Map<String, String>> seen = new HashMap<>();
        private final Fake s;
        private final RaidBook book;

        Old(Fake s) {
            this.s = s;
            this.book = s.book;
        }

        @Override
        public void left(String player) {
            seen.remove(player);
        }

        @Override
        public void happened(Player p, String event, BiPredicate<String, String> is) {
            if (!BotPack.current().live) return;
            Trigger.Happening h = new Trigger.Happening() {
                @Override
                public String event() {
                    return event;
                }

                @Override
                public boolean is(String field, String id) {
                    return is.test(field, id);
                }
            };
            for (BotRaid r : BotPack.current().raids.values()) if (r.enabled() && r.at(h)) sendFor(p, r);
        }

        private void sendFor(Player p, BotRaid r) {
            book.send(new RaidBook.Due(r.id(), p.id, s.tick, 0, true));
        }

        @Override
        public void tick() {
            BotPack pack = s.pack;
            long now = s.tick;
            if (s.on()) {
                for (RaidBook.Due d : book.due(now)) due(pack, d, now);
                if (pack.live) for (Player p : List.copyOf(s.in))
                    if ((s.beat() + p.number) % LOOK == 0) look(pack, p);
            }
            if (now % 20 == 0 && !book.active().isEmpty()) watch(pack, now);
            if (now % 20 == 10) leave();
        }

        private void due(BotPack pack, RaidBook.Due d, long now) {
            BotRaid r = pack.raids.get(d.raid());
            Player p = s.player(d.player());
            if (r == null) return;
            if (p == null) {
                RaidBook.Due later = d.away(now);
                if (later != null) book.send(later);
                return;
            }
            boolean again = !p.is[0];
            if (!again && d.check() && !RaidRules.may(pack, r, book, asked(p), s.rng, d.till() == 0 ? RaidRules.Throw.NOW : RaidRules.Throw.DONE)) return;
            if (!again) again = bringIn(p, r, null).again();
            RaidBook.Due next = again ? d.again(now) : null;
            if (next != null) book.send(next);
        }

        private void look(BotPack pack, Player p) {
            RaidRules.Asked asked = asked(p);
            Facts facts = asked.facts();
            Map<String, String> was = seen.get(p.id), is = new HashMap<>();
            for (BotRaid r : pack.raids.values()) {
                if (!r.enabled()) continue;
                for (int i = 0; i < r.on().size(); i++) {
                    String in = in(facts, r.on().get(i));
                    if (in == null) continue;
                    String key = r.id() + " " + i;
                    is.put(key, in);
                    String before = was == null ? null : was.get(key);
                    if (before != null && !in.isEmpty() && !in.equals(before)) sendFor(p, r);
                }
            }
            seen.put(p.id, is);
            for (BotRaid r : pack.raids.values())
                if (r.enabled() && r.timed() && RaidRules.may(pack, r, book, asked, s.rng, RaidRules.Throw.DAILY) && bringIn(p, r, null).bots() > 0) return;
        }

        private static @Nullable String in(Facts facts, Trigger t) {
            switch (t.event()) {
                case "enter_biome" -> {
                    List<String> ids = t.only().get("biome");
                    if (ids == null) return facts.now("biomes");
                    for (String id : ids) if (facts.is("biomes", id)) return "in";
                    return "";
                }
                case "enter_structure" -> {
                    List<String> ids = t.only().get("structure");
                    if (ids == null) return facts.is("structures", "any") ? "in" : "";
                    for (String id : ids) if (facts.is("structures", id)) return "in";
                    return "";
                }
                case "quest" -> {
                    StringBuilder done = new StringBuilder();
                    for (String id : t.only().getOrDefault("quest", List.of())) if (facts.is("quests", id)) done.append(id).append(' ');
                    return done.toString();
                }
                default -> {
                    return null;
                }
            }
        }

        private RaidRules.Asked asked(Player p) {
            String out = !s.on() ? "the mob AI is off on this server" : !p.is[0] ? "dead" : p.is[1] ? "in creative mode" : null;
            return new RaidRules.Asked(p.id, out, s.facts(p), room(p.id), s.clock());
        }

        private RaidRules.Room room(@Nullable String player) {
            int loose = 0;
            for (Bot b : s.bots) if (b.group && b.raid == 0) loose++;
            return new RaidRules.Room(WORLD, PLAYER, book.mobs(null) + loose, player == null ? 0 : book.mobs(player));
        }

        @Override
        public String bring(Player p, BotRaid r, double @Nullable [] at) {
            return bringIn(p, r, at).toString();
        }

        private RaidRunner.Brought bringIn(Player p, BotRaid r, double @Nullable [] at) {
            int room = room(p.id).left();
            if (r.limit().bots() > 0) room = Math.min(room, r.limit().bots());
            if (room == 0) return new RaidRunner.Brought(0, "there is no room for more mobs of groups (aiRaidBots, aiRaidBotsPlayer)", true);
            if (!RaidEvents.mayCome(r, p, s)) return new RaidRunner.Brought(0, "another mod forbade it", false);
            double round = SpawnPlace.farthest(Math.min(room, RaidRules.biggest(BotPack.current(), r)));
            if (at != null && !s.ticks(p, at[0], at[2], round))
                return new RaidRunner.Brought(0, "the chunks there do not tick, its mobs would stand still: no player is near enough", false);
            double[] place = at != null ? at : s.place(p, r.spawn(), round);
            if (place == null) return new RaidRunner.Brought(0, "no place to come in at was found " + Math.round(r.spawn().min()) + " to " + Math.round(r.spawn().max())
                    + " blocks off" + (r.spawn().hidden() ? ", out of sight" : ""), true);
            int number = book.number();
            List<Bot> bots = new ArrayList<>();
            List<String> why = new ArrayList<>();
            for (BotGroup g : RaidRules.roll(BotPack.current(), r, s.world))
                if (bots.size() < room) bots.addAll(s.spawn(p, place, g, number, room - bots.size(), why));
            if (bots.isEmpty()) return new RaidRunner.Brought(0, why.isEmpty() ? "its groups came to no mob" : String.join("; ", why), true);
            book.came(number, r, p.id, "minecraft:overworld", s.tick, s.clock(), bots.size());
            s.hunt(p, bots);
            for (RaidEvents e : RaidEvents.LISTENERS) e.came(r, p, bots);
            follow(p, r.then().start());
            return new RaidRunner.Brought(bots.size(), null, false);
        }

        private void follow(Player p, List<Action> what) {
            for (Action a : what) {
                try {
                    a.run(s.deeds(p));
                } catch (RuntimeException e) {
                    // told in the log
                }
            }
        }

        @Override
        public void gone(int raid, boolean killed) {
            book.fell(raid, killed);
        }

        private void watch(BotPack pack, long now) {
            for (RaidBook.Active a : book.active()) {
                Player p = s.player(a.player);
                double near = Double.NaN;
                if (p != null) for (Bot b : s.bots)
                    if (b.raid == a.number) {
                        double d = Math.sqrt(s.apart(p, b));
                        if (Double.isNaN(near) || d < near) near = d;
                    }
                RaidBook.Over how = book.over(a, now, near);
                if (how != null) end(pack, a, p, how);
            }
        }

        private void end(BotPack pack, RaidBook.Active a, @Nullable Player p, RaidBook.Over how) {
            book.ended(a, how);
            for (RaidEvents e : RaidEvents.LISTENERS) e.over(a.raid, p, how);
            if (p == null) return;
            BotRaid r = pack.raids.get(a.raid);
            if (r != null) follow(p, how.won() ? r.then().win() : r.then().lose());
            happened(p, how.won() ? "raid_won" : "raid_lost", (f, id) -> id.equals(a.raid));
        }

        @Override
        public int stop(@Nullable String raid) {
            int n = 0;
            for (RaidBook.Active a : book.active()) {
                if (raid != null && !a.raid.equals(raid)) continue;
                end(s.pack, a, s.player(a.player), RaidBook.Over.GONE);
                n++;
            }
            return n;
        }

        private void leave() {
            for (Bot b : new ArrayList<>(s.bots)) {
                if (b.raid == 0 || book.active(b.raid) != null) continue;
                boolean seen = false;
                for (Iterator<Player> it = s.in.iterator(); it.hasNext() && !seen;) {
                    Player p = it.next();
                    double d = s.apart(p, b);
                    seen = d < LEAVE_FAR * LEAVE_FAR && s.sees(p, b, d > LEAVE_NEAR * LEAVE_NEAR);
                }
                if (!seen) s.remove(b);
            }
        }
    }
}
