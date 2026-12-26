package acup.gunfeel.ai.pack;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;

/**
 * bot_raid: which groups come to a player, when, how often, where, when it is over and what follows. What has it looked at
 * are its events ({@link Trigger}); the conditions ({@link When}) are what is so then; the cooldown, the limit and the
 * chance are kept apart from them, for they are remembered.
 *
 * @param chance looked at from time to time, rolled once a game day while the conditions hold; at an event, each time
 */
public record BotRaid(String id, boolean enabled, List<Part> groups, List<Trigger> on, When when, double chance, Cooldown cooldown, Spawn spawn, Limit limit,
        End end, Action.Then then) {
    /** a group, how many times over, and the chance that it comes along */
    public record Part(String group, Range times, double chance) {
    }

    /** days of the game's between two of it, for each player or for the whole world */
    public record Cooldown(double days, boolean world) {
        static final Cooldown DEFAULT = new Cooldown(1, false);

        long ticks() {
            return Math.round(days * When.DAY);
        }
    }

    /** where it comes in: this far from the player, out of everyone's sight */
    public record Spawn(double min, double max, boolean hidden) {
        static final Spawn DEFAULT = new Spawn(48, 80, true);
    }

    /** at most so many of this raid at once in the world, so many mobs in one of it (0: as many as its groups make) */
    public record Limit(int alive, int bots) {
        static final Limit DEFAULT = new Limit(1, 0);
    }

    /** it is over so many minutes after it came, or with the player this far from every one of it */
    public record End(double minutes, double distance) {
        static final End DEFAULT = new End(20, 192);

        long ticks() {
            return Math.round(minutes * 1200);
        }
    }

    static BotRaid read(String id, PackReader r, PackKnown known) {
        String ns = BotPack.namespace(id);
        boolean enabled = r.flag("enabled", true);
        List<Part> groups = r.list("groups", (at, e) -> part(r, at, e, ns));
        if (groups == null || groups.isEmpty() && !r.sink.failed) r.error("groups", "expected a list of at least one { \"group\": … }");
        List<Trigger> on = Trigger.read(r, "on", known);
        PackReader w = r.object("when", "{ \"time\": \"night\", … }");
        When when = w == null ? When.ALWAYS : When.read(w, known);
        Double chance = r.number("chance", 0, 1);
        Cooldown cooldown = Cooldown.DEFAULT;
        PackReader c = r.object("cooldown", "{ \"days\": 3, \"per\": \"player\" }");
        if (c != null) {
            Double days = c.number("days", 0, 100000);
            if (days == null) c.error("days", "expected the game's days between two raids, as 3");
            Boolean world = c.word("per", List.of("player", "world"), s -> s.equals("world") ? Boolean.TRUE : s.equals("player") ? Boolean.FALSE : null);
            c.done(false);
            cooldown = new Cooldown(days == null ? 1 : days, world != null && world);
        }
        Spawn spawn = Spawn.DEFAULT;
        PackReader s = r.object("spawn", "{ \"distance\": { \"min\": 48, \"max\": 80 }, \"hidden\": true }");
        if (s != null) {
            Range d = s.range("distance", 8, 160);
            double min = d == null ? spawn.min : d.min() == Double.NEGATIVE_INFINITY ? Math.min(spawn.min, d.max()) : d.min();
            double max = d == null ? spawn.max : d.max() == Double.POSITIVE_INFINITY ? Math.max(spawn.max, d.min()) : d.max();
            spawn = new Spawn(min, max, s.flag("hidden", true));
            s.done(false);
        }
        Limit limit = Limit.DEFAULT;
        PackReader l = r.object("limit", "{ \"alive\": 1, \"bots\": 24 }");
        if (l != null) {
            Integer alive = l.whole("alive", 1, 100), bots = l.whole("bots", 1, 200);
            l.done(false);
            limit = new Limit(alive == null ? 1 : alive, bots == null ? 0 : bots);
        }
        End end = End.DEFAULT;
        PackReader x = r.object("end", "{ \"after_minutes\": 20 }");
        if (x != null) {
            Double minutes = x.number("after_minutes", 0.1, 10000), away = x.number("distance", 32, 1000);
            x.done(false);
            end = new End(minutes == null ? end.minutes : minutes, away == null ? end.distance : away);
        }
        Action.Then then = Action.Then.read(r, "then", known);
        r.done(false);
        return new BotRaid(id, enabled, groups == null ? List.of() : List.copyOf(groups), on, when, chance == null ? 1 : chance, cooldown, spawn, limit, end, then);
    }

    /** whether what happened has it looked at */
    public boolean at(Trigger.Happening h) {
        for (Trigger t : on) if (t.is(h)) return true;
        return false;
    }

    /** whether it is looked at from time to time */
    public boolean timed() {
        for (Trigger t : on) if (t.event().equals(Trigger.INTERVAL)) return true;
        return false;
    }

    private static @Nullable Part part(PackReader r, String at, JsonElement e, String ns) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String g = PackReader.id(r.sink, at, e.getAsString(), "a group", ns);
            return g == null ? null : new Part(g, Range.ONE, 1);
        }
        if (!e.isJsonObject()) {
            r.sink.error(at, "expected { \"group\": … }, got " + PackReader.shown(e));
            return null;
        }
        PackReader p = new PackReader(r.sink, at, e.getAsJsonObject());
        String g = p.required("group", "a group's id") == null ? null : p.id("group", "a group", ns);
        Range times = p.range("times", 0, 32);
        Double chance = p.number("chance", 0, 1);
        p.done(false);
        return g == null ? null : new Part(g, times == null ? Range.ONE : new Range(Math.max(0, times.min()), Math.min(32, times.max())), chance == null ? 1 : chance);
    }
}
