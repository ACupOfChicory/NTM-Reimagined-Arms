package acup.gunfeel.ai;

import java.util.Collection;
import java.util.List;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.LevelMap;
import acup.gunfeel.host.Body;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/**
 * The AI mobs of each level (26.2's AiBots keeps its own besides on each, the level's targets and voxels), by the mob's
 * id, and the cover cells they hold. Kept per level (LevelMap: the level is the version's object); what the version
 * keeps on a level may hold the level, so the version forgets it as the level is unloaded (AiBots.forget).
 *
 * <p>The bots go round in the order of their map ({@link Int2ObjectOpenHashMap}, by the ids' hashes and what was put
 * and taken out before): the squads are grown from the first of them free, so the map is the one it was.
 */
final class AiBotsBase {
    /** a level's AI mobs and the cover they hold; the version's own per level extends it */
    static class PerLevelBase<B extends AiBotBase> {
        final Int2ObjectOpenHashMap<B> bots = new Int2ObjectOpenHashMap<>();
        /** cover cells held: cell -> the mob's id */
        final Long2IntOpenHashMap claims = new Long2IntOpenHashMap();
        /** mob id -> its cell */
        final Int2LongOpenHashMap claimOf = new Int2LongOpenHashMap();
        /** mob id -> the cell beside its cover it steps out to (its peek), if it has one */
        final Int2LongOpenHashMap peekOf = new Int2LongOpenHashMap();
    }

    static final LevelMap<PerLevelBase<?>> LEVELS = new LevelMap<>();

    private AiBotsBase() {
    }

    /** the AI mob of this body (one in the registry of its level by its id, that very body), or null */
    static @Nullable AiBotBase of(acup.gunfeel.host.Body e) {
        PerLevelBase<?> l = LEVELS.get(e.level());
        if (l == null) return null;
        AiBotBase bot = l.bots.get(e.id());
        return bot != null && bot.body == e ? bot : null;
    }

    /** the level's AI mobs as they are (no copy): read only, on the server thread, not while one is added or let go */
    static Collection<? extends AiBotBase> bots(Object level) {
        PerLevelBase<?> l = LEVELS.get(level);
        return l == null ? List.of() : l.bots.values();
    }

    /** the server key: the blocks from the nearest player within which AI mobs think (32 to 256) */
    public static final String RADIUS_KEY = "aiRadius";

    /** the AI mob of this body on this level (the version read the level, a server's), or null */
    static @Nullable AiBotBase of(Object level, Body e) {
        PerLevelBase<?> l = LEVELS.get(level);
        if (l == null) return null;
        AiBotBase bot = l.bots.get(e.id());
        return bot != null && bot.body == e ? bot : null;
    }

    static int count(Object level) {
        PerLevelBase<?> l = LEVELS.get(level);
        return l == null ? 0 : l.bots.size();
    }

    /** holds a cover cell (none: Long.MIN_VALUE) and the peek beside it; the one it held before is free */
    static void claim(AiBotBase bot, long cell, long peek) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        if (l == null) return;
        int id = bot.body.id();
        l.peekOf.remove(id);
        if (cell != Long.MIN_VALUE && peek != Long.MIN_VALUE && peek != cell) l.peekOf.put(id, peek);
        if (l.claimOf.containsKey(id)) {
            long old = l.claimOf.remove(id);
            if (l.claims.get(old) == id) l.claims.remove(old);
        }
        if (cell != Long.MIN_VALUE) {
            l.claims.put(cell, id);
            l.claimOf.put(id, cell);
        }
    }

    /** the cover cells (first) and peeks (second) that the AI mobs on its side hold, not its own */
    static long[][] friendsSpots(AiBotBase bot) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        if (l == null) return new long[][] {{}, {}};
        LongArrayList covers = new LongArrayList(), peeks = new LongArrayList();
        int self = bot.body.id();
        for (var e : l.claimOf.int2LongEntrySet()) {
            int id = e.getIntKey();
            AiBotBase other = id == self ? null : l.bots.get(id);
            if (other == null || !AiTeamsBase.own(bot.body, other.body)) continue;
            covers.add(e.getLongValue());
            if (l.peekOf.containsKey(id)) peeks.add(l.peekOf.get(id));
        }
        return new long[][] {covers.toLongArray(), peeks.toLongArray()};
    }

    /** cells another mob holds */
    static LongPredicate heldByOthers(AiBotBase bot) {
        PerLevelBase<?> l = LEVELS.get(bot.serverLevel());
        int id = bot.body.id();
        return l == null ? k -> false : k -> l.claims.containsKey(k) && l.claims.get(k) != id;
    }

    /** a mob gone: its cover and peek are free */
    static void claimGone(PerLevelBase<?> l, int id) {
        l.peekOf.remove(id);
        if (!l.claimOf.containsKey(id)) return;
        long cell = l.claimOf.remove(id);
        if (l.claims.get(cell) == id) l.claims.remove(cell);
    }

    /** the blocks from the nearest player within which AI mobs think */
    public static double radius() {
        return radius(acup.gunfeel.ReaimTimes.number(RADIUS_KEY, 128F));
    }

    /** the setting kept within 32 to 256 */
    static double radius(float setting) {
        return Math.max(32, Math.min(256, setting));
    }
}
