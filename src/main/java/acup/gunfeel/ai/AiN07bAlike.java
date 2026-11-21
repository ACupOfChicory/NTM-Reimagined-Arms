package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameRandom;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

/**
 * The stands' check of N07b: core's events (AiBotsBase.hurt, landed, died: told, mateDown) against the former code
 * (AiBotsEventsOld) run dry first on the same event: the writes each would make, in order, by the raw bits (what, the
 * mob's id, the values: a hearing's and a mate's inputs before they draw); then the draws core took for each hearing
 * and each mate down (the former took three). The sounds an event makes (a call of "man down") are N07a's, left out.
 * Each difference a log line, fifty at most.
 */
final class AiN07bAlike implements AiBotsBase.EventTrace {
    static final List<String> KINDS = List.of("hurt", "hear", "shot", "hit", "supply", "medic", "commander", "add", "say", "forget", "fought", "mate");

    static @Nullable AiN07bAlike on;

    enum Branch {
        OWN_HIT, NO_SOURCE, NO_PLACE, BLAST, LANDED_NONE, LANDED_NOT_MOB, LANDED_SELF, LANDED_NOT_FIGHTER, LANDED_OWN, LANDED_NOT_AI, LANDED_HIT,
        NO_REGISTRY, NOT_FIGHTER, KILL_CREDIT, NO_FOE, MATE_FAR, MATE_HEARD, MATE_SEEN, MATE_HIDDEN, TOLD_SQUAD
    }

    final long[] branches = new long[Branch.values().length];

    static void branch(Branch b) {
        AiN07bAlike a = on;
        if (a != null && a.dry) a.branches[b.ordinal()]++;
    }

    static void branchNamed(String name) {
        branch(Branch.valueOf(name));
    }

    final long[] kinds = new long[KINDS.size()];
    long events, compared, differ, draws, drawn3;
    private int logged;
    private final Consumer<String> log;
    private final List<long[]> former = new ArrayList<>(), core = new ArrayList<>();
    private final IntOpenHashSet forgotten = new IntOpenHashSet();
    private boolean armed, dry;
    private int muted, drawnNow;

    AiN07bAlike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN07bAlike(Consumer<String> log) {
        this.log = log;
    }

    private static long[] entry(String what, int id, long... values) {
        int k = KINDS.indexOf(what);
        if (k < 0) throw new IllegalArgumentException(what);
        long[] e = new long[values.length + 2];
        e[0] = k;
        e[1] = id;
        System.arraycopy(values, 0, e, 2, values.length);
        return e;
    }

    /** the former code, dry: a write it would make */
    static void dry(String what, int id, long... values) {
        AiN07bAlike a = on;
        if (a != null && a.dry) a.former.add(entry(what, id, values));
    }

    /** the former code, dry: it forgets the foe; the mob's memory read as forgotten for the rest of this event */
    static void forget(int mob, int id) {
        AiN07bAlike a = on;
        if (a == null || !a.dry) return;
        a.former.add(entry("forget", mob, id));
        a.forgotten.add(mob);
    }

    static boolean forgot(int mob) {
        AiN07bAlike a = on;
        return a != null && a.dry && a.forgotten.contains(mob);
    }

    static void fought(int mob, TargetMemory.Contact place) {
        dry("fought", mob, Double.doubleToRawLongBits(place.x), Double.doubleToRawLongBits(place.y), Double.doubleToRawLongBits(place.z), place.seenTick);
    }

    /** the former code dry, then the working call armed */
    void before(Runnable formerDry) {
        former.clear();
        core.clear();
        forgotten.clear();
        dry = true;
        try {
            formerDry.run();
        } finally {
            dry = false;
        }
        armed = true;
    }

    void after() {
        armed = false;
        events++;
        if (former.isEmpty() && core.isEmpty()) return;
        compared++;
        for (long[] e : core) kinds[(int) e[0]]++;
        boolean same = former.size() == core.size();
        for (int i = 0; same && i < core.size(); i++) same = Arrays.equals(former.get(i), core.get(i));
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[events alike] differ: core " + text(core) + ", former " + text(former));
    }

    /** a sound made within an event (its hearings are N07a's): its notes left out */
    void mute(boolean on) {
        muted += on ? 1 : -1;
    }

    private static String text(List<long[]> l) {
        StringBuilder b = new StringBuilder("[");
        for (long[] e : l) b.append(' ').append(KINDS.get((int) e[0])).append(' ').append(Arrays.toString(Arrays.copyOfRange(e, 1, e.length)));
        return b.append(" ]").toString();
    }

    @Override
    public void note(String what, int id, long... values) {
        if (armed && muted == 0) core.add(entry(what, id, values));
    }

    @Override
    public GameRandom drawn(GameRandom rng) {
        drawnNow = 0;
        if (!armed || muted != 0) return rng;
        // the draws counted on their way to the mob's generator (the check alone: a wrapper each)
        return new GameRandom() {
            @Override public long nextLong() { drawnNow++; return rng.nextLong(); }
            @Override public int nextInt(int bound) { drawnNow++; return rng.nextInt(bound); }
            @Override public double nextDouble() { drawnNow++; return rng.nextDouble(); }
            @Override public boolean nextBoolean() { drawnNow++; return rng.nextBoolean(); }
            @Override public float nextFloat() { drawnNow++; return rng.nextFloat(); }
            @Override public double nextGaussian() { drawnNow++; return rng.nextGaussian(); }
        };
    }

    @Override
    public void drew(int id) {
        if (!armed || muted != 0) return;
        draws++;
        if (drawnNow == 3) {
            drawn3++;
            return;
        }
        differ++;
        if (logged < 50) {
            logged++;
            log.accept("[events alike] differ: mob " + id + " drew " + drawnNow + ", the former 3");
        }
    }

    boolean agrees() {
        return differ == 0 && compared > 0 && draws == drawn3;
    }

    /** every kind of write compared */
    boolean complete() {
        for (long k : kinds) if (k == 0) return false;
        for (long b : branches) if (b == 0) return false;
        return draws > 0;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        b.append(events).append(" events, ").append(compared).append(" with writes, ").append(draws).append(" draws of three (").append(drawn3)
                .append(" so), ").append(differ).append(" differ; writes");
        for (int i = 0; i < KINDS.size(); i++) b.append(' ').append(KINDS.get(i)).append(' ').append(kinds[i]);
        b.append("; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
