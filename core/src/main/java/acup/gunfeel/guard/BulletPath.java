package acup.gunfeel.guard;

import java.util.Arrays;

import acup.gunfeel.Vec3d;

/**
 * The way a player's bullet flew on the server, a piece a tick, as the server found it: cut by the blocks it did not go
 * through and by water. A hit its client reports is taken only at a point of this way.
 */
public final class BulletPath {
    /** the ticks kept */
    public static final int TICKS = 20;

    /** a reported point: on the way; not on it so far, but the bullet, behind its client after a bounce, may still come there; off it */
    public enum At {
        ON, AHEAD, OFF
    }

    // from and to of tick t at (t % TICKS) * 6; made with the first piece
    private double[] pieces;
    private int[] ticks;
    private int last, cuts;

    /** the bullet's tick {@code tick} (1 the first) went from {@code from} to {@code to}; {@code cut}: a block ended it before its time */
    public void add(int tick, Vec3d from, Vec3d to, boolean cut) {
        if (pieces == null) {
            pieces = new double[TICKS * 6];
            ticks = new int[TICKS];
            Arrays.fill(ticks, -1);
        }
        int i = Math.floorMod(tick, TICKS), o = i * 6;
        ticks[i] = tick;
        pieces[o] = from.x();
        pieces[o + 1] = from.y();
        pieces[o + 2] = from.z();
        pieces[o + 3] = to.x();
        pieces[o + 4] = to.y();
        pieces[o + 5] = to.z();
        last = tick;
        if (cut) cuts++;
    }

    /** how many of its ticks a block has cut: bounces, and the end if a block was it */
    public int cuts() {
        return cuts;
    }

    /**
     * Is the point where the bullet was at {@code age} ticks from its start, within {@code margin}. The tick of that age
     * and the one before count (they meet there). The client's bullet bounces and flies on at once, the server's only
     * with its next tick: for each bounce so far a later tick counts too.
     */
    public At at(Vec3d p, float age, double margin) {
        int k = Math.max(1, (int) Math.ceil(age - 1e-3)), to = k + cuts;
        if (pieces != null) for (int t = k - 1; t <= to && t <= last; t++) if (t > 0 && near(p, t, margin)) return At.ON;
        return to > last ? At.AHEAD : At.OFF;
    }

    private boolean near(Vec3d p, int tick, double margin) {
        int i = Math.floorMod(tick, TICKS), o = i * 6;
        if (ticks[i] != tick) return false;
        double ax = pieces[o], ay = pieces[o + 1], az = pieces[o + 2];
        double dx = pieces[o + 3] - ax, dy = pieces[o + 4] - ay, dz = pieces[o + 5] - az;
        double px = p.x() - ax, py = p.y() - ay, pz = p.z() - az, len = dx * dx + dy * dy + dz * dz;
        double k = len > 0 ? Math.clamp((px * dx + py * dy + pz * dz) / len, 0.0, 1.0) : 0;
        double x = px - dx * k, y = py - dy * k, z = pz - dz * k;
        return x * x + y * y + z * z <= margin * margin;
    }
}
