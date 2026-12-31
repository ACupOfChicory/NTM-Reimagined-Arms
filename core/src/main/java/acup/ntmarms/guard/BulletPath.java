package acup.ntmarms.guard;

import java.util.Arrays;

import acup.ntmarms.Vec3d;

/**
 * The way a player's bullet flew on the server, piece after piece, as the server found it: cut by the blocks it did not
 * go through and by water. A tick is one piece, and one more for each block the bullet lived on after in it (BulletRest).
 * A hit its client reports is taken only at a point of this way.
 */
public final class BulletPath {
    /** the pieces kept: a tick of the most bounces (BulletRest.MOST) and the one before it, or as many ticks without */
    static final int PIECES = 40;

    /** a reported point: on the way; not on it so far, but the rest of the tick after a block is still to be flown; off it */
    public enum At {
        ON, AHEAD, OFF
    }

    // from and to of piece n at (n % PIECES) * 6, and its tick; made with the first piece, longer as they come
    private double[] pieces;
    private int[] ticks;
    private int count, cuts;
    private boolean cut;

    /** a piece of the bullet's tick {@code tick} (1 the first), {@code from} to {@code to}; {@code cut}: a block ended it before its time */
    public void add(int tick, Vec3d from, Vec3d to, boolean cut) {
        if (pieces == null) {
            pieces = new double[8 * 6];
            ticks = new int[8];
        } else if (count == ticks.length && count < PIECES) {
            int n = Math.min(PIECES, count * 2);
            pieces = Arrays.copyOf(pieces, n * 6);
            ticks = Arrays.copyOf(ticks, n);
        }
        int i = count++ % ticks.length, o = i * 6;
        ticks[i] = tick;
        pieces[o] = from.x();
        pieces[o + 1] = from.y();
        pieces[o + 2] = from.z();
        pieces[o + 3] = to.x();
        pieces[o + 4] = to.y();
        pieces[o + 5] = to.z();
        this.cut = cut;
        if (cut) cuts++;
    }

    /** how many of its pieces a block has cut: bounces, and the end if a block was it */
    public int cuts() {
        return cuts;
    }

    /**
     * Is the point where the bullet was at {@code age} ticks from its start, within {@code margin}. The tick of that age
     * and the one before count (they meet there), with every piece of them.
     */
    public At at(Vec3d p, float age, double margin) {
        int k = Math.max(1, (int) Math.ceil(age - 1e-3)), last = 0;
        for (int n = count - 1; n >= 0 && n >= count - ticks.length; n--) {
            int tick = ticks[n % ticks.length];
            if (tick < k - 1) break;
            if (n == count - 1) last = tick;
            if (tick <= k && near(p, n % ticks.length * 6, margin)) return At.ON;
        }
        return last < k || last == k && cut ? At.AHEAD : At.OFF;
    }

    /** the point of the pieces looked at by {@link #at} nearest to {@code p}: where the bullet was, not where it is said to have been */
    public Vec3d nearest(Vec3d p, float age) {
        int k = Math.max(1, (int) Math.ceil(age - 1e-3));
        Vec3d best = p;
        double least = Double.POSITIVE_INFINITY;
        for (int n = count - 1; n >= 0 && n >= count - ticks.length; n--) {
            int tick = ticks[n % ticks.length];
            if (tick < k - 1) break;
            if (tick > k) continue;
            Vec3d q = on(p, n % ticks.length * 6);
            double d = q.subtract(p).lengthSqr();
            if (d < least) {
                least = d;
                best = q;
            }
        }
        return best;
    }

    private boolean near(Vec3d p, int o, double margin) {
        return on(p, o).subtract(p).lengthSqr() <= margin * margin;
    }

    // the point of the piece nearest to p
    private Vec3d on(Vec3d p, int o) {
        double ax = pieces[o], ay = pieces[o + 1], az = pieces[o + 2];
        double dx = pieces[o + 3] - ax, dy = pieces[o + 4] - ay, dz = pieces[o + 5] - az;
        double px = p.x() - ax, py = p.y() - ay, pz = p.z() - az, len = dx * dx + dy * dy + dz * dz;
        double k = len > 0 ? Math.clamp((px * dx + py * dy + pz * dz) / len, 0.0, 1.0) : 0;
        return new Vec3d(ax + dx * k, ay + dy * k, az + dz * k);
    }
}
