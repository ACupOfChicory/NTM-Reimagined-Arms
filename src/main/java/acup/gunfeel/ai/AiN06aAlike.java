package acup.gunfeel.ai;

import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.BlockStates;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The stands' check of N06a: core's AiBlockKindsBase against the former code (AiBlockKindsOld), after the working
 * call: every kind asked for (the former one asked the same, from its own cache), the kind worked out anew by both on
 * a number the check has not seen yet, and after each look at the settings the cache's size. Each difference a log
 * line, fifty at most.
 */
final class AiN06aAlike {
    enum Input { KIND, CLASSIFY, REFRESH }

    enum Branch { AIR, FLUID, DWELLING, ENTITY_WILD, ENTITY_MARKER, NATURAL, OPEN_OR_DOOR, BUILT, CACHE_GROW, CACHE_HIT, REFRESH_SAME, REFRESH_NEW }

    static @Nullable AiN06aAlike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;
    private final java.util.BitSet seen = new java.util.BitSet();

    AiN06aAlike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN06aAlike(Consumer<String> log) {
        this.log = log;
        // the former code's lists as core's are now (core made its own before the check)
        AiBlockKindsOld.refresh();
    }

    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b) {
        AiN06aAlike a = on;
        if (a != null) a.branches[b.ordinal()]++;
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[block kinds alike] differ: " + input + " " + what);
    }

    void of(BlockState state, byte answer) {
        int n = BlockStates.number(state);
        byte old = AiBlockKindsOld.of(state);
        compared(Input.KIND, old == answer, state + " #" + n + ": core " + answer + ", former " + old);
        if (seen.get(n)) return;
        seen.set(n);
        byte core = AiBlockKindsBase.classify(n), former = AiBlockKindsOld.classify(state);
        compared(Input.CLASSIFY, core == former, state + " #" + n + " anew: core " + core + ", former " + former);
    }

    /**
     * After the working look at the settings: the former code's look, the same lists; where the former forgot its kinds
     * (the settings changed), core's kept none either
     */
    void refreshed() {
        long renewed = branches[Branch.REFRESH_NEW.ordinal()];
        AiBlockKindsOld.refresh();
        boolean forgot = branches[Branch.REFRESH_NEW.ordinal()] > renewed;
        boolean same = AiBlockKindsBase.natural.equals(AiBlockKindsOld.natural) && AiBlockKindsBase.dwelling.equals(AiBlockKindsOld.dwelling)
                && AiBlockKindsBase.wild.equals(AiBlockKindsOld.wild) && (!forgot || AiBlockKindsBase.kept() == 0);
        compared(Input.REFRESH, same, "lists or kinds kept: core " + AiBlockKindsBase.kept() + ", former " + AiBlockKindsOld.kept() + (forgot ? " (forgot)" : ""));
    }

    boolean agrees() {
        return differ == 0 && compared[Input.KIND.ordinal()] > 0;
    }

    /**
     * every input and branch compared but the former code's settings changed: the stands do not change the server's
     * settings file (core's look at changed settings: AiBlockKindsBaseTest)
     */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (Branch b : Branch.values()) if (branches[b.ordinal()] == 0 && b != Branch.REFRESH_NEW) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(differ).append(" differ; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
