package acup.ntmarms.ai.pack;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * bot_tier: how dangerous an AI mob is, in one word an author picks (conscript, veteran).
 *
 * @param danger a number for the author's own order of the tiers; the fight does not read it
 * @param mobs   the mob types that are of this tier where neither their group nor their line in it names one
 */
public record BotTier(String id, int danger, List<String> mobs, BotKit kit) {
    static BotTier read(String id, PackReader r, PackKnown known) {
        Integer danger = r.whole("danger", 0, 1000);
        List<String> mobs = r.ids("mobs", "a mob's id", "minecraft", false);
        if (mobs != null) for (String m : mobs) {
            String why = known.mob(m);
            if (why != null) r.error("mobs", why);
        }
        BotTier t = new BotTier(id, danger == null ? 0 : danger, mobs == null ? List.of() : List.copyOf(mobs), BotKit.read(r, known));
        r.done(false);
        return t;
    }

    static @Nullable BotTier ofMob(Iterable<BotTier> all, String mob) {
        for (BotTier t : all) if (t.mobs.contains(mob)) return t;
        return null;
    }
}
