package acup.ntmarms.fire;

import acup.ntmarms.BulletMotion;
import acup.ntmarms.Vec3d;

/**
 * A flame bullet's flight as the server flies it (FireStream.Shot's, the client's): its points a tick, followed on as
 * far as it is drawn, put back onto the server's places as they come, its end on a block, in water or on a living thing
 * (tested again as the bullet comes to it), and the line it is drawn on (its shooter's aim as it fired) clipped against
 * the blocks. The world (blocks, water, things, the game's time) is the version's ({@link World}).
 */
class FireShotFlight {
    /** Ticks of a flight followed at most. */
    static final int PATH = 200;
    /** How far a flight is bent toward the gun's muzzle: none past this many blocks flown. */
    static final float BEND = 2.5F;
    /** NTM's guard: ticks before a bullet can hit its own shooter (the flamethrowers' selfDamageDelay). */
    static final int SELF_GUARD = 20;

    /** A block a way met: where, its face (Direction's 3D value). */
    record Block(Vec3d at, int face) {
    }

    /** The version's world, as a flight meets it. */
    interface World {
        /** The way from a to b through the blocks' collision shapes (no fluids, not the passable): the block met or null. */
        Block clip(Vec3d a, Vec3d b);

        /** Whether the block at p holds water. */
        boolean water(Vec3d p);

        /**
         * Where the way from a to b first meets a thing the server's bullet hits (not {@code owner}; {@code first}: the
         * way's start may be inside one), null: none; the thing's id put in the flight's {@link #mob}.
         */
        Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f);

        /** The game's time (ticks). */
        long time();
    }

    // when NTM's bullet falls: after its move, or before it (then the way it has is the move it made, a fall short of the
    // next)
    private final BulletMotion ntm;
    // its flight as the server's: a point a tick (path[0] where first seen), ticks flown so far, ended (it hit, or
    // its life is out), the block it hit; its next move's heading, NTM's step a tick and fall; the client tick it was first
    // seen
    final double[] path;
    int steps;
    boolean over;
    Block hit;
    double mx, my, mz;
    final double mult, grav;
    long born;
    // done: its flight's end reached here (the ball no more drawn), its burst waiting for the server's bullet to go
    // (the server's places can still put it back on a flight that goes on: it flies on, drawn again)
    boolean done;
    // the server's last place of it seen (its client copy's interpolation target) and where on the flight that is
    double tx, ty, tz;
    int tk;
    // who fired it (not met by its own bullet until NTM's guard is out), and the living thing or other it meets
    // before a block (its id, -1: none) and where; that hit tested once more as the bullet comes to it
    int owner = -1, mob = -1;
    Vec3d mobAt;
    boolean rechecked;
    // drawn on its shooter's aim as it fired, not on its own way (its spread): from where it left the gun (qx..),
    // its tick's way on the aim (hx..: the motion's, mult times it a tick), how many ticks of that line are clipped
    // against the blocks (from -1: the gun) and where on it a block or water is met (ticks, MAX_VALUE: not yet)
    boolean aimed;
    double qx, qy, qz, hx, hy, hz;
    int qSteps = -1;
    float qEnd = Float.MAX_VALUE;
    // ticks out of the gun it was first seen (its line's ticks are its own plus this)
    int lead;
    // its drawn tick's way now (on the line; its own when not aimed)
    double lineVx, lineVy, lineVz;
    // ticks it is drawn behind its time (a jump of the server's word on its time taken over a few frames)
    float slip;
    /** Where it is this frame, its tick's way there. */
    double px, py, pz, vx, vy, vz;
    /** Its heading off the aim (a tick's way, as the motion), 0 when it is not known. */
    double dx, dy, dz;
    /** Where it is drawn from where it is, now (at): on the aim. */
    double cx, cy, cz;

    /**
     * First seen at {@code s} with the heading {@code m} (NTM's: {@code mult} times it a tick, {@code grav} its fall a
     * tick), {@code ticks} of life (its path that long, {@link #PATH} at most), at the client's tick {@code born}.
     */
    FireShotFlight(double sx, double sy, double sz, double mx, double my, double mz, double mult, double grav, int ticks, long born) {
        this(BulletMotion.ntm(), sx, sy, sz, mx, my, mz, mult, grav, ticks, born);
    }

    FireShotFlight(BulletMotion ntm, double sx, double sy, double sz, double mx, double my, double mz, double mult, double grav, int ticks, long born) {
        this.ntm = ntm;
        this.mult = mult;
        this.grav = grav;
        this.born = born;
        path = new double[3 * (Math.max(1, Math.min(PATH, ticks)) + 1)];
        path[0] = sx;
        path[1] = sy;
        path[2] = sz;
        px = sx;
        py = sy;
        pz = sz;
        this.mx = mx;
        this.my = ntm.nextMove(my, grav);
        this.mz = mz;
        // from where it left the gun on the server (a tick before it was first seen: path[0])
        tx = sx;
        ty = sy;
        tz = sz;
        qx = sx - mx * mult;
        qy = sy - my * mult;
        qz = sz - mz * mult;
    }

    // its line at tick k (-1: where it left the gun), as NTM flies it with no spread
    private Vec3d line(double k) {
        if (k <= -1) return new Vec3d(qx, qy, qz);
        double f = mult * (k + 1), g = mult * grav * Math.max(0, k * (k - 1) / 2 + k * ntm.fallsBefore());
        return new Vec3d(qx + hx * f, qy + hy * f - g, qz + hz * f);
    }

    /**
     * Where it is drawn {@code t} ticks after first seen: on its line, no further than where that meets a block
     * or water (its bullet flown on beside what the line meets: the line is not drawn into it).
     */
    Vec3d lineAt(World world, double t) {
        t += lead;
        while (qEnd == Float.MAX_VALUE && qSteps < (int) Math.floor(t) + 1 && qSteps + 1 < PATH) {
            Vec3d a = line(qSteps), b = line(qSteps + 1);
            Block h = world.clip(a, b);
            if (h != null) {
                double d = b.distanceTo(a);
                qEnd = (float) (qSteps + (d < 1e-6 ? 0 : h.at().distanceTo(a) / d));
                break;
            }
            if (world.water(b)) {
                qEnd = qSteps + 1;
                break;
            }
            qSteps++;
        }
        return line(Math.min(t, qEnd));
    }

    /**
     * A tick of its flight as NTM's EntityThrowableNT.tick flies it on the server: a clip of the tick's way through
     * the blocks' collision shapes (no fluids), the step, then its fall (on an NTM that falls first the fall of its next step; no drag in the air: MK4's 1). Into water it
     * ends (a flame).
     */
    void step(World world) {
        int i = steps * 3, j = i + 3;
        Vec3d a = new Vec3d(path[i], path[i + 1], path[i + 2]), b = a.add(mx * mult, my * mult, mz * mult);
        Block h = world.clip(a, b);
        if (h != null) {
            b = h.at();
            hit = h;
            over = true;
        }
        // a mob or a player in the way before it (NTM's test: their boxes 0.3 wider; the mod's: the models' parts'):
        // the server's bullet hits it there and is gone (no flame goes through), so the stream ends on it
        Vec3d m = world.meet(a, b, steps == 0, steps + 1 >= SELF_GUARD ? -1 : owner, this);
        if (m != null) {
            b = m;
            hit = null;
            mobAt = m;
            rechecked = false;
            over = true;
        }
        path[j] = b.x();
        path[j + 1] = b.y();
        path[j + 2] = b.z();
        steps++;
        my -= grav;
        if (j + 3 >= path.length || !over && world.water(b)) over = true;
    }

    /** Where it is {@code t} ticks after first seen (flown on as far as that), and its tick's way there. */
    void at(World world, float t) {
        // (3 ticks on: where it will hit is known before it does, its drawing put back onto it there)
        while (!over && steps < (int) t + 4) step(world);
        // the mob it was to hit, tested again in the last tick before it (it was 3 ticks off): gone from there, its
        // last step flown again
        if (mobAt != null && !rechecked && t >= steps - 1 && steps > 0) {
            rechecked = true;
            int i = (steps - 1) * 3;
            Vec3d a = new Vec3d(path[i], path[i + 1], path[i + 2]);
            Vec3d w = mobAt.subtract(a);
            double len = w.length();
            Vec3d b = len < 1e-6 ? mobAt : mobAt.add(w.scale(0.5 / len));
            Vec3d m = world.meet(a, b, steps == 1, steps >= SELF_GUARD ? -1 : owner, this);
            if (m == null) {
                steps--;
                my += grav;
                over = false;
                mob = -1;
                mobAt = null;
                while (!over && steps < (int) t + 4) step(world);
            } else {
                mobAt = m;
                int end = steps * 3;
                path[end] = m.x();
                path[end + 1] = m.y();
                path[end + 2] = m.z();
            }
        }
        int k = Math.min((int) Math.floor(t), steps);
        double f = k >= steps ? 0 : t - k;
        int i = k * 3, j = Math.min(steps, k + 1) * 3;
        px = path[i] + (path[j] - path[i]) * f;
        py = path[i + 1] + (path[j + 1] - path[i + 1]) * f;
        pz = path[i + 2] + (path[j + 2] - path[i + 2]) * f;
        if (steps > 0) {
            int a = Math.max(0, Math.min(k, steps - 1)) * 3;
            double wx = path[a + 3] - path[a], wy = path[a + 4] - path[a + 1], wz = path[a + 5] - path[a + 2];
            if (wx * wx + wy * wy + wz * wz > 1e-6) {
                vx = wx;
                vy = wy;
                vz = wz;
            }
        } else {
            vx = mx * mult;
            vy = my * mult;
            vz = mz * mult;
        }
        if (aimed) {
            Vec3d l = lineAt(world, t);
            cx = l.x() - px;
            cy = l.y() - py;
            cz = l.z() - pz;
            double on = Math.min(t + lead, qEnd);
            lineVx = hx * mult;
            lineVy = (hy - grav * Math.max(0, Math.floor(on) + ntm.fallsBefore())) * mult;
            lineVz = hz * mult;
        } else {
            cx = cy = cz = 0;
            lineVx = vx;
            lineVy = vy;
            lineVz = vz;
        }
    }

    /** Where it is {@code t} ticks after first seen, its flight followed no further than it is now (its end at most). */
    Vec3d point(World world, float t) {
        while (!over && steps < (int) t + 1) step(world);
        int k = Math.min((int) Math.floor(t), steps);
        double f = k >= steps ? 0 : t - k;
        int i = k * 3, j = Math.min(steps, k + 1) * 3;
        return new Vec3d(path[i] + (path[j] - path[i]) * f, path[i + 1] + (path[j + 1] - path[i + 1]) * f, path[i + 2] + (path[j + 2] - path[i + 2]) * f);
    }

    /**
     * A place of the server's bullet (its client copy's interpolation target, new each server tick it moved): the
     * flight followed through it. Off it (the client's copy took its motion from another tick than its place: a
     * packet early or late), the flight from the last place on as the server's: the heading that went from that
     * one to this one in so many ticks, its fall in them taken in, then on from this one.
     */
    void seen(World world, Vec3d t) {
        if (Math.abs(t.x() - tx) + Math.abs(t.y() - ty) + Math.abs(t.z() - tz) < 1e-4) return;
        double best = Double.MAX_VALUE;
        int at = -1;
        for (int k = tk; k <= tk + 6 && 3 * k + 2 < path.length; k++) {
            while (!over && steps < k) step(world);
            if (k > steps) break;
            double dx = path[3 * k] - t.x(), dy = path[3 * k + 1] - t.y(), dz = path[3 * k + 2] - t.z(), d = dx * dx + dy * dy + dz * dz;
            if (d < best) {
                best = d;
                at = k;
            }
        }
        if (at > tk && best < 0.02 * 0.02) {
            tk = at;
        } else {
            double gx = t.x() - tx, gy = t.y() - ty, gz = t.z() - tz;
            int n = Math.max(1, (int) Math.round(Math.sqrt(gx * gx + gy * gy + gz * gz) / Math.max(0.05, mult * Math.sqrt(mx * mx + my * my + mz * mz))));
            int k0 = tk, k1 = k0 + n;
            if (3 * k1 + 2 >= path.length) return;
            path[3 * k0] = tx;
            path[3 * k0 + 1] = ty;
            path[3 * k0 + 2] = tz;
            // the heading at the last place: what took it here in n ticks, falling grav a tick
            double hx = gx / (mult * n), hy = gy / (mult * n) + grav * (n - 1) / 2.0, hz = gz / (mult * n);
            for (int i = 1; i <= n; i++) {
                int j = 3 * (k0 + i);
                path[j] = path[j - 3] + hx * mult;
                path[j + 1] = path[j - 2] + hy * mult;
                path[j + 2] = path[j - 1] + hz * mult;
                hy -= grav;
            }
            path[3 * k1] = t.x();
            path[3 * k1 + 1] = t.y();
            path[3 * k1 + 2] = t.z();
            steps = k1;
            mx = hx;
            my = hy;
            mz = hz;
            over = 3 * (k1 + 1) >= path.length;
            hit = null;
            mob = -1;
            mobAt = null;
            done = false;
            tk = k1;
            qSteps = -1;
            qEnd = Float.MAX_VALUE;
        }
        tx = t.x();
        ty = t.y();
        tz = t.z();
        // drawn a tick or more off the server's: on its time again
        long now = world.time();
        if (Math.abs(now - born - tk) >= 2) {
            // (over a few frames: a jump of two ticks and more was a jump of up to 5 blocks along a gas stream)
            slip += now - tk - born;
            born = now - tk;
        }
    }

    /** At its flight's end now (it hit, or its life is out). */
    boolean ended(float t) {
        return over && t >= steps;
    }

    /** How far it is bent toward the gun's muzzle now: 1 at the gun, none past BEND blocks flown. */
    float bend() {
        // (path[0] is a tick out of the gun; a fast jet, the gas's, bends over its first two ticks' way)
        double fx = px - path[0], fy = py - path[1], fz = pz - path[2];
        float tick = (float) mult, d = (float) Math.sqrt(fx * fx + fy * fy + fz * fz) + tick, over = Math.max(BEND, 2F * tick);
        if (d >= over) return 0F;
        float x = d / over;
        return 1F - x * x * (3F - 2F * x);
    }
}
