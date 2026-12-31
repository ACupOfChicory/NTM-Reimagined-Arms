package acup.ntmarms.ai.pack;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameRandom;

/**
 * bot_takeover: a mob that comes into the world by itself (the game's own spawning, a spawner, a structure, another
 * mod's event) becomes one of a group as it appears. It is decided once, when it is first there; what it carries stays
 * its own but for what the group gives.
 *
 * @param mobs    the kinds of mob, ids or #tags: any one of them
 * @param spawned the ways of appearing ({@link #WAYS}): any one of them; empty: however it came
 * @param hunt    it knows from the start where the nearest player is, as the mobs of a raid do
 */
public record BotTakeover(String id, boolean enabled, List<String> mobs, String group, List<String> spawned, When when, double chance, boolean hunt) {
    /** how a mob may have appeared, in the same words on every version of the game */
    public static final List<String> WAYS = List.of("natural", "chunk_generation", "structure", "spawner", "trial_spawner", "patrol", "reinforcement", "jockey", "breeding",
            "conversion", "mob_summoned", "triggered", "event", "command", "spawn_egg", "dispenser", "bucket", "unknown");
    /** whoever made it did not say how */
    public static final String UNKNOWN = "unknown";

    /** a mob as the version knows it */
    public interface Seen {
        /** whether it is of this kind (#…: of a tag of kinds) */
        boolean is(String kind);

        /** its kind in words */
        String kind();

        /** one of {@link #WAYS} */
        String spawned();

        /** the nearest player's, asked at the mob's place; null: there is no player in its dimension */
        @Nullable Facts facts();

        /** how many more mobs of groups the server lets live, and what that is in words */
        int room();

        String roomNow();
    }

    /** what became of a mob as it appeared: taken by this one (why is null), or left as it was, and why */
    public record Met(BotTakeover by, @Nullable String why) {
        public boolean taken() {
            return why == null;
        }
    }

    /** the way of appearing by the game's own name of it (26.2 calls an egg's spawn_item_use); null: it was not said */
    public static String way(@Nullable String name) {
        if (name == null) return UNKNOWN;
        String way = name.toLowerCase(java.util.Locale.ROOT);
        if (way.equals("spawn_item_use")) way = "spawn_egg";
        return WAYS.contains(way) ? way : UNKNOWN;
    }

    static BotTakeover read(String id, PackReader r, PackKnown known) {
        String ns = BotPack.namespace(id);
        boolean enabled = r.flag("enabled", true);
        List<String> mobs = r.ids("mobs", "a mob's id", "minecraft", true);
        if (mobs != null) for (String m : mobs) {
            String why = m.startsWith("#") ? null : known.mob(m);
            if (why != null) r.error("mobs", why);
        }
        if ((mobs == null || mobs.isEmpty()) && !r.sink.failed) r.error("mobs", "expected a mob's id, a tag of mobs or a list of them");
        String group = r.required("group", "a group's id") == null ? null : r.id("group", "a group", ns);
        List<String> spawned = r.strings("spawned", "one of " + String.join(", ", WAYS));
        if (spawned != null) for (String w : spawned) {
            String why = !WAYS.contains(w) ? "expected one of " + String.join(", ", WAYS) + ", got \"" + w + "\"" + PackReader.maybe(w, WAYS) : known.spawned(w);
            if (why != null) r.error("spawned", why);
        }
        PackReader w = r.object("when", "{ \"time\": \"night\", … }");
        When when = w == null ? When.ALWAYS : When.read(w, known);
        Double chance = r.number("chance", 0, 1);
        boolean hunt = r.flag("hunt", false);
        r.done(false);
        return new BotTakeover(id, enabled, mobs == null ? List.of() : List.copyOf(mobs), group == null ? "" : group, spawned == null ? List.of() : List.copyOf(spawned),
                when, chance == null ? 1 : chance, hunt);
    }

    /** whether it is about this kind of mob at all */
    public boolean of(Seen m) {
        for (String k : mobs) if (m.is(k)) return true;
        return false;
    }

    /**
     * What becomes of a mob that has just appeared: the first enabled takeover, by their ids, whose every rule holds has
     * it. null: none of them is about this mob. Of those that are and left it, the last one's reason.
     */
    public static @Nullable Met meet(BotPack pack, Seen m, GameRandom rng) {
        Met left = null;
        for (BotTakeover t : pack.takeovers.values()) {
            if (!t.enabled || !t.of(m)) continue;
            String why = t.not(m, rng);
            if (why == null) return new Met(t, null);
            left = new Met(t, why);
        }
        return left;
    }

    /** why not this one, the cheap first; null: it is taken */
    private @Nullable String not(Seen m, GameRandom rng) {
        if (!spawned.isEmpty() && !spawned.contains(m.spawned())) return "it appeared by " + m.spawned();
        if (m.room() <= 0) return "there was no room: " + m.roomNow();
        if (when != When.ALWAYS) {
            Facts f = m.facts();
            if (f == null) return "there was no player in its dimension";
            if (!when.test(f)) return "the conditions did not hold";
        }
        return chance >= 1 || rng.nextDouble() < chance ? null : "its chance (" + Range.number(chance * 100) + "%) failed";
    }

    /** every rule with what is so of this mob now, into out; whether it would be taken (its chance is not thrown for the asking) */
    public boolean explain(Seen m, List<When.Line> out) {
        boolean ok = line(out, enabled, "enabled: true", String.valueOf(enabled));
        ok &= line(out, of(m), "mobs: " + String.join(" or ", mobs), m.kind());
        if (!spawned.isEmpty()) ok &= line(out, spawned.contains(m.spawned()), "spawned: " + String.join(" or ", spawned), m.spawned());
        ok &= line(out, m.room() > 0, "room for one more mob of a group", m.roomNow());
        if (when != When.ALWAYS) {
            Facts f = m.facts();
            ok &= f == null ? line(out, false, "a player in its dimension, to ask the conditions of", "none") : when.explain(f, out);
        }
        if (chance < 1) line(out, true, "chance: " + Range.number(chance * 100) + "%", "thrown once, as the mob appears");
        return ok;
    }

    private static boolean line(List<When.Line> out, boolean ok, String wanted, String now) {
        out.add(new When.Line(0, ok, wanted, now));
        return ok;
    }
}
