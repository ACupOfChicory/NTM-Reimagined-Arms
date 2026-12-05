package acup.gunfeel.fire;

import acup.gunfeel.GameMath;
import acup.gunfeel.Vec3d;

/**
 * A shooter's yaw, pitch and eyes at each client tick's end (its own player: what it sent the server then), and
 * how many ticks the server's are behind them: found off its bullets, each one's heading against the aims a tick
 * at a time back (the one it is nearest; while it turns, a bullet's spread a bit off it), their median.
 */
final class FireAim {
    /** Client ticks of a shooter's aim and eyes kept. */
    static final int AIMS = 12;
    /** Ticks back its bullets' aim is looked for (the server behind the client: a tick or two here, more with a ping). */
    static final float LAG_MOST = 8F;
    /** Its lags found off bullets kept (their median is the lag). */
    static final int LAGS = 15;

    final long[] tick = new long[AIMS];
    final float[] yaw = new float[AIMS], pitch = new float[AIMS];
    final double[] ex = new double[AIMS], ey = new double[AIMS], ez = new double[AIMS];
    // kept, the newest's index
    int n, head = -1;
    final float[] lags = new float[LAGS];
    int nLag, iLag;
    float lag = 1F;
    // the gun's offset off its eyes in the aim's frame (side, up, on: NTM's), a running mean of its bullets'; none yet
    double sx, sy, sz;
    boolean offKnown;
    long lastFired = Long.MIN_VALUE;

    void put(long t, float y, float p, double eyeX, double eyeY, double eyeZ) {
        if (head >= 0 && tick[head] == t) {
            yaw[head] = y;
            pitch[head] = p;
            ex[head] = eyeX;
            ey[head] = eyeY;
            ez[head] = eyeZ;
            return;
        }
        head = (head + 1) % AIMS;
        tick[head] = t;
        yaw[head] = y;
        pitch[head] = p;
        ex[head] = eyeX;
        ey[head] = eyeY;
        ez[head] = eyeZ;
        if (n < AIMS) n++;
    }

    // the two kept either side of tick t and how far between (clamped to the oldest and the newest): {i, j, f}
    private final double[] pick = new double[3];

    private double[] around(double t) {
        int j = head;
        for (int k = 0; k < n; k++) {
            int i = Math.floorMod(head - k, AIMS);
            if (tick[i] <= t) {
                if (i == head) {
                    pick[0] = pick[1] = i;
                    pick[2] = 0;
                } else {
                    pick[0] = i;
                    pick[1] = j;
                    pick[2] = Math.max(0, Math.min(1, (t - tick[i]) / Math.max(1, tick[j] - tick[i])));
                }
                return pick;
            }
            j = i;
        }
        pick[0] = pick[1] = j;
        pick[2] = 0;
        return pick;
    }

    float yawAt(double t) {
        double[] a = around(t);
        return GameMath.rotLerp((float) a[2], yaw[(int) a[0]], yaw[(int) a[1]]);
    }

    float pitchAt(double t) {
        double[] a = around(t);
        return (float) (pitch[(int) a[0]] + (pitch[(int) a[1]] - pitch[(int) a[0]]) * a[2]);
    }

    private final double[] way = new double[3];

    Vec3d dir(double t) {
        GameMath.direction(pitchAt(t), yawAt(t), way);
        return new Vec3d(way[0], way[1], way[2]);
    }

    Vec3d eye(double t) {
        double[] a = around(t);
        int i = (int) a[0], j = (int) a[1];
        double f = a[2];
        return new Vec3d(ex[i] + (ex[j] - ex[i]) * f, ey[i] + (ey[j] - ey[i]) * f, ez[i] + (ez[j] - ez[i]) * f);
    }

    /**
     * The tick a bullet first seen at {@code born} heading (ux, uy, uz) was fired at as its aim goes: its own lag
     * found and kept when the aims back then differ by more than its spread could (a turn), the median's used.
     */
    double fired(long born, double ux, double uy, double uz, float spread) {
        lastFired = born;
        Vec3d now = dir(born);
        double best = Double.MAX_VALUE, span = 0;
        float at = lag;
        for (float l = 0F; l <= LAG_MOST; l += 0.5F) {
            Vec3d d = dir(born - l);
            double miss = 1 - (d.x() * ux + d.y() * uy + d.z() * uz);
            if (miss < best) {
                best = miss;
                at = l;
            }
            span = Math.max(span, 1 - d.dot(now));
        }
        // (1 - cos: half the angle squared)
        double turn = Math.max(0.03, 4 * spread);
        if (span > turn * turn / 2) {
            lags[iLag] = at;
            iLag = (iLag + 1) % LAGS;
            if (nLag < LAGS) nLag++;
            if (nLag >= 3) {
                float[] c = java.util.Arrays.copyOf(lags, nLag);
                java.util.Arrays.sort(c);
                lag = c[nLag / 2];
            }
        }
        return born - (double) lag;
    }

    /** How many ticks out of the gun the last bullet given to origin was first seen (most: none). */
    int lastLead;
    private int leadsOnEnd;

    /**
     * Where a bullet fired at tick {@code t} left the gun: the eyes then and the gun's offset off them (its mean,
     * this bullet's, from where it was seen ({@code bx..}), taken in).
     */
    Vec3d origin(double t, double bx, double by, double bz, double mx, double my, double mz, double mult) {
        Vec3d e = eye(t);
        float y = yawAt(t) * (float) (Math.PI / 180), p = pitchAt(t) * (float) (Math.PI / 180);
        // into the aim's frame (NTM's offset: (side, up, on) turned by -pitch about x, then -yaw about y), as if it
        // was first seen k ticks out of the gun (none: it is known from its first tick here, where it is put as it
        // leaves the gun, the stand's bullets all at the very same place; one or more if its first ticks here were
        // missed: then its spread k ticks' way off the line would put its line aside, a gas stream's by some 0.1 of
        // a block): the k that puts it as far on from the eyes as the bullets before it (the first: none). Three on
        // end that way say the first was not as most are: those are then the gun's.
        Vec3d own = null;
        int lead = 0;
        double best = Double.MAX_VALUE;
        for (int k = 0; k <= 3; k++) {
            Vec3d o = xRot(yRot(new Vec3d(bx - mx * mult * k - e.x(), by - my * mult * k - e.y(), bz - mz * mult * k - e.z()), y), p);
            double miss = offKnown ? Math.abs(o.z() - sz) : k;
            if (miss < best) {
                best = miss;
                own = o;
                lead = k;
            }
        }
        if (lead != 0 && lead == lastLead && ++leadsOnEnd >= 3) {
            own = own.add(xRot(yRot(new Vec3d(mx * mult * lead, my * mult * lead, mz * mult * lead), y), p));
            lead = 0;
            offKnown = false;
        }
        if (lead == 0 || lead != lastLead) leadsOnEnd = lead == 0 ? 0 : 1;
        lastLead = lead;
        if (!offKnown || own.distanceToSqr(sx, sy, sz) > 4) {
            sx = own.x();
            sy = own.y();
            sz = own.z();
            offKnown = true;
        } else {
            sx += (own.x() - sx) * 0.2;
            sy += (own.y() - sy) * 0.2;
            sz += (own.z() - sz) * 0.2;
        }
        return e.add(yRot(xRot(new Vec3d(sx, sy, sz), -p), -y));
    }

    // Vec3.xRot, Vec3.yRot: turned about x, y by the angle (radians), on Mth's table
    private static Vec3d xRot(Vec3d v, float a) {
        float cos = GameMath.cos(a), sin = GameMath.sin(a);
        return new Vec3d(v.x(), v.y() * cos + v.z() * sin, v.z() * cos - v.y() * sin);
    }

    private static Vec3d yRot(Vec3d v, float a) {
        float cos = GameMath.cos(a), sin = GameMath.sin(a);
        return new Vec3d(v.x() * cos + v.z() * sin, v.y(), v.z() * cos - v.x() * sin);
    }
}
