package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameRandom;
import acup.ntmarms.ModLog;
import acup.ntmarms.ReaimTimes;
import acup.ntmarms.ai.SpawnPlace;

/**
 * An author's raids on a running server: who is looked at and when (each player once in {@link #LOOK} ticks, and as
 * something happens to one), the mobs brought in, the raids that are on, their ends and what follows. When one may come
 * is RaidRules', what the world remembers is the RaidBook. Nothing here runs while no raid is enabled and none is on.
 * One for each server; its thread only.
 *
 * @param <P> the version's player
 * @param <B> the version's AI mob
 */
public final class RaidRunner<P, B> {
    /** the server keys: the most mobs of an author's groups alive at once, in the world and of one player's raids */
    public static final String WORLD_KEY = "aiRaidBots", PLAYER_KEY = "aiRaidBotsPlayer";
    public static final int WORLD = 48, PLAYER = 24;
    /** ticks between two looks at a player for the raids that come by themselves */
    public static final int LOOK = 100;
    /** mobs of a raid that is over leave where nobody sees them, or this far from everyone; past the near one, blocks, behind a back will do */
    static final double LEAVE_FAR = 96, LEAVE_NEAR = 24;

    /** the game as the raids need it */
    public interface Game<P, B> {
        /** the author's records in force, read first if they are new */
        BotPack pack();

        /** the mob AI is on here */
        boolean on();

        /** the world's game time (stands still with it), and the server's own count of ticks */
        long tick();

        int beat();

        /** the world's clock: a night slept through moves it on */
        long clock();

        /** those in the game now, a list of the caller's own */
        List<P> players();

        /** the one of this id, null: not in the game */
        @Nullable P player(String id);

        String id(P p);

        /** its name for people */
        String name(P p);

        /** its number among the game's entities */
        int number(P p);

        boolean alive(P p);

        GameRandom random(P p);

        /** why no raid comes to this one at all ({@link RaidRules#out}), null: one may */
        @Nullable String out(P p);

        Facts facts(P p);

        /** whether the player is in a structure, whichever */
        boolean structure(Facts facts);

        /** what a raid's "then" does is done to this player */
        Action.Deeds deeds(P p);

        // ---- where the player is

        Object level(P p);

        String dimension(P p);

        /** the level's own */
        GameRandom levelRandom(P p);

        /** whether every chunk this near the place ticks its mobs (RaidPlace.ticks) */
        boolean ticks(P p, double x, double z, double round);

        /** x, y, z of a place to come in at (RaidPlace.find), null: none found */
        double @Nullable [] place(P p, BotRaid.Spawn spawn, double round);

        /** the player's distance from there, blocks */
        double away(P p, double[] at);

        // ---- the mobs

        /** the group made there, of this raid, no more than most of them; why: what went wrong with any */
        List<B> spawn(P p, double[] at, BotGroup g, int raid, int most, List<String> why);

        /** those just come know where to look for the player */
        void hunt(P p, List<B> bots);

        /** the version's mob */
        Object mob(B b);

        /** the raid the mob is of, 0: none */
        int raid(B b);

        /** the living mobs of groups that are of no raid, in every loaded level */
        int loose();

        /** the living AI mobs of the player's level */
        Iterable<B> beside(P p);

        /** all the living AI mobs, of every level */
        List<B> all();

        /** the players of the mob's level but for spectators */
        Iterable<P> watchers(B b);

        /** the distance between them, squared */
        double apart(P p, B b);

        /** whether nothing is between the player's eyes and the mob's; looks: and it is within the player's view */
        boolean sees(P p, B b, boolean looks);

        /** the mob is gone from the world */
        void remove(B b);
    }

    /** what came of a raid brought in: how many mobs, why none; again: it is worth another try soon */
    public record Brought(int bots, @Nullable String why, boolean again) {
    }

    final Game<P, B> game;
    public final RaidBook book;
    /** what each player was in at the last look: the raids' places and quests, by the raid and the event's number in it */
    private final Map<String, Map<String, String>> seen = new HashMap<>();

    public RaidRunner(Game<P, B> game, RaidBook book) {
        this.game = game;
        this.book = book;
    }

    /** the player left the game */
    public void left(String player) {
        seen.remove(player);
    }

    // ------------------------------------------------------------------ when

    /** something happened to this one: the raids that wait for it are sent for, looked at in the server's next tick; is: whether this id is what the event's field says */
    public void happened(P p, String event, BiPredicate<String, String> is) {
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

    private void sendFor(P p, BotRaid r) {
        book.send(new RaidBook.Due(r.id(), game.id(p), game.tick(), 0, true));
    }

    /** the end of a server's tick */
    public void tick() {
        BotPack pack = game.pack();
        long now = game.tick();
        if (game.on()) {
            for (RaidBook.Due d : book.due(now)) due(pack, d, now);
            if (pack.live) for (P p : game.players())
                if ((game.beat() + game.number(p)) % LOOK == 0) look(pack, p);
        }
        if (now % 20 == 0 && !book.active().isEmpty()) watch(pack, now);
        if (now % 20 == 10) leave();
    }

    /** a raid sent for is due */
    private void due(BotPack pack, RaidBook.Due d, long now) {
        BotRaid r = pack.raids.get(d.raid());
        P p = game.player(d.player());
        if (r == null) return;
        if (p == null) {
            RaidBook.Due later = d.away(now);
            if (later != null) book.send(later);
            return;
        }
        boolean again = !game.alive(p);
        if (!again && d.check() && !RaidRules.may(pack, r, book, asked(p), game.random(p), d.till() == 0 ? RaidRules.Throw.NOW : RaidRules.Throw.DONE)) return;
        if (!again) again = bring(p, r, null).again;
        RaidBook.Due next = again ? d.again(now) : null;
        if (next != null) book.send(next);
    }

    /** a player looked at: the raids that come by themselves, and those that wait for a place or a quest of it */
    private void look(BotPack pack, P p) {
        RaidRules.Asked asked = asked(p);
        Map<String, String> was = seen.get(game.id(p)), is = new HashMap<>();
        for (BotRaid r : pack.raids.values()) {
            if (!r.enabled()) continue;
            for (int i = 0; i < r.on().size(); i++) {
                String in = in(asked.facts(), r.on().get(i));
                if (in == null) continue;
                String key = r.id() + " " + i;
                is.put(key, in);
                // (the first look after the player came, or after a new raid was written, tells what is so, not what is new)
                String before = was == null ? null : was.get(key);
                if (before != null && !in.isEmpty() && !in.equals(before)) sendFor(p, r);
            }
        }
        seen.put(game.id(p), is);
        // one a look: the next is looked at anew, with this one's mobs there
        for (BotRaid r : pack.raids.values())
            if (r.enabled() && r.timed() && RaidRules.may(pack, r, book, asked, game.random(p), RaidRules.Throw.DAILY) && bring(p, r, null).bots > 0) return;
    }

    /** what of the event's is so of the player: a new word is news, "" none of it; null: no event that is found out by looking */
    private @Nullable String in(Facts facts, Trigger t) {
        switch (t.event()) {
            case "enter_biome": {
                List<String> ids = t.only().get("biome");
                if (ids == null) return facts.now("biomes");
                for (String id : ids) if (facts.is("biomes", id)) return "in";
                return "";
            }
            case "enter_structure": {
                List<String> ids = t.only().get("structure");
                if (ids == null) return game.structure(facts) ? "in" : "";
                for (String id : ids) if (facts.is("structures", id)) return "in";
                return "";
            }
            case "quest": {
                StringBuilder done = new StringBuilder();
                for (String id : t.only().getOrDefault("quest", List.of())) if (facts.is("quests", id)) done.append(id).append(' ');
                return done.toString();
            }
            default:
                return null;
        }
    }

    /** what the rules ask of the player */
    public RaidRules.Asked asked(P p) {
        return new RaidRules.Asked(game.id(p), game.out(p), game.facts(p), room(game.id(p)), game.clock());
    }

    /** the mobs of groups there are and there may be; player: whose raids are counted apart, null: nobody's */
    public RaidRules.Room room(@Nullable String player) {
        // those of the raids by the book (some of them may be in no loaded chunk), and the loaded ones of groups given by hand
        int world = Math.max(0, Math.round(ReaimTimes.number(WORLD_KEY, WORLD))), one = Math.max(0, Math.round(ReaimTimes.number(PLAYER_KEY, PLAYER)));
        return new RaidRules.Room(world, one, book.mobs(null) + game.loose(), player == null ? 0 : book.mobs(player));
    }

    // ------------------------------------------------------------------ how

    /**
     * The raid comes to the player now, whatever its conditions say: its groups at one place out of everyone's sight (at:
     * there), where the chunks tick, no more mobs than there is room for.
     */
    public Brought bring(P p, BotRaid r, double @Nullable [] at) {
        int room = room(game.id(p)).left();
        if (r.limit().bots() > 0) room = Math.min(room, r.limit().bots());
        if (room == 0) return new Brought(0, "there is no room for more mobs of groups (" + WORLD_KEY + ", " + PLAYER_KEY + ")", true);
        if (!RaidEvents.mayCome(r, p, game.level(p))) return new Brought(0, "another mod forbade it", false);
        double round = SpawnPlace.farthest(Math.min(room, RaidRules.biggest(BotPack.current(), r)));
        if (at != null && !game.ticks(p, at[0], at[2], round))
            return new Brought(0, "the chunks there do not tick, its mobs would stand still: no player is near enough", false);
        double[] place = at != null ? at : game.place(p, r.spawn(), round);
        if (place == null) return new Brought(0, "no place to come in at was found " + Math.round(r.spawn().min()) + " to " + Math.round(r.spawn().max())
                + " blocks off" + (r.spawn().hidden() ? ", out of sight" : ""), true);
        int number = book.number();
        List<B> bots = new ArrayList<>();
        List<String> why = new ArrayList<>();
        for (BotGroup g : RaidRules.roll(BotPack.current(), r, game.levelRandom(p)))
            if (bots.size() < room) bots.addAll(game.spawn(p, place, g, number, room - bots.size(), why));
        for (String w : why) ModLog.LOGGER.warn("raid {}: {}", r.id(), w);
        if (bots.isEmpty()) return new Brought(0, why.isEmpty() ? "its groups came to no mob" : String.join("; ", why), true);
        book.came(number, r, game.id(p), game.dimension(p), game.tick(), game.clock(), bots.size());
        // they came for this player: they know where to look
        game.hunt(p, bots);
        ModLog.LOGGER.info("raid {} came to {}: {} mobs, {} blocks off", r.id(), game.name(p), bots.size(), Math.round(game.away(p, place)));
        List<Object> mobs = new ArrayList<>();
        for (B b : bots) mobs.add(game.mob(b));
        for (RaidEvents e : RaidEvents.LISTENERS) e.came(r, p, mobs);
        follow(p, r.then().start(), r);
        return new Brought(bots.size(), null, false);
    }

    private void follow(P p, List<Action> what, BotRaid of) {
        for (Action a : what) {
            try {
                a.run(game.deeds(p));
            } catch (RuntimeException e) {
                ModLog.LOGGER.error("raid {}: {} failed", of.id(), a.told(), e);
            }
        }
    }

    // ------------------------------------------------------------------ and after

    /** a mob is out of the world for good, or let go: its raid, if it is of one, counts one less */
    public void gone(int raid, boolean killed) {
        if (raid != 0) book.fell(raid, killed);
    }

    /** the raids that are on: which of them are over */
    private void watch(BotPack pack, long now) {
        for (RaidBook.Active a : book.active()) {
            P p = game.player(a.player);
            double near = Double.NaN;
            if (p != null) for (B b : game.beside(p))
                if (game.raid(b) == a.number) {
                    double d = Math.sqrt(game.apart(p, b));
                    if (Double.isNaN(near) || d < near) near = d;
                }
            RaidBook.Over how = book.over(a, now, near);
            if (how != null) end(pack, a, p, how);
        }
    }

    private void end(BotPack pack, RaidBook.Active a, @Nullable P p, RaidBook.Over how) {
        book.ended(a, how);
        ModLog.LOGGER.info("raid {} is over: {}, {} of {} left", a.raid, how, a.left(), a.total);
        for (RaidEvents e : RaidEvents.LISTENERS) e.over(a.raid, p, how);
        if (p == null) return;
        BotRaid r = pack.raids.get(a.raid);
        if (r != null) follow(p, how.won() ? r.then().win() : r.then().lose(), r);
        happened(p, how.won() ? "raid_won" : "raid_lost", (f, id) -> id.equals(a.raid));
    }

    /** the raids on now are over, nobody's victory (raid: those of it alone); how many */
    public int stop(@Nullable String raid) {
        int n = 0;
        for (RaidBook.Active a : book.active()) {
            if (raid != null && !a.raid.equals(raid)) continue;
            end(game.pack(), a, game.player(a.player), RaidBook.Over.GONE);
            n++;
        }
        return n;
    }

    /** the mobs of raids that are over go where nobody sees them go (one its chunk brings back long after, too) */
    private void leave() {
        for (B b : game.all()) {
            int raid = game.raid(b);
            if (raid == 0 || book.active(raid) != null) continue;
            boolean seen = false;
            for (P p : game.watchers(b)) {
                double d = game.apart(p, b);
                if (d < LEAVE_FAR * LEAVE_FAR && game.sees(p, b, d > LEAVE_NEAR * LEAVE_NEAR)) {
                    seen = true;
                    break;
                }
            }
            if (!seen) game.remove(b);
        }
    }
}
