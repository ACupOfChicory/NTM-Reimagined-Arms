package acup.gunfeel.ai;

import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N02: core's SensesBase and FireLinesBase against the former code (SensesOld, FireLinesOld),
 * answer by answer after the working call, on the same inputs: a look's ticks, the parts it left and the rays it cast;
 * a clear line; a mob's friends' lines of fire by their bits, and whether it stands in one. All the former code reads
 * is pure (the world, the bodies, the smoke). The branches are counted by the former code's lines marked "alike:";
 * FireLines.near, pure, is also asked on inputs drawn at the start ({@link #cases}). Each difference a log line, fifty
 * at most.
 */
final class AiN02Alike {
    enum Input { LOOK, CLEAR_LINE, LINES, STANDS_IN, NEAR }

    enum Branch {
        BEARING_LYING, BEARING_CROUCHING, BEARING_UPRIGHT, RUNNING, LEANED, FAR, SAME_PLACE, BEHIND_UNSEEN, BEHIND_NEAR, SMOKY,
        WHOLE, FIRST, STOPPED, BLOCKED, SMOKED, NONE_SEEN, PLAIN_K, SLOWED, PRIMED, CREEPING, CROUCHED_MOVING,
        LINE_SELF, LINE_GONE, LINE_NOT_OWN, LINE_FAR, LINE_NOT_FIRING, LINE, LINES_GROWN, NEAR_IN, NEAR_OUT
    }

    /** the one counting the former code's branches now (AiCheck), else null */
    static @Nullable AiN02Alike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;

    AiN02Alike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN02Alike(Consumer<String> log) {
        this.log = log;
        // the parts a look leaves stay till the next look sets them: the former code's start where core's are now
        SensesOld.parts = SensesBase.parts;
    }

    /** the stages' run is every stage: then every input and branch must have been compared */
    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    /** a branch the former code took (its lines marked "alike:"), the one this many after b */
    static void hit(Branch b, int after) {
        AiN02Alike a = on;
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
        log.accept("[senses/firelines alike] differ: " + input + " " + what);
    }

    /** FireLines.near on drawn lines and places, once (pure: no stage needed) */
    void cases() {
        java.util.Random r = new java.util.Random(20261121L);
        double[] l = new double[6];
        for (int k = 0; k < 4000; k++) {
            for (int j = 0; j < 6; j++) l[j] = (j == 1 || j == 4 ? 60 : 0) + r.nextDouble() * 20;
            if (k % 50 == 0) System.arraycopy(l, 0, l, 3, 3); // a line of no length
            double px = r.nextDouble() * 24 - 2, y = 58 + r.nextDouble() * 8, pz = r.nextDouble() * 24 - 2;
            boolean answer = FireLinesBase.near(l, 0, px, y, pz), old = FireLinesOld.near(l, 0, px, y, pz);
            branches[(old ? Branch.NEAR_IN : Branch.NEAR_OUT).ordinal()]++;
            compared(Input.NEAR, answer == old, String.format(Locale.ROOT, "line %s at %s %s %s: core %b, former %b", java.util.Arrays.toString(l),
                    Double.toHexString(px), Double.toHexString(y), Double.toHexString(pz), answer, old));
        }
    }

    void look(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Mob mob, LivingEntity target, AiProfile p, boolean whole, boolean primed,
            int answer, int parts, long rays) {
        long rays0 = SensesOld.rays;
        int old = SensesOld.look(voxels, smoke, mob, target, p, whole, primed);
        long oldRays = SensesOld.rays - rays0;
        compared(Input.LOOK, answer == old && parts == SensesOld.parts && rays == oldRays,
                String.format(Locale.ROOT, "mob %d target %d whole %b primed %b smoke %b: core %d parts %d rays %d, former %d parts %d rays %d",
                        mob.getId(), target.getId(), whole, primed, smoke != null, answer, parts, rays, old, SensesOld.parts, oldRays));
    }

    void clearLine(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Vec3 eye, Vec3 point, boolean answer) {
        boolean old = SensesOld.clearLine(voxels, smoke, eye, point);
        compared(Input.CLEAR_LINE, answer == old, String.format(Locale.ROOT, "%s to %s smoke %b: core %b, former %b", eye, point, smoke != null, answer, old));
    }

    void lines(ServerLevel level, Mob mob, FireLinesBase answer) {
        double[] old = FireLinesOld.lines(level, mob), now = answer.lines;
        boolean same = old.length == now.length;
        for (int i = 0; same && i < old.length; i++) same = Double.doubleToRawLongBits(old[i]) == Double.doubleToRawLongBits(now[i]);
        compared(Input.LINES, same, String.format(Locale.ROOT, "mob %d: core %s, former %s", mob.getId(), java.util.Arrays.toString(now),
                java.util.Arrays.toString(old)));
    }

    void standsIn(ServerLevel level, Mob mob, boolean answer) {
        boolean old = FireLinesOld.standsIn(level, mob);
        compared(Input.STANDS_IN, answer == old, String.format(Locale.ROOT, "mob %d: core %b, former %b", mob.getId(), answer, old));
    }

    boolean agrees() {
        long n = 0;
        for (long c : compared) n += c;
        return differ == 0 && n > 0;
    }

    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (long c : branches) if (c == 0) return false;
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
