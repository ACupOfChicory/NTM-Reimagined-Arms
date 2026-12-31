package acup.ntmarms.ai.pack;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameRandom;

/**
 * Whether a raid may come to a player now: what the file asks for and what the server allows, the cheap first, one after
 * the other till the first that says no; or, for an author who wonders ({@link #explain}), every one with what is so.
 */
public final class RaidRules {
    /** the most mobs of groups the server lets live at once, in the world and of one player's raids; how many there are */
    public record Room(int world, int player, int inWorld, int ofPlayer) {
        /** how many more may come */
        public int left() {
            return Math.max(0, Math.min(world - inWorld, player - ofPlayer));
        }

        /** how many more of no player's raid may */
        public int inWorldLeft() {
            return Math.max(0, world - inWorld);
        }

        /** {@link #inWorldLeft} in words */
        public String inWorldNow() {
            return inWorld + " of " + world + " (" + RaidRunner.WORLD_KEY + ")";
        }
    }

    /**
     * What the version knows of the player and the hour.
     *
     * @param out   why no raid comes to this player at all (dead, in creative, a peaceful world), null: one may
     * @param clock the world's clock, ticks (days for the cooldown)
     */
    public record Asked(String player, @Nullable String out, Facts facts, Room room, long clock) {
        long day() {
            return Math.floorDiv(clock, When.DAY);
        }
    }

    /** when a raid's chance is thrown: once a day (looked at from time to time), now (something happened), or it was already */
    public enum Throw {
        DAILY, NOW, DONE
    }

    private RaidRules() {
    }

    /** why no raid comes to this player at all, null: one may ({@link Asked#out}) */
    public static @Nullable String out(boolean ai, boolean peaceful, boolean alive, boolean creative, boolean spectator) {
        return !ai ? "the mob AI is off on this server" : peaceful ? "the world is peaceful" : !alive ? "dead" : creative ? "in creative mode" : spectator ? "a spectator" : null;
    }

    /** the most mobs a raid may bring: what its groups may make, its own limit */
    static int most(BotPack pack, BotRaid r) {
        double n = 0;
        for (BotRaid.Part p : r.groups()) {
            BotGroup g = pack.groups.get(p.group());
            if (g != null) n += g.most() * p.times().max();
        }
        int all = (int) Math.min(n, 100000);
        return r.limit().bots() > 0 ? Math.min(all, r.limit().bots()) : all;
    }

    /** mobs there must be room for: all it may bring, or as many as the server ever lets a player have */
    static int wants(BotPack pack, BotRaid r, Room room) {
        return Math.max(1, Math.min(most(pack, r), Math.min(room.world, room.player)));
    }

    /** whether it may come now by all but a place to come in at */
    public static boolean may(BotPack pack, BotRaid r, RaidBook book, Asked a, GameRandom rng, Throw when) {
        if (!r.enabled() || a.out != null || book.count(r.id()) >= r.limit().alive() || !cooled(r, book, a) || a.room.left() < wants(pack, r, a.room)) return false;
        // a day already thrown away: nothing more to ask of it
        boolean timed = when == Throw.DAILY;
        Boolean luck = timed && r.chance() < 1 ? book.luck(r.id(), a.player, a.day()) : null;
        if (Boolean.FALSE.equals(luck) || !r.when().test(a.facts)) return false;
        if (r.chance() >= 1 || when == Throw.DONE || Boolean.TRUE.equals(luck)) return true;
        boolean lucky = rng.nextDouble() < r.chance();
        if (timed) book.luck(r.id(), a.player, a.day(), lucky);
        return lucky;
    }

    private static double since(BotRaid r, RaidBook book, Asked a) {
        return book.days(r.id(), r.cooldown().world() ? null : a.player, a.clock);
    }

    private static boolean cooled(BotRaid r, RaidBook book, Asked a) {
        double days = since(r, book, a);
        return Double.isNaN(days) || days >= r.cooldown().days();
    }

    /** every rule with what is so now, into out; whether it might come (its chance is not thrown for the asking) */
    public static boolean explain(BotPack pack, BotRaid r, RaidBook book, Asked a, List<When.Line> out) {
        boolean ok = line(out, r.enabled(), "enabled: true", String.valueOf(r.enabled()));
        ok &= line(out, a.out == null, "a player a raid may come to", a.out == null ? "yes" : a.out);
        int on = book.count(r.id());
        ok &= line(out, on < r.limit().alive(), "limit: at most " + r.limit().alive() + " of it at once", on + " on now");
        double days = since(r, book, a);
        ok &= line(out, cooled(r, book, a), "cooldown: " + Range.number(r.cooldown().days()) + " days for " + (r.cooldown().world() ? "the whole world" : "each player"),
                Double.isNaN(days) ? "it never came" : "it came " + Range.number(Math.floor(days * 100) / 100) + " days ago");
        int wants = wants(pack, r, a.room);
        ok &= line(out, a.room.left() >= wants, "room for " + wants + " more (the server's most: " + a.room.world + " in the world, " + a.room.player + " a player)",
                a.room.inWorld + " in the world, " + a.room.ofPlayer + " at the player");
        ok &= r.when().explain(a.facts, out);
        if (r.chance() < 1) {
            Boolean luck = r.timed() ? book.luck(r.id(), a.player, a.day()) : null;
            ok &= line(out, !Boolean.FALSE.equals(luck), "chance: " + Range.number(r.chance() * 100) + "%" + (r.timed() ? " a day" : ""),
                    luck == null ? "not thrown yet" : luck ? "it is the day" : "not today");
        }
        return ok;
    }

    private static boolean line(List<When.Line> out, boolean ok, String wanted, String now) {
        out.add(new When.Line(0, ok, wanted, now));
        return ok;
    }

    /** the most mobs any one of its groups may come to (each is put round the place by itself) */
    public static int biggest(BotPack pack, BotRaid r) {
        int most = 1;
        for (BotRaid.Part p : r.groups()) {
            BotGroup g = pack.groups.get(p.group());
            if (g != null) most = Math.max(most, g.most());
        }
        return most;
    }

    /** its groups for one coming: each as many times over as rolled, those whose chance fails left out (all of them: the first comes) */
    public static List<BotGroup> roll(BotPack pack, BotRaid r, GameRandom rng) {
        List<BotGroup> out = new ArrayList<>();
        for (BotRaid.Part p : r.groups()) {
            BotGroup g = pack.groups.get(p.group());
            if (g == null || p.chance() < 1 && rng.nextDouble() >= p.chance()) continue;
            int times = p.times().roll(rng);
            for (int i = 0; i < times; i++) out.add(g);
        }
        if (out.isEmpty()) out.add(pack.groups.get(r.groups().get(0).group()));
        return out;
    }
}
