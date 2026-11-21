package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/**
 * The stands' check of N06b: core's AiDoorsBase against the former code (AiDoorsOld) run dry first on the same mob,
 * path and world: the doors, gates and hatches it would open, in order and of their kind, against the writes core
 * asks the version for (WorldEdit.openDoor); open's answer besides. Each difference a log line, fifty at most.
 */
final class AiN06bAlike {
    enum Input { AHEAD, OPEN }

    enum Branch { OFF, NO_PATH, DONE, DOWN_HATCH, UP_HATCH, FAR, IN_REACH, OVER_HATCH, NOT_BY_HAND, ALREADY_OPEN, DOOR, HATCH, GATE }

    static @Nullable AiN06bAlike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ, writes;
    private int logged;
    private final Consumer<String> log;
    // x, y, z, kind of each: the former's would-be writes, core's writes
    private final List<long[]> former = new ArrayList<>(), core = new ArrayList<>();
    private boolean armed;

    AiN06bAlike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN06bAlike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b) {
        AiN06bAlike a = on;
        if (a != null) a.branches[b.ordinal()]++;
    }

    /** the former code, dry: the write it would make */
    static void dry(BlockPos at, int kind) {
        AiN06bAlike a = on;
        if (a != null) a.former.add(new long[] {at.getX(), at.getY(), at.getZ(), kind});
    }

    /** the former code, dry: a door it opened this call reads as open */
    static boolean dryOpened(BlockPos at) {
        AiN06bAlike a = on;
        if (a == null) return false;
        for (long[] w : a.former) if (w[0] == at.getX() && w[1] == at.getY() && w[2] == at.getZ()) return true;
        return false;
    }

    /** core's write, as the version makes it */
    void written(int x, int y, int z, int kind) {
        if (armed) core.add(new long[] {x, y, z, kind});
    }

    void beforeAhead(ServerLevel level, Mob mob) {
        former.clear();
        core.clear();
        AiDoorsOld.ahead(level, mob);
        armed = true;
    }

    void afterAhead(Mob mob) {
        armed = false;
        compared(Input.AHEAD, same(), "mob " + mob.getId() + ": core " + text(core) + ", former " + text(former));
    }

    boolean beforeOpen(ServerLevel level, Mob mob, BlockPos at) {
        former.clear();
        core.clear();
        boolean old = AiDoorsOld.open(level, mob, at);
        armed = true;
        return old;
    }

    void afterOpen(Mob mob, BlockPos at, boolean old, boolean answer) {
        armed = false;
        compared(Input.OPEN, old == answer && same(), "mob " + mob.getId() + " at " + at.toShortString() + ": core " + answer + " " + text(core) + ", former "
                + old + " " + text(former));
    }

    private boolean same() {
        writes += core.size();
        if (former.size() != core.size()) return false;
        for (int i = 0; i < core.size(); i++) if (!java.util.Arrays.equals(former.get(i), core.get(i))) return false;
        return true;
    }

    private static String text(List<long[]> l) {
        StringBuilder b = new StringBuilder("[");
        for (long[] w : l) b.append(' ').append(w[0]).append(',').append(w[1]).append(',').append(w[2]).append(" k").append(w[3]);
        return b.append(" ]").toString();
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[doors alike] differ: " + input + " " + what);
    }

    boolean agrees() {
        return differ == 0 && compared[Input.AHEAD.ordinal()] > 0 && writes > 0;
    }

    /** every input and branch compared */
    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (long b : branches) if (b == 0) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(writes).append(" writes, ").append(differ).append(" differ; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
