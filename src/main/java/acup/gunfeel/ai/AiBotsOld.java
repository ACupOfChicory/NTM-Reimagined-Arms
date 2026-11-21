package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.LevelMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * The former AiBots' get, count, claims, friendsSpots, heldByOthers, claimGone and radius (main 1ea090f), word for
 * word but for the lines marked {@code // alike:}: its cover claims go to shadow maps of its own per level (Shadow,
 * doing each claim and claimGone after core did), the bots are the level's own (read only). The stands compare
 * core's AiBotsBase with it (AiN04Alike).
 */
final class AiBotsOld {
    /** the server key: the blocks from the nearest player within which AI mobs think (32 to 256) */
    public static final String RADIUS_KEY = "aiRadius";

    /** a level's cover claims as the former code keeps them, beside core's: the bots are the level's own */ // alike:
    static final class Shadow { // alike:
        final AiBotsBase.PerLevelBase<?> real; // alike:
        final Long2IntOpenHashMap claims = new Long2IntOpenHashMap(); // alike:
        final Int2LongOpenHashMap claimOf = new Int2LongOpenHashMap(); // alike:
        final Int2LongOpenHashMap peekOf = new Int2LongOpenHashMap(); // alike:
        /** made with claims already held: their order is not the former code's (AiN04Alike compares no order) */ // alike:
        final boolean late; // alike:

        Shadow(AiBotsBase.PerLevelBase<?> real) { // alike:
            this.real = real; // alike:
            late = !real.claimOf.isEmpty() || !real.peekOf.isEmpty(); // alike:
            claims.putAll(real.claims); // alike:
            claimOf.putAll(real.claimOf); // alike:
            peekOf.putAll(real.peekOf); // alike:
        } // alike:
    } // alike:

    static final LevelMap<Shadow> SHADOWS = new LevelMap<>(); // alike:

    /** the level's shadow, made from its claims now if it has none; null before its first AI mob */ // alike:
    static @Nullable Shadow shadow(ServerLevel level) { // alike:
        AiBotsBase.PerLevelBase<?> real = AiBotsBase.LEVELS.get(level); // alike:
        if (real == null) return null; // alike:
        Shadow s = SHADOWS.get(level); // alike:
        if (s == null || s.real != real) SHADOWS.put(level, s = new Shadow(real)); // alike:
        return s; // alike:
    } // alike:

    private AiBotsOld() {
    }

    /** the level's own, null before its first AI mob (core's AiBotsBase.LEVELS) */
    private static AiBots.@Nullable PerLevel of(ServerLevel level) {
        return (AiBots.PerLevel) AiBotsBase.LEVELS.get(level);
    }

    public static @Nullable AiBot get(Entity e) {
        if (!(e.level() instanceof ServerLevel level)) {
            AiN04Alike.hit(AiN04Alike.Branch.GET_CLIENT); // alike:
            return null;
        }
        AiBots.PerLevel l = of(level); // alike: (PerLevel is AiBots')
        if (l == null) {
            AiN04Alike.hit(AiN04Alike.Branch.GET_NO_LEVEL); // alike:
            return null;
        }
        AiBot bot = l.bots.get(e.getId());
        AiN04Alike.hit(AiN04Alike.Branch.GET_NONE, bot == null ? 0 : bot.mob == e ? 2 : 1); // alike: GET_NONE, GET_REUSED or GET_FOUND
        return bot != null && bot.mob == e ? bot : null;
    }

    public static int count(ServerLevel level) {
        AiBots.PerLevel l = of(level); // alike: (PerLevel is AiBots')
        return l == null ? 0 : l.bots.size();
    }

    /** holds a cover cell (none: Long.MIN_VALUE) and the peek beside it */
    public static void claim(AiBot bot, long cell, long peek) {
        Shadow l = shadow((ServerLevel) bot.mob.level()); // alike: the shadow, not the level's own
        if (l == null) return;
        int id = bot.mob.getId();
        l.peekOf.remove(id);
        AiN04Alike.hit(AiN04Alike.Branch.PEEK_PUT, cell != Long.MIN_VALUE && peek != Long.MIN_VALUE && peek != cell ? 0 : peek == cell && cell != Long.MIN_VALUE ? 2 : 1); // alike: PEEK_PUT, PEEK_NONE or PEEK_SAME
        if (cell != Long.MIN_VALUE && peek != Long.MIN_VALUE && peek != cell) l.peekOf.put(id, peek);
        if (l.claimOf.containsKey(id)) {
            long old = l.claimOf.remove(id);
            AiN04Alike.hit(AiN04Alike.Branch.RECLAIM, l.claims.get(old) == id ? 0 : 1); // alike: RECLAIM or RECLAIM_TAKEN
            if (l.claims.get(old) == id) l.claims.remove(old);
        }
        AiN04Alike.hit(AiN04Alike.Branch.CLAIM, cell != Long.MIN_VALUE ? 0 : 1); // alike: CLAIM or CLAIM_NONE
        if (cell != Long.MIN_VALUE) {
            l.claims.put(cell, id);
            l.claimOf.put(id, cell);
        }
    }

    /** the cover cells (first) and peeks (second) that the AI mobs on its side hold, not its own */
    public static long[][] friendsSpots(AiBot bot) {
        Shadow l = shadow((ServerLevel) bot.mob.level()); // alike: the shadow, not the level's own
        if (l == null) {
            AiN04Alike.hit(AiN04Alike.Branch.FRIENDS_NO_LEVEL); // alike:
            return new long[][] {{}, {}};
        }
        it.unimi.dsi.fastutil.longs.LongArrayList covers = new it.unimi.dsi.fastutil.longs.LongArrayList(), peeks = new it.unimi.dsi.fastutil.longs.LongArrayList();
        int self = bot.mob.getId();
        for (var e : l.claimOf.int2LongEntrySet()) {
            int id = e.getIntKey();
            AiBot other = id == self ? null : (AiBot) l.real.bots.get(id); // alike: the level's bots
            if (other == null || !AiTeams.own(bot.mob, other.mob)) {
                AiN04Alike.hit(AiN04Alike.Branch.FRIENDS_SELF, id == self ? 0 : other == null ? 1 : 2); // alike: FRIENDS_SELF, FRIENDS_GONE or FRIENDS_NOT_OWN
                continue;
            }
            covers.add(e.getLongValue());
            AiN04Alike.hit(AiN04Alike.Branch.FRIENDS_PEEK, l.peekOf.containsKey(id) ? 0 : 1); // alike: FRIENDS_PEEK or FRIENDS_NO_PEEK
            if (l.peekOf.containsKey(id)) peeks.add(l.peekOf.get(id));
        }
        return new long[][] {covers.toLongArray(), peeks.toLongArray()};
    }

    /** cells another mob holds */
    public static java.util.function.LongPredicate heldByOthers(AiBot bot) {
        Shadow l = shadow((ServerLevel) bot.mob.level()); // alike: the shadow, not the level's own
        int id = bot.mob.getId();
        return l == null ? k -> false : k -> l.claims.containsKey(k) && l.claims.get(k) != id;
    }

    static void claimGone(ServerLevel level, int id) { // alike: the level, its shadow below
        Shadow l = shadow(level); // alike:
        if (l == null) return; // alike:
        l.peekOf.remove(id);
        if (!l.claimOf.containsKey(id)) {
            AiN04Alike.hit(AiN04Alike.Branch.GONE_NONE); // alike:
            return;
        }
        AiN04Alike.hit(AiN04Alike.Branch.GONE_HELD); // alike:
        long cell = l.claimOf.remove(id);
        if (l.claims.get(cell) == id) l.claims.remove(cell);
    }

    public static double radius() {
        return Math.max(32, Math.min(256, acup.gunfeel.ReaimTimes.number(RADIUS_KEY, 128F)));
    }
}
