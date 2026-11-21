package acup.gunfeel.ai;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * The stands' check of N04: core's AiBotsBase (get, count, the cover claims, friendsSpots, heldByOthers, claimGone,
 * radius) against the former code (AiBotsOld), after the working call. The former code keeps its claims in shadow
 * maps of its own (AiBotsOld.Shadow), doing each claim and claimGone after core: after each the maps must hold the
 * same, and the mobs' cells go round in the same order (friendsSpots' order). heldByOthers' cells are asked of both
 * as it is made: every cell held, the mob's own, and cells none holds. Each difference a log line, fifty at most.
 */
final class AiN04Alike {
    enum Input { GET, COUNT, CLAIM, FRIENDS, HELD, GONE, RADIUS }

    enum Branch {
        GET_CLIENT, GET_NO_LEVEL, GET_NONE, GET_REUSED, GET_FOUND, PEEK_PUT, PEEK_NONE, PEEK_SAME, RECLAIM, RECLAIM_TAKEN, CLAIM,
        CLAIM_NONE, FRIENDS_NO_LEVEL, FRIENDS_SELF, FRIENDS_GONE, FRIENDS_NOT_OWN, FRIENDS_PEEK, FRIENDS_NO_PEEK, GONE_NONE, GONE_HELD
    }

    static @Nullable AiN04Alike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ, late;
    private int logged;
    private final Consumer<String> log;

    AiN04Alike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN04Alike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b, int after) {
        AiN04Alike a = on;
        if (a != null) a.branches[b.ordinal() + after]++;
    }

    static void hit(Branch b) {
        hit(b, 0);
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[bots alike] differ: " + input + " " + what);
    }

    /** before core changes a level's claims: its shadow is made from them as they are now */
    void before(ServerLevel level) {
        AiBotsOld.Shadow s = AiBotsOld.SHADOWS.get(level);
        AiBotsBase.PerLevelBase<?> real = AiBotsBase.LEVELS.get(level);
        if (real != null && (s == null || s.real != real) && AiBotsOld.shadow(level).late) late++;
    }

    void get(Entity e, @Nullable AiBot answer) {
        AiBot old = AiBotsOld.get(e);
        compared(Input.GET, old == answer, String.format(Locale.ROOT, "entity %d: core %s, former %s", e.getId(), answer, old));
    }

    void count(ServerLevel level, int answer) {
        int old = AiBotsOld.count(level);
        compared(Input.COUNT, old == answer, "core " + answer + ", former " + old);
    }

    void radius(double answer) {
        double old = AiBotsOld.radius();
        compared(Input.RADIUS, Double.doubleToRawLongBits(old) == Double.doubleToRawLongBits(answer), "core " + answer + ", former " + old);
    }

    void claim(AiBot bot, long cell, long peek) {
        AiBotsOld.claim(bot, cell, peek);
        compared(Input.CLAIM, sameMaps((ServerLevel) bot.mob.level()), String.format(Locale.ROOT, "mob %d cell %d peek %d", bot.mob.getId(), cell, peek));
    }

    void claimGone(ServerLevel level, int id) {
        AiBotsOld.claimGone(level, id);
        compared(Input.GONE, sameMaps(level), "mob " + id);
    }

    /** the level's claims, core's and the shadow's: the same held, the mobs' cells in the same order (unless late) */
    private static boolean sameMaps(ServerLevel level) {
        AiBotsBase.PerLevelBase<?> real = AiBotsBase.LEVELS.get(level);
        AiBotsOld.Shadow s = AiBotsOld.SHADOWS.get(level);
        if (real == null || s == null) return real == null;
        if (!real.claims.equals(s.claims) || !real.claimOf.equals(s.claimOf) || !real.peekOf.equals(s.peekOf)) return false;
        if (s.late) return true;
        return Arrays.equals(real.claimOf.keySet().toIntArray(), s.claimOf.keySet().toIntArray())
                && Arrays.equals(real.claimOf.values().toLongArray(), s.claimOf.values().toLongArray());
    }

    void friendsSpots(AiBot bot, long[][] answer) {
        long[][] old = AiBotsOld.friendsSpots(bot);
        compared(Input.FRIENDS, Arrays.equals(old[0], answer[0]) && Arrays.equals(old[1], answer[1]),
                String.format(Locale.ROOT, "mob %d: core %s %s, former %s %s", bot.mob.getId(), Arrays.toString(answer[0]), Arrays.toString(answer[1]),
                        Arrays.toString(old[0]), Arrays.toString(old[1])));
    }

    void heldByOthers(AiBot bot, LongPredicate answer) {
        LongPredicate old = AiBotsOld.heldByOthers(bot);
        AiBotsBase.PerLevelBase<?> real = AiBotsBase.LEVELS.get(bot.mob.level());
        boolean same = true;
        StringBuilder what = new StringBuilder("mob " + bot.mob.getId() + ":");
        long[] asked = real == null ? new long[0] : real.claims.keySet().toLongArray();
        long own = real == null || !real.claimOf.containsKey(bot.mob.getId()) ? 12345L : real.claimOf.get(bot.mob.getId());
        for (int i = -1; i < asked.length + 8; i++) {
            long k = i < 0 ? own : i < asked.length ? asked[i] : asked.length == 0 ? i : asked[0] + 1 + (i - asked.length) * 977L;
            boolean a = answer.test(k), o = old.test(k);
            if (a != o) {
                same = false;
                what.append(' ').append(k).append(" core ").append(a).append(" former ").append(o);
            }
        }
        compared(Input.HELD, same, what.toString());
    }

    boolean agrees() {
        long n = 0;
        for (long c : compared) n += c;
        return differ == 0 && n > 0;
    }

    /**
     * every input and branch compared but two a server never takes: an entity of the client's level (get's guard, the
     * facade's own, as before) and a bot on a level with no AI mob (a bot is one by AiBots.attach, which makes it)
     */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (Branch b : Branch.values())
            if (branches[b.ordinal()] == 0 && b != Branch.GET_CLIENT && b != Branch.FRIENDS_NO_LEVEL) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(differ).append(" differ, shadows made late ").append(late).append("; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
