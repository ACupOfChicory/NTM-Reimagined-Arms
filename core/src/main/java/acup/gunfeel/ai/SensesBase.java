package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import acup.gunfeel.smoke.SmokeCloudSet;

/**
 * Whether a mob sees a target now: within its range and field of view (around where its head looks), and a line from
 * its eyes to the target's head, chest or legs that no hiding block crosses (glass, bars and fences do not hide; leaves
 * and grass veil it some way, {@link #VEIL}) and no thick smoke ({@link SmokeCloudSet#opticalDepth} past 3, about 5% let
 * through); and which of the three it sees (it aims at what it sees). How long it takes to notice: the distance, the
 * corner of the eye, the veil, the target lying, crouching or running. Nothing else: no light level yet. One close
 * by ({@link #NEAR}) is noticed out of its field of view too, behind its back, more slowly ({@link #BEHIND}). Server
 * thread (its scratch below is shared).
 */
public final class SensesBase {
    /** the middle of the field of view, where a target is noticed fastest: 30 degrees off the look */
    private static final double COS_CENTRE = Math.cos(Math.toRadians(30));
    private static final float SMOKE_DEPTH = 3F;
    /** the points looked at, as parts of the target's height: head, chest, legs */
    private static final double[] POINTS = {0.9, 0.55, 0.2};
    /** the parts of a target a look sees: bits of {@link #parts} */
    public static final int HEAD = 1, CHEST = 2, LEGS = 4, WHOLE = 7;
    private static final int[] PART = {HEAD, CHEST, LEGS};
    /** the order a look that wants only whether it sees tries them: chest, head, legs (the chest the likeliest) */
    private static final int[] FIRST = {1, 0, 2};
    /** the parts the last {@link #look} that saw its target saw (server thread) */
    public static int parts;

    /**
     * Leaves and grass veil a target (VoxelRay.veil, the live world's marks): seen through a veil this thick (in blocks
     * of leaves) it would be noticed never; past MAX_VEIL it is not seen at all (the owner's word: a player is seen
     * through about 8 blocks of leaves, no more). Behind a veil it takes longer to notice, as the share let through.
     */
    public static final double VEIL = 9, MAX_VEIL = 8.5;
    /** grass, block for block, as a share of leaves (Sight) */
    public static final double GRASS = Sight.GRASS;
    /**
     * One this close, blocks between its box and the mob's, is noticed wherever the mob looks (a rustle, a shadow at its
     * back): the stands had a squad stand 1.1 blocks before two silent foes, its back to them, 1600 ticks
     */
    public static final double NEAR = 1.5;
    /**
     * the time to notice one at its back, as a share of its time straight ahead; a player crouching still there, so
     * much longer (one may still creep up behind)
     */
    public static final double BEHIND = 1.5, CREEPING = 3;
    /** slower than this (blocks over its last tick) one keeps still */
    public static final double STILL_PACE = 0.01;

    /** the time to notice one lying, crouching, running, as a share of the time for one standing or walking */
    public static final double LYING = 1.75, CROUCHING = 1.3, RUNNING = 0.75;
    /** faster than this (blocks over its last tick) a mob runs: a player walks at 0.216 */
    public static final double RUN_PACE = 0.25;
    /** a veil this thin or thinner is no hiding (Sight) */
    public static final double PLAIN = Sight.PLAIN;

    /**
     * One looked for (AiEntry.primed: going into a room after its grenade, a foe in it): no slower in the corner of the
     * eye, PRIMED_SHARE of the time straight ahead, PRIMED_MIN ticks at least (about the quarter second a man takes)
     */
    public static final double PRIMED_SHARE = 0.5;
    public static final int PRIMED_MIN = 5;

    // for /armsai info: rays cast and time on them
    public static long rays, looks, nanos;

    // scratch of the server thread: a look's eye, view, point and the boxes, a target's step; look never re-enters
    private static final double[] EYE = new double[3], VIEW = new double[3], AT = new double[3], STEP = new double[3];
    private static final double[] BOX_A = new double[6], BOX_B = new double[6];
    private static final AiLeanBase.Vec3Maker<double[]> EYE_AT = (x, y, z) -> put(EYE, x, y, z);
    private static final AiLeanBase.Vec3Maker<double[]> POINT_AT = (x, y, z) -> put(AT, x, y, z);

    private SensesBase() {
    }

    private static double[] put(double[] out, double x, double y, double z) {
        out[0] = x;
        out[1] = y;
        out[2] = z;
        return out;
    }

    /** in plain sight along the line (Sight.plain) */
    public static boolean plain(VoxelRay.Source voxels, double x0, double y0, double z0, double x1, double y1, double z1) {
        return Sight.plain(voxels, x0, y0, z0, x1, y1, z1);
    }

    /** how its bearing moves the time to notice it: lying or crouching longer, running shorter */
    public static double bearing(Body target) {
        double k = target.lying() ? LYING : target.crouching() ? CROUCHING : 1;
        double[] mv = STEP;
        target.lastSpeed(mv);
        if (target.sprinting() || mv[0] * mv[0] + mv[2] * mv[2] > RUN_PACE * RUN_PACE) k *= RUNNING;
        return k;
    }

    /**
     * -1: not seen; else the ticks it takes to notice the target from here. With whole false (a target it does not
     * aim at) it stops at the first part it sees, and {@link #parts} holds just that one: three rays at each of fifty
     * foes every look cost a hundred AI mobs 4.7 ms a tick (KT5). Primed: one looked for (field of view, rays, veil,
     * bearing as ever). Its eye and the target's parts where a lean round a corner has them (AiLeanBase, lean's staff).
     */
    public static int look(VoxelRay.Source voxels, @Nullable SmokeCloudSet<?> smoke, AiLeanBase.Staff lean, Body mob, Body target, AiProfile p,
            boolean whole, boolean primed) {
        long t0 = System.nanoTime();
        looks++;
        try {
            double[] eye = AiLeanBase.eye(lean, mob, EYE_AT);
            if (eye == null) {
                eye = EYE;
                mob.eye(eye);
            }
            double h = target.bbHeight();
            boolean leaned = AiLeanBase.frac(lean, target) != 0F;
            double dx = target.x() - eye[0], dz = target.z() - eye[2], dy = target.y() + h * 0.6 - eye[1];
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > p.viewRange() * p.viewRange() || d2 < 1e-6) {
                parts = WHOLE;
                return d2 < 1e-6 ? p.reaction() : -1;
            }
            double d = Math.sqrt(d2);
            double[] view = VIEW;
            mob.view(1F, view);
            double cos = (dx * view[0] + dy * view[1] + dz * view[2]) / d;
            boolean behind = cos < p.cosHalfFov();
            if (behind && !near(mob, target)) return -1;
            boolean smoky = smoke != null && !smoke.isEmpty();
            int seen = 0;
            double thinnest = MAX_VEIL;
            for (int k = 0; k < POINTS.length; k++) {
                int i = whole ? k : FIRST[k];
                if (!whole && seen != 0) break;
                double[] at = leaned ? AiLeanBase.point(lean, target, h * POINTS[i], POINT_AT) : put(AT, target.x(), target.y() + h * POINTS[i], target.z());
                rays++;
                double v = VoxelRay.veil(voxels, eye[0], eye[1], eye[2], at[0], at[1], at[2], GRASS, MAX_VEIL);
                if (v < 0) continue;
                if (smoky && smoke.opticalDepth(eye[0], eye[1], eye[2], at[0], at[1], at[2]) > SMOKE_DEPTH) continue;
                seen |= PART[i];
                thinnest = Math.min(thinnest, v);
            }
            if (seen == 0) return -1;
            parts = seen;
            int t = behind ? (int) Math.ceil(p.reactionTicks(d, false) * (creeping(target) ? CREEPING : BEHIND))
                    : primed ? (int) Math.round(p.reactionTicks(d, false) * PRIMED_SHARE) : p.reactionTicks(d, cos < COS_CENTRE);
            double k = bearing(target) / (1 - thinnest / VEIL);
            // a line that grazes a block of grass is no veil
            int n = Math.abs(k - 1) < 1e-3 ? t : (int) Math.ceil(t * k);
            // (one looked for: its least after all, one running too)
            return primed && !behind ? Math.max(PRIMED_MIN, n) : n;
        } finally {
            nanos += System.nanoTime() - t0;
        }
    }

    /** whether the target's box is within {@link #NEAR} of the mob's */
    public static boolean near(Body mob, Body target) {
        double[] a = BOX_A, b = BOX_B;
        mob.box(a);
        target.box(b);
        double dx = Math.max(0, Math.max(a[0] - b[3], b[0] - a[3])), dy = Math.max(0, Math.max(a[1] - b[4], b[1] - a[4])),
                dz = Math.max(0, Math.max(a[2] - b[5], b[2] - a[5]));
        return dx * dx + dy * dy + dz * dz <= NEAR * NEAR;
    }

    /** a player crouching and keeping still: one creeping up */
    public static boolean creeping(Body target) {
        if (!target.player() || !target.crouching()) return false;
        double[] mv = STEP;
        target.lastSpeed(mv);
        return mv[0] * mv[0] + mv[2] * mv[2] < STILL_PACE * STILL_PACE;
    }

    /** whether a point is in plain sight from the eye (blocks, a veil past {@link #PLAIN} and smoke only, no field of view) */
    public static boolean clearLine(VoxelRay.Source voxels, @Nullable SmokeCloudSet<?> smoke, double ex, double ey, double ez, double px, double py,
            double pz) {
        rays++;
        if (!plain(voxels, ex, ey, ez, px, py, pz)) return false;
        return smoke == null || smoke.isEmpty() || smoke.opticalDepth(ex, ey, ez, px, py, pz) <= SMOKE_DEPTH;
    }

    public static String info() {
        return String.format(java.util.Locale.ROOT, "looks %d, rays %d, %.1f us a look", looks, rays,
                looks == 0 ? 0 : nanos / 1000.0 / looks);
    }
}
