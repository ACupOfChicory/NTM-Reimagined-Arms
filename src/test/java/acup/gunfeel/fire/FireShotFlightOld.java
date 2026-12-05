package acup.gunfeel.fire;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FireStream.Shot's flight as it was on 26.2 (Vec3, BlockHitResult): FireShotFlightCoreTest's reference. Its world's
 * calls (PassableClip, the water, FireStream.meet, the game's time) the test's; its constructor's flight part as the
 * Shot's was, from numbers in place of NTM's bullet.
 */
final class FireShotFlightOld {
    interface Clip {
        BlockHitResult clip(Vec3 a, Vec3 b);
    }

    interface Meet {
        Vec3 meet(Vec3 a, Vec3 b, boolean first, int owner, FireShotFlightOld s);
    }

    static Clip CLIP;
    static java.util.function.Predicate<Vec3> WATER;
    static Meet MEET;
    static java.util.function.LongSupplier TIME;
    static final int PATH = 200;
    static final float BEND = 2.5F;
    private static final int SELF_GUARD = 20;

    double px, py, pz, vx, vy, vz;
    final double[] path;
    int steps;
    boolean over;
    BlockHitResult hit;
    double mx, my, mz;
    final double mult, grav;
    long born;
    boolean done;
    double tx, ty, tz;
    int tk;
    int owner = -1, mob = -1;
    Vec3 mobAt;
    boolean rechecked;
    boolean aimed;
    double qx, qy, qz, hx, hy, hz;
    int qSteps = -1;
    float qEnd = Float.MAX_VALUE;
    int lead;
    double lineVx, lineVy, lineVz;
    float slip;

    // (Shot's constructor's flight part)
    FireShotFlightOld(double sx, double sy, double sz, double mx, double my, double mz, double mult, double grav, int expires, long born) {
        px = sx;
        py = sy;
        pz = sz;
        this.born = born;
        this.mult = mult;
        this.grav = grav;
        path = new double[3 * (Math.max(1, Math.min(PATH, expires)) + 1)];
        path[0] = sx;
        path[1] = sy;
        path[2] = sz;
        this.mx = mx;
        this.my = my;
        this.mz = mz;
        tx = sx;
        ty = sy;
        tz = sz;
        qx = sx - mx * mult;
        qy = sy - my * mult;
        qz = sz - mz * mult;
    }

    /** Its heading off the aim (a tick's way, as the motion), 0 when it is not known. */
    double dx, dy, dz;
    /** Where it is drawn from where it is, now (at): on the aim. */
    double cx, cy, cz;

    // its line at tick k (-1: where it left the gun), as NTM flies it (its step, then its fall) with no spread
    private Vec3 line(double k) {
        if (k <= -1) return new Vec3(qx, qy, qz);
        double f = mult * (k + 1), g = mult * grav * Math.max(0, k * (k - 1) / 2);
        return new Vec3(qx + hx * f, qy + hy * f - g, qz + hz * f);
    }

    /**
     * Where it is drawn {@code t} ticks after first seen: on its line, no further than where that meets a block
     * or water (its bullet flown on beside what the line meets: the line is not drawn into it).
     */
    Vec3 lineAt(Object level, double t) {
        t += lead;
        while (qEnd == Float.MAX_VALUE && qSteps < (int) Math.floor(t) + 1 && qSteps + 1 < PATH) {
            Vec3 a = line(qSteps), b = line(qSteps + 1);
            BlockHitResult h = CLIP.clip(a, b);
            if (h.getType() == HitResult.Type.BLOCK) {
                double d = b.distanceTo(a);
                qEnd = (float) (qSteps + (d < 1e-6 ? 0 : h.getLocation().distanceTo(a) / d));
                break;
            }
            if (WATER.test(b)) {
                qEnd = qSteps + 1;
                break;
            }
            qSteps++;
        }
        return line(Math.min(t, qEnd));
    }

    /**
     * A tick of its flight as NTM's EntityThrowableNT.tick flies it on the server: a clip of the tick's way through
     * the blocks' collision shapes (no fluids), the step, then its fall (no drag in the air: MK4's 1). Into water it
     * ends (a flame).
     */
    void step(Object level) {
        int i = steps * 3, j = i + 3;
        Vec3 a = new Vec3(path[i], path[i + 1], path[i + 2]), b = a.add(mx * mult, my * mult, mz * mult);
        BlockHitResult h = CLIP.clip(a, b);
        if (h.getType() == HitResult.Type.BLOCK) {
            b = h.getLocation();
            hit = h;
            over = true;
        }
        // a mob or a player in the way before it (NTM's test: their boxes 0.3 wider; the mod's: the models' parts'):
        // the server's bullet hits it there and is gone (no flame goes through), so the stream ends on it
        Vec3 m = MEET.meet(a, b, steps == 0, steps + 1 >= SELF_GUARD ? -1 : owner, this);
        if (m != null) {
            b = m;
            hit = null;
            mobAt = m;
            rechecked = false;
            over = true;
        }
        path[j] = b.x;
        path[j + 1] = b.y;
        path[j + 2] = b.z;
        steps++;
        my -= grav;
        if (j + 3 >= path.length || !over && WATER.test(b))
            over = true;
    }

    /** Where it is {@code t} ticks after first seen (flown on as far as that), and its tick's way there. */
    void at(Object level, float t) {
        // (3 ticks on: where it will hit is known before it does, its drawing put back onto it there)
        while (!over && steps < (int) t + 4) step(level);
        // the mob it was to hit, tested again in the last tick before it (it was 3 ticks off): gone from there, its
        // last step flown again
        if (mobAt != null && !rechecked && t >= steps - 1 && steps > 0) {
            rechecked = true;
            int i = (steps - 1) * 3;
            Vec3 a = new Vec3(path[i], path[i + 1], path[i + 2]);
            Vec3 w = mobAt.subtract(a);
            double len = w.length();
            Vec3 b = len < 1e-6 ? mobAt : mobAt.add(w.scale(0.5 / len));
            Vec3 m = MEET.meet(a, b, steps == 1, steps >= SELF_GUARD ? -1 : owner, this);
            if (m == null) {
                steps--;
                my += grav;
                over = false;
                mob = -1;
                mobAt = null;
                while (!over && steps < (int) t + 4) step(level);
            } else {
                mobAt = m;
                int end = steps * 3;
                path[end] = m.x;
                path[end + 1] = m.y;
                path[end + 2] = m.z;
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
            Vec3 l = lineAt(level, t);
            cx = l.x - px;
            cy = l.y - py;
            cz = l.z - pz;
            double on = Math.min(t + lead, qEnd);
            lineVx = hx * mult;
            lineVy = (hy - grav * Math.max(0, Math.floor(on))) * mult;
            lineVz = hz * mult;
        } else {
            cx = cy = cz = 0;
            lineVx = vx;
            lineVy = vy;
            lineVz = vz;
        }
    }

    /** Where it is {@code t} ticks after first seen, its flight followed no further than it is now (its end at most). */
    Vec3 point(Object level, float t) {
        while (!over && steps < (int) t + 1) step(level);
        int k = Math.min((int) Math.floor(t), steps);
        double f = k >= steps ? 0 : t - k;
        int i = k * 3, j = Math.min(steps, k + 1) * 3;
        return new Vec3(path[i] + (path[j] - path[i]) * f, path[i + 1] + (path[j + 1] - path[i + 1]) * f, path[i + 2] + (path[j + 2] - path[i + 2]) * f);
    }

    /**
     * A place of the server's bullet (its client copy's interpolation target, new each server tick it moved): the
     * flight followed through it. Off it (the client's copy took its motion from another tick than its place: a
     * packet early or late), the flight from the last place on as the server's: the heading that went from that
     * one to this one in so many ticks, its fall in them taken in, then on from this one.
     */
    void seen(Object level, Vec3 t) {
        if (Math.abs(t.x - tx) + Math.abs(t.y - ty) + Math.abs(t.z - tz) < 1e-4) return;
        double best = Double.MAX_VALUE;
        int at = -1;
        for (int k = tk; k <= tk + 6 && 3 * k + 2 < path.length; k++) {
            while (!over && steps < k) step(level);
            if (k > steps) break;
            double dx = path[3 * k] - t.x, dy = path[3 * k + 1] - t.y, dz = path[3 * k + 2] - t.z, d = dx * dx + dy * dy + dz * dz;
            if (d < best) {
                best = d;
                at = k;
            }
        }
        if (at > tk && best < 0.02 * 0.02) {
            tk = at;
        } else {
            double gx = t.x - tx, gy = t.y - ty, gz = t.z - tz;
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
            path[3 * k1] = t.x;
            path[3 * k1 + 1] = t.y;
            path[3 * k1 + 2] = t.z;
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
        tx = t.x;
        ty = t.y;
        tz = t.z;
        // drawn a tick or more off the server's: on its time again
        long now = TIME.getAsLong();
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
