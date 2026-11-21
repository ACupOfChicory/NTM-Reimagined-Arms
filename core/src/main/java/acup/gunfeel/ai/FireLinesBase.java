package acup.gunfeel.ai;

import java.util.Arrays;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;

/**
 * A path's step costs more across the line of fire of one of its own: a mob that runs keeps out of its friends' shots
 * (a friend holds fire while it is in the line: AiGunner, AiBots.friendInLine). The lines are its own side's AI mobs'
 * that are firing, from the eye to where they aim, taken anew on the server thread before each search ({@link #now});
 * the search reads them on any thread.
 */
public final class FireLinesBase implements PathSearch.Cost {
    /** what a step in a friend's line costs on top of its length (a step in the open: ExposureCost.SEEN) */
    public static final float CROSS = 3F;
    /**
     * a cell is in a line this near it across at the shooter, blocks, widening as the friend's own check does
     * (AiBots.crosses: its box grown by 0.3 and CLEAR_CONE a block out, the box's half width 0.3), and the line within
     * its height there (grown the same)
     */
    public static final double HALF = 0.3, GROW = 0.3, NEAR = HALF + GROW, HEIGHT = 1.8;
    public static final double WIDEN = Math.tan(Math.toRadians(AiGunnerBase.CLEAR_CONE));
    /** the friend's check looks a block past the aim */
    public static final double PAST = 1.0;
    /** friends this far off at most, blocks */
    public static final double REACH = 48;

    /** x0, y0, z0, x1, y1, z1 a line */
    final double[] lines;
    /** whose they are, to take them anew (server thread only); none for a fixed set */
    private final @Nullable Object level;
    private final @Nullable Body mob;
    private final AiLeanBase.@Nullable Staff lean;

    // the server thread's eye of a friend, as AiLeanBase gives it; lines never re-enters
    private static final double[] EYE = new double[3];
    private static final AiLeanBase.Vec3Maker<double[]> EYE_AT = (x, y, z) -> {
        EYE[0] = x;
        EYE[1] = y;
        EYE[2] = z;
        return EYE;
    };

    /** a fixed set of lines (the tests) */
    public FireLinesBase(double[] lines) {
        this(lines, null, null, null);
    }

    private FireLinesBase(double[] lines, @Nullable Object level, @Nullable Body mob, AiLeanBase.@Nullable Staff lean) {
        this.lines = lines;
        this.level = level;
        this.mob = mob;
        this.lean = lean;
    }

    /** its own side's lines of fire, taken anew before each search (none now: none yet); lean: whose eyes a lean moves */
    public static PathSearch.Cost of(AiLeanBase.Staff lean, Object level, Body mob) {
        return new FireLinesBase(lines(lean, level, mob), level, mob, lean);
    }

    @Override
    public PathSearch.Cost now() {
        return level == null || mob.removed() ? this : new FireLinesBase(lines(lean, level, mob), level, mob, lean);
    }

    /** it stands in a line of fire of one of its own now (the stands) */
    public static boolean standsIn(AiLeanBase.Staff lean, Object level, Body mob) {
        double[] l = lines(lean, level, mob);
        for (int i = 0; i < l.length; i += 6)
            if (near(l, i, mob.x(), mob.y(), mob.z())) return true;
        return false;
    }

    /** x0, y0, z0, x1, y1, z1 a line: its own side's AI mobs near that fire, from the eye to the aim */
    private static double[] lines(AiLeanBase.Staff lean, Object level, Body mob) {
        double[] out = new double[0];
        int n = 0;
        for (AiBotBase b : AiBotsBase.bots(level)) {
            Body m = b.body;
            if (m == mob || m.removed() || !m.alive() || !AiTeamsBase.own(mob, m) || distanceToSqr(m, mob) > REACH * REACH) continue;
            AiGunnerBase g = b.gunner();
            // its aim while its mind wants the trigger down (AiGunner.firingAt)
            if (!g.wantFire || !g.hasAim) continue;
            double[] eye = AiLeanBase.eye(lean, m, EYE_AT);
            if (eye == null) {
                eye = EYE;
                m.eye(eye);
            }
            if (out.length < (n + 1) * 6) out = Arrays.copyOf(out, Math.max(12, out.length * 2));
            out[n * 6] = eye[0];
            out[n * 6 + 1] = eye[1];
            out[n * 6 + 2] = eye[2];
            out[n * 6 + 3] = g.aimX;
            out[n * 6 + 4] = g.aimY;
            out[n * 6 + 5] = g.aimZ;
            n++;
        }
        return Arrays.copyOf(out, n * 6);
    }

    /** the game's Entity.distanceToSqr(Entity): a's position less b's, squared and summed in its order */
    static double distanceToSqr(Body a, Body b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    public float extra(int x, int y, int z) {
        double px = x + 0.5, pz = z + 0.5;
        for (int i = 0; i < lines.length; i += 6)
            if (near(lines, i, px, y, pz)) return CROSS;
        return 0F;
    }

    /**
     * A mob standing here (its feet at y, the cell's middle px, pz) is in line i: the line (to a block past the aim)
     * comes within its reach across, NEAR at the shooter widening by WIDEN a block, at a height within its body there
     */
    public static boolean near(double[] l, int i, double px, double y, double pz) {
        double ax = l[i], ay = l[i + 1], az = l[i + 2];
        double dx = l[i + 3] - ax, dy = l[i + 4] - ay, dz = l[i + 5] - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) return false;
        // a block past the aim, as the friend's own check
        double s = (len + PAST) / len;
        dx *= s;
        dy *= s;
        dz *= s;
        double len2 = dx * dx + dz * dz;
        double t = len2 < 1e-9 ? 0 : Math.clamp(((px - ax) * dx + (pz - az) * dz) / len2, 0, 1);
        double cx = ax + dx * t - px, cz = az + dz * t - pz, h = ay + dy * t - y;
        double reach = NEAR + WIDEN * t * len * s;
        double grown = reach - HALF;
        return cx * cx + cz * cz <= reach * reach && h >= -grown && h <= HEIGHT + grown;
    }
}
