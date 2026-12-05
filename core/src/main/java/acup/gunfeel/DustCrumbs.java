package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

/** Missing-texture dust selection and the render thread's hit diagnostics and tick cache. */
public final class DustCrumbs<L> {
    private static final Map<Object, Integer> HIT_NOTED = new HashMap<>(), NOTED = new HashMap<>();
    public static boolean noteHit(Object block) { return HIT_NOTED.merge(block, 1, Integer::sum) <= 5; }
    public static boolean note(Object block) { return NOTED.merge(block, 1, Integer::sum) <= 5; }

    public interface Staff<L> {
        boolean air(Object state);
        boolean noTexture(Object state);
        Object point(double x, double y, double z);
        Object state(L level, int x, int y, int z);
        /** An immutable position, comparable by coordinates, for a new nearest candidate and the tick cache. */
        Object position(int x, int y, int z);
        long tick(L level);
        Object crumbs(L level, Object pos, Object at, double dx, double dy, double dz);
        Object make(Object crumbs, L level, Object at, double vx, double vy, double vz);
        Object iron(L level, double x, double y, double z, double vx, double vy, double vz);
    }

    private final Staff<L> s;
    // where a block's crumbs were looked up this tick: an explosion makes a dozen at once
    private Object dustPos, dustCrumbs;
    private long dustTick = Long.MIN_VALUE;
    public DustCrumbs(Staff<L> staff) { s = staff; }

    public Object missingTextureCrumb(L level, Object state, double x, double y, double z, double vx, double vy, double vz) {
        if (s.air(state) || !s.noTexture(state)) return null;
        Object at = s.point(x, y, z);
        int cx = floor(x), cy = floor(y), cz = floor(z), px = 0, py = 0, pz = 0;
        Object pos = null;
        double best = Double.MAX_VALUE;
        // BlockPos.betweenClosed order: x advances first, then y, then z. Equal distances keep the first.
        for (int qz = cz - 1; qz <= cz + 1; qz++)
            for (int qy = cy - 1; qy <= cy + 1; qy++)
                for (int qx = cx - 1; qx <= cx + 1; qx++) {
                    if (s.state(level, qx, qy, qz) != state) continue;
                    // Vec3.atCenterOf(q).distanceToSqr(at): subtract coordinates, square, sum in order.
                    double dx = x - (qx + 0.5), dy = y - (qy + 0.5), dz = z - (qz + 0.5);
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < best) {
                        best = d;
                        px = qx; py = qy; pz = qz;
                        pos = s.position(qx, qy, qz);
                    }
                }
        Object crumbs = null;
        if (pos != null) {
            long tick = s.tick(level);
            if (tick == dustTick && pos.equals(dustPos)) crumbs = dustCrumbs;
            else {
                // Vec3.subtract is add of the negations, including signed zero.
                double dx = (px + 0.5) + -x, dy = (py + 0.5) + -y, dz = (pz + 0.5) + -z;
                if (dx * dx + dy * dy + dz * dz < 0.01) { dx = 0; dy = -1; dz = 0; }
                crumbs = s.crumbs(level, pos, at, dx, dy, dz);
                dustTick = tick; dustPos = pos; dustCrumbs = crumbs;
            }
        }
        if (crumbs != null) return s.make(crumbs, level, at, vx, vy, vz);
        return s.iron(level, x, y, z, vx, vy, vz);
    }

    private static int floor(double x) { int i = (int) x; return x < i ? i - 1 : i; }
}
