package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.PassableClip;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The flamethrowers' stream as the owner's demo draws it (notes/owner-web/voxel-fire.html, scene "Огнемёт": AMMO,
 * BYTYP, kind 1), on NTM's own flame bullets (their flight, their damage, as NTM's: the fire is where the bullets are).
 * <ul>
 * <li>The core: burning fuel along the bullets, from each to the next one fired (one a tick, a block apart), the
 * demo's nine drops a block, put each frame where the bullets are; the youngest from the nozzle.
 * <li>Tongues shed off the core rise as the burning ground's do; the core itself falls with the bullets.
 * <li>Each fuel as the demo's: diesel spreads into a cone and burns out in the air in puffs; napalm a narrow rope, its
 * drops breaking off and falling, sticking to a wall it hits and running down it, dripping, pooling at its foot;
 * balefire as napalm, green; gas a torch whose tip curls up, nothing left behind. A pilot tongue at the nozzle but for
 * balefire.
 * <li>Mister Topaz: its fuel's, two bullets a tick, thicker. The Fritz: its fuel's. The Daybreaker: a ball of fire with a
 * tail, a fireball where it hits (its lingering fire after is NTM's, drawn as the burning ground).
 * </ul>
 * Each bullet's flight is followed here as the server flies it ({@link Shot#step}): the client's own copy of an NTM
 * bullet only follows the server's, some ticks behind it (its InterpolationHandler), so drawn on that the stream stopped
 * short of what it hit and the hit itself was not seen. So the stream ends where the bullet hit, on the blocks'
 * collision shapes (a slab's top, a stair's step, a fence, a pane, NTM's machines), as the server's bullet does, and the
 * fuel sticks or splashes there. It leaves the gun at its muzzle (the gun drawn in first person: GunAtWall's), and
 * bends onto the bullets' way over its first {@link #BEND} blocks.
 * <p>
 * NTM's own flame particles off these bullets are not drawn while this draws (MixinFireFlame, MixinFireBullet).
 */
final class FireStream {
    // the demo's AMMO by fuel: ramp, spread (rad), cone, die (/s past 2 blocks), flames (/s a drop), drop (fuel a drop
    // leaves), stick, burn (s), the colour its core is held at
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    private static final int[] RAMP = {FireCubes.DIESEL, FireCubes.GAS, FireCubes.FIRE, FireCubes.BALEFIRE};
    // (napalm's and balefire's die: they hardly burn in flight, a tenth to a fifth of them, the owner 11-19; the demo's
    // 0.25 a second)
    private static final float[] SPREAD = {0.02F, 0.05F, 0.004F, 0.004F}, CONE = {0.9F, 0.5F, 0.08F, 0.08F}, DIE = {1.2F, 0F, 0.06F, 0.06F},
            FLAMES = {26F, 34F, 7F, 7F}, DROP = {0.07F, 0F, 0.11F, 0.11F}, BURN = {5F, 0F, 10F, 15F}, HOLD = {0.2F, 0.05F, 0.2F, 0.2F};
    private static final boolean[] STICK = {false, false, true, true};
    /** Each fuel's bullets' heading off the aim lately (radians, a running mean): the stream's cone is this wide. */
    private static final float[] OFF = new float[4];
    /** The demo's drops a block of stream (its 180 a second at 20 blocks a second). */
    static final int PER_BLOCK = 9;
    /** Drops a bullet's piece of core has at most (a fast sweep pulls a piece long). */
    static final int MOST = 60;
    /** The next bullet fired is joined to this one when within this far (blocks) of where this one was a tick ago. */
    static final double JOIN = 2.5;
    /** The demo's gravity of a falling drop (NTM's 0.02 a tick²), blocks a second². */
    static final float FALL = 8F;
    /** Ticks of a bullet's flight followed at most (NTM's longest flames live 200). */
    static final int PATH = 200;
    /** Blocks over which the stream bends from the gun's muzzle onto the bullets' way. */
    static final float BEND = 2.5F;

    static final class Shot {
        final EntityBulletBaseMK4 e;
        final int fuel;
        final boolean topaz, daybreaker;
        // where it was first seen (a tick out of the gun on the server), where it is this frame, a tick's way (blocks),
        // where it was last frame, its age (s) last frame
        final double sx, sy, sz;
        double px, py, pz, vx, vy, vz, lx, ly, lz;
        float last = -1F;
        final long seed;
        float carry;
        Shot younger;
        // the front of its stream (no older one joined to it): its piece goes on along its way to where it is a tick on
        boolean front;
        // its flight as the server's: a point a tick (path[0] where first seen), ticks flown so far, ended (it hit, or
        // its life is out), the block it hit; its motion now, NTM's step a tick and fall; the client tick it was first
        // seen, ticks since this frame; drawn to its end
        final double[] path;
        int steps;
        boolean over;
        BlockHitResult hit;
        double mx, my, mz;
        final double mult, grav;
        long born;
        final long firstSeen;
        float ticks;
        boolean done;
        // the gun's muzzle from where it was first seen (the stream leaves the gun, the bullet the eyes)
        final double ox, oy, oz;
        // the server's last place of it seen (its client copy's interpolation target) and where on the flight that is
        double tx, ty, tz;
        int tk;
        // its own client tick's sweep (VoxelFire.unseen: one out of sight is ticked there)
        int swept = -1;
        // who fired it (not met by its own bullet until NTM's guard is out), and the living thing or other it meets
        // before a block (its id, -1: none) and where; that hit tested once more as the bullet comes to it
        int owner = -1, mob = -1;
        Vec3 mobAt;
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
        // the stand's: where it was drawn last frame (NaN: not yet)
        double wasX = Double.NaN, wasY, wasZ;
        // blocks free ahead of where it is drawn, along its line (this frame's): the cubes off it fly no further
        double free = Double.MAX_VALUE;

        Shot(EntityBulletBaseMK4 e, int fuel, boolean topaz, boolean daybreaker, long born, Vec3 muzzle, Aim aim) {
            this.e = e;
            this.fuel = fuel;
            this.topaz = topaz;
            this.daybreaker = daybreaker;
            sx = e.getX();
            sy = e.getY();
            sz = e.getZ();
            lx = sx;
            ly = sy;
            lz = sz;
            px = sx;
            py = sy;
            pz = sz;
            seed = e.getId() * 0x9E3779B97F4A7C15L + 1;
            this.born = born;
            firstSeen = born;
            BulletConfig c = e.config;
            mult = (c == null ? 1F : c.velocity) + e.accel;
            grav = c == null ? 0 : c.gravity;
            path = new double[3 * (Math.max(1, Math.min(PATH, c == null ? PATH : c.expires)) + 1)];
            path[0] = sx;
            path[1] = sy;
            path[2] = sz;
            Vec3 d = e.getDeltaMovement();
            mx = d.x;
            my = d.y;
            mz = d.z;
            // from where it left the gun on the server (a tick before it was first seen: path[0])
            tx = sx;
            ty = sy;
            tz = sz;
            qx = sx - mx * mult;
            qy = sy - my * mult;
            qz = sz - mz * mult;
            // the line it is drawn on: its shooter's aim and eyes as the server's were as it fired (their history here,
            // so many ticks back as the server is behind), its spread off that aim not drawn (the owner 11-19: a still
            // gun's stream does not move at all, its spread only the cone's width and the scatter where it hits)
            double len = Math.sqrt(mx * mx + my * my + mz * mz);
            if (aim != null && aim.n > 0 && len > 1e-6 && !daybreaker) {
                aimed = true;
                double fired = aim.fired(born, mx / len, my / len, mz / len, c == null ? 0F : c.spread);
                Vec3 a = aim.dir(fired);
                hx = a.x * len;
                hy = a.y * len;
                hz = a.z * len;
                // where it left the gun: the eyes then and the gun's offset off them (a running mean of its bullets', in
                // the aim's frame: the same for each, so a still gun's bullets are all on one line)
                // (its line's tick -1 a tick's way back from there on the aim, not on its own heading: that is its spread
                // off the aim)
                Vec3 o = aim.origin(fired, sx, sy, sz, mx, my, mz, mult);
                lead = aim.lastLead;
                qx = o.x - hx * mult;
                qy = o.y - hy * mult;
                qz = o.z - hz * mult;
                dx = mx - hx;
                dy = my - hy;
                dz = mz - hz;
                double off = Math.sqrt(dx * dx + dy * dy + dz * dz) / len;
                OFF[fuel] = OFF[fuel] * 0.9F + (float) Math.min(0.3, off) * 0.1F;
            } else {
                hx = mx;
                hy = my;
                hz = mz;
            }
            ox = muzzle == null ? 0 : muzzle.x - qx;
            oy = muzzle == null ? 0 : muzzle.y - qy;
            oz = muzzle == null ? 0 : muzzle.z - qz;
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
        Vec3 lineAt(ClientLevel level, double t) {
            t += lead;
            while (qEnd == Float.MAX_VALUE && qSteps < (int) Math.floor(t) + 1 && qSteps + 1 < PATH) {
                Vec3 a = line(qSteps), b = line(qSteps + 1);
                BlockHitResult h = PassableClip.clip(level, a, b);
                if (h.getType() == HitResult.Type.BLOCK) {
                    double d = b.distanceTo(a);
                    qEnd = (float) (qSteps + (d < 1e-6 ? 0 : h.getLocation().distanceTo(a) / d));
                    break;
                }
                if (level.getFluidState(net.minecraft.core.BlockPos.containing(b)).is(net.minecraft.tags.FluidTags.WATER)) {
                    qEnd = qSteps + 1;
                    break;
                }
                qSteps++;
            }
            return line(Math.min(t, qEnd));
        }

        float age() {
            return ticks / 20F;
        }

        /**
         * A tick of its flight as NTM's EntityThrowableNT.tick flies it on the server: a clip of the tick's way through
         * the blocks' collision shapes (no fluids), the step, then its fall (no drag in the air: MK4's 1). Into water it
         * ends (a flame).
         */
        void step(ClientLevel level) {
            int i = steps * 3, j = i + 3;
            Vec3 a = new Vec3(path[i], path[i + 1], path[i + 2]), b = a.add(mx * mult, my * mult, mz * mult);
            BlockHitResult h = PassableClip.clip(level, a, b);
            if (h.getType() == HitResult.Type.BLOCK) {
                b = h.getLocation();
                hit = h;
                over = true;
            }
            // a mob or a player in the way before it (NTM's test: their boxes 0.3 wider; the mod's: the models' parts'):
            // the server's bullet hits it there and is gone (no flame goes through), so the stream ends on it
            Vec3 m = meet(level, a, b, steps == 0, steps + 1 >= SELF_GUARD ? -1 : owner, this);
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
            if (j + 3 >= path.length || !over && level.getFluidState(net.minecraft.core.BlockPos.containing(b)).is(net.minecraft.tags.FluidTags.WATER))
                over = true;
        }

        /** Where it is {@code t} ticks after first seen (flown on as far as that), and its tick's way there. */
        void at(ClientLevel level, float t) {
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
                Vec3 m = meet(level, a, b, steps == 1, steps >= SELF_GUARD ? -1 : owner, this);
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
        Vec3 point(ClientLevel level, float t) {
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
        void seen(ClientLevel level, Vec3 t) {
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
            long now = level.getGameTime();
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

    /** Client ticks of a shooter's aim and eyes kept. */
    static final int AIMS = 12;
    /** Ticks back its bullets' aim is looked for (the server behind the client: a tick or two here, more with a ping). */
    static final float LAG_MOST = 8F;
    /** Its lags found off bullets kept (their median is the lag). */
    static final int LAGS = 15;

    /**
     * A shooter's yaw, pitch and eyes at each client tick's end (its own player: what it sent the server then), and
     * how many ticks the server's are behind them: found off its bullets, each one's heading against the aims a tick
     * at a time back (the one it is nearest; while it turns, a bullet's spread a bit off it), their median.
     */
    static final class Aim {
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

        void put(long t, float y, float p, Vec3 eye) {
            if (head >= 0 && tick[head] == t) {
                yaw[head] = y;
                pitch[head] = p;
                ex[head] = eye.x;
                ey[head] = eye.y;
                ez[head] = eye.z;
                return;
            }
            head = (head + 1) % AIMS;
            tick[head] = t;
            yaw[head] = y;
            pitch[head] = p;
            ex[head] = eye.x;
            ey[head] = eye.y;
            ez[head] = eye.z;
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
            return net.minecraft.util.Mth.rotLerp((float) a[2], yaw[(int) a[0]], yaw[(int) a[1]]);
        }

        float pitchAt(double t) {
            double[] a = around(t);
            return (float) (pitch[(int) a[0]] + (pitch[(int) a[1]] - pitch[(int) a[0]]) * a[2]);
        }

        Vec3 dir(double t) {
            return Vec3.directionFromRotation(pitchAt(t), yawAt(t));
        }

        Vec3 eye(double t) {
            double[] a = around(t);
            int i = (int) a[0], j = (int) a[1];
            double f = a[2];
            return new Vec3(ex[i] + (ex[j] - ex[i]) * f, ey[i] + (ey[j] - ey[i]) * f, ez[i] + (ez[j] - ez[i]) * f);
        }

        /**
         * The tick a bullet first seen at {@code born} heading (ux, uy, uz) was fired at as its aim goes: its own lag
         * found and kept when the aims back then differ by more than its spread could (a turn), the median's used.
         */
        double fired(long born, double ux, double uy, double uz, float spread) {
            lastFired = born;
            Vec3 now = dir(born);
            double best = Double.MAX_VALUE, span = 0;
            float at = lag;
            for (float l = 0F; l <= LAG_MOST; l += 0.5F) {
                Vec3 d = dir(born - l);
                double miss = 1 - (d.x * ux + d.y * uy + d.z * uz);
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
        Vec3 origin(double t, double bx, double by, double bz, double mx, double my, double mz, double mult) {
            Vec3 e = eye(t);
            float y = yawAt(t) * (float) (Math.PI / 180), p = pitchAt(t) * (float) (Math.PI / 180);
            // into the aim's frame (NTM's offset: (side, up, on) turned by -pitch about x, then -yaw about y), as if it
            // was first seen k ticks out of the gun (none: it is known from its first tick here, where it is put as it
            // leaves the gun, the stand's bullets all at the very same place; one or more if its first ticks here were
            // missed: then its spread k ticks' way off the line would put its line aside, a gas stream's by some 0.1 of
            // a block): the k that puts it as far on from the eyes as the bullets before it (the first: none). Three on
            // end that way say the first was not as most are: those are then the gun's.
            Vec3 own = null;
            int lead = 0;
            double best = Double.MAX_VALUE;
            for (int k = 0; k <= 3; k++) {
                Vec3 o = new Vec3(bx - mx * mult * k - e.x, by - my * mult * k - e.y, bz - mz * mult * k - e.z).yRot(y).xRot(p);
                double miss = offKnown ? Math.abs(o.z - sz) : k;
                if (miss < best) {
                    best = miss;
                    own = o;
                    lead = k;
                }
            }
            if (lead != 0 && lead == lastLead && ++leadsOnEnd >= 3) {
                own = own.add(new Vec3(mx * mult * lead, my * mult * lead, mz * mult * lead).yRot(y).xRot(p));
                lead = 0;
                offKnown = false;
            }
            if (lead == 0 || lead != lastLead) leadsOnEnd = lead == 0 ? 0 : 1;
            lastLead = lead;
            if (!offKnown || own.distanceToSqr(sx, sy, sz) > 4) {
                sx = own.x;
                sy = own.y;
                sz = own.z;
                offKnown = true;
            } else {
                sx += (own.x - sx) * 0.2;
                sy += (own.y - sy) * 0.2;
                sz += (own.z - sz) * 0.2;
            }
            return e.add(new Vec3(sx, sy, sz).xRot(-p).yRot(-y));
        }
    }

    private static final Int2ObjectOpenHashMap<Aim> AIM = new Int2ObjectOpenHashMap<>();

    // a shooter's aim history (made, its aim now in it, when it first fires: the local player's is kept always)
    static Aim aim(net.minecraft.world.entity.LivingEntity shooter) {
        Aim a = AIM.get(shooter.getId());
        if (a == null) {
            AIM.put(shooter.getId(), a = new Aim());
            a.put(shooter.level().getGameTime() - 1, shooter.getYRot(), shooter.getXRot(), shooter.getEyePosition());
        }
        return a;
    }

    /**
     * A client tick's end (VoxelFire): each shooter's yaw, pitch and eyes now, the player's own always; those that have
     * not fired for 30 s forgotten.
     */
    static void aims(ClientLevel level) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        long now = level.getGameTime();
        if (mc.player != null && mc.player.level() == level) aim(mc.player);
        for (var it = AIM.int2ObjectEntrySet().iterator(); it.hasNext();) {
            var en = it.next();
            Aim a = en.getValue();
            Entity e = level.getEntity(en.getIntKey());
            boolean own = mc.player != null && e == mc.player;
            if (!(e instanceof net.minecraft.world.entity.LivingEntity l) || e.isRemoved() || !own && (a.lastFired == Long.MIN_VALUE || now - a.lastFired > 600)) {
                it.remove();
                continue;
            }
            a.put(now, l.getYRot(), l.getXRot(), l.getEyePosition());
        }
    }

    private static final Int2ObjectOpenHashMap<Shot> SHOTS = new Int2ObjectOpenHashMap<>();
    private static final List<Shot> LIVE = new ArrayList<>();
    // A spatial sample keeps its identity while the bullets defining the curve arrive and leave. In particular,
    // the nozzle's samples are not handed to a different bullet each time the server sends a spawn packet.
    private record CoreId(int owner, int fuel, long unknown) { }
    private static final java.util.Map<CoreId, Core> CORES = new java.util.HashMap<>();
    private static final class Core {
        final List<Shot> shots = new ArrayList<>();
        final List<Vec3> previous = new ArrayList<>();
        Vec3 muzzle;
        long seed;
    }

    // burning fuel stuck on a wall (the demo's wallFuel): its place, the way out of the wall, its fuel, its speed down
    private static final class Spot {
        // where it is, the ground under it, the bottom of the face it runs down (over the ground: a hanging block's)
        double x, y, z, foot, bottom;
        float nx, nz, f, v, burn;
        int fuel;
        float drip;
    }

    private static final List<Spot> SPOTS = new ArrayList<>();

    // fuel run down to a wall's foot (the demo's pool there): a cell of the burning ground held till then
    private record Pool(int cx, int cz, double y, int ramp, float until, float fuel) {
    }

    private static final List<Pool> POOLS = new ArrayList<>();

    /**
     * Blocks whose shape changed (VoxelFire.changed): the burning on a broken wall's face and the pools at its foot go
     * with it (they would lay their fire again over the air each frame).
     */
    static void blocksChanged(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        for (int i = POOLS.size() - 1; i >= 0; i--) {
            Pool p = POOLS.get(i);
            int bx = Math.floorDiv(p.cx(), FireFuel.PER_BLOCK), bz = Math.floorDiv(p.cz(), FireFuel.PER_BLOCK);
            if (blocks.contains(net.minecraft.core.BlockPos.asLong(bx, (int) Math.floor(p.y() - 1e-3), bz))
                    || blocks.contains(net.minecraft.core.BlockPos.asLong(bx, (int) Math.floor(p.y() + 1e-3), bz))) POOLS.remove(i);
        }
        for (int i = SPOTS.size() - 1; i >= 0; i--) {
            Spot s = SPOTS.get(i);
            long wall = net.minecraft.core.BlockPos.asLong((int) Math.floor(s.x - s.nx * 0.1), (int) Math.floor(s.y), (int) Math.floor(s.z - s.nz * 0.1));
            long foot = net.minecraft.core.BlockPos.asLong((int) Math.floor(s.x), (int) Math.floor(s.foot - 1e-3), (int) Math.floor(s.z));
            if (blocks.contains(wall) || blocks.contains(foot)) SPOTS.remove(i);
        }
    }

    /** Stand numbers: flame bullets drawn last frame, wall spots. */
    static int shotsLast, spotsLast;

    private FireStream() {
    }

    /** NTM's flame bullet's fuel, or -1 for a bullet not the flamethrowers'. */
    static int fuel(BulletConfig c) {
        if (c == null) return -1;
        if (c == XFactoryFlamer.flame_diesel || c == XFactoryFlamer.flame_topaz_diesel || c == XFactoryFlamer.flame_nograv
                || c == XFactoryFlamer.flame_daybreaker_diesel) return DIESEL;
        if (c == XFactoryFlamer.flame_gas || c == XFactoryFlamer.flame_topaz_gas || c == XFactoryFlamer.flame_daybreaker_gas) return GAS;
        if (c == XFactoryFlamer.flame_napalm || c == XFactoryFlamer.flame_topaz_napalm || c == XFactoryFlamer.flame_daybreaker_napalm) return NAPALM;
        if (c == XFactoryFlamer.flame_balefire || c == XFactoryFlamer.flame_topaz_balefire || c == XFactoryFlamer.flame_nograv_bf
                || c == XFactoryFlamer.flame_daybreaker_balefire) return BALEFIRE;
        return -1;
    }

    static boolean topaz(BulletConfig c) {
        return c == XFactoryFlamer.flame_topaz_diesel || c == XFactoryFlamer.flame_topaz_gas || c == XFactoryFlamer.flame_topaz_napalm
                || c == XFactoryFlamer.flame_topaz_balefire;
    }

    static boolean daybreaker(BulletConfig c) {
        return StickyFuel.daybreaker(c);
    }

    /** A client tick of an NTM bullet (MixinFireBullet): a flame bullet is known from its first; true if it is one. */
    static boolean tick(EntityBulletBaseMK4 b) {
        Shot s = SHOTS.get(b.getId());
        // its config read now if not yet, as its tick does first thing (its first tick here comes before that: it was
        // not known as a flame bullet in it, and the flames it made then were NTM's)
        if (b.config == null) b.config = b.getBulletConfig();
        if (s == null) {
            int f = fuel(b.config);
            if (f < 0) return false;
            var shooter = shooter(b, 1F);
            SHOTS.put(b.getId(), s = new Shot(b, f, topaz(b.config), daybreaker(b.config), b.level().getGameTime(),
                    shooter == null ? null : muzzleOf(shooter, 1F, net.minecraft.client.Minecraft.getInstance()),
                    // its shooter's aim and eyes a tick at a time (NTM's bullet takes its heading off the thrower's yaw
                    // and pitch, its start off its eyes, as the server had them)
                    shooter == null ? null : aim(shooter)));
            s.owner = shooter == null ? -1 : shooter.getId();
        }
        s.swept = VoxelFire.sweep;
        if (b.level() instanceof ClientLevel level && b.getInterpolation() != null) s.seen(level, b.getInterpolation().position());
        return true;
    }

    /**
     * Whether a flame bullet followed here hits near a place (within {@code r} across, {@code up} up or down): a lingering
     * fire there is its own, just made (its entity is seen before the bullet's end is).
     */
    static boolean hitsNear(double x, double y, double z, double r, double up) {
        for (Shot s : SHOTS.values()) {
            if (s.hit == null) continue;
            Vec3 h = s.hit.getLocation();
            if (Math.abs(h.x - x) <= r && Math.abs(h.z - z) <= r && Math.abs(h.y - y) <= up) return true;
        }
        return false;
    }

    /** Whether a flame bullet's own client tick ran since the last sweep (VoxelFire.unseen). */
    static boolean ticked(EntityBulletBaseMK4 b) {
        Shot s = SHOTS.get(b.getId());
        return s != null && s.swept == VoxelFire.sweep;
    }

    /**
     * Where a flame bullet's stream leaves the gun: the muzzle of the gun the player holds as first person draws it
     * (GunAtWall's, its hands' field of view taken in), else about where a held gun's is (a little down and right of the
     * eyes, as OverheatServer.muzzle has it). The shooter: the living thing whose eyes the bullet came out of.
     */
    static Vec3 muzzle(EntityBulletBaseMK4 b, float partial) {
        net.minecraft.world.entity.LivingEntity shooter = shooter(b, partial);
        return shooter == null ? null : muzzleOf(shooter, partial, net.minecraft.client.Minecraft.getInstance());
    }

    /** Who fired a flame bullet: its thrower, else the living thing whose eyes it is nearest (none: null). */
    static net.minecraft.world.entity.LivingEntity shooter(EntityBulletBaseMK4 b, float partial) {
        Vec3 at = new Vec3(b.getX(), b.getY(), b.getZ());
        net.minecraft.world.entity.LivingEntity shooter = b.getThrower();
        if (shooter != null) return shooter;
        // (no thrower on this side: the living thing whose eyes it is nearest, within its first tick's way and a bit)
        double reach = 1.5 + b.getDeltaMovement().length() * ((b.config == null ? 1F : b.config.velocity) + b.accel), best = reach * reach;
        for (net.minecraft.world.entity.LivingEntity l : b.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(reach))) {
            double d = l.getEyePosition(partial).distanceToSqr(at);
            if (d < best) {
                best = d;
                shooter = l;
            }
        }
        return shooter;
    }

    static Vec3 muzzleOf(net.minecraft.world.entity.LivingEntity shooter, float partial, net.minecraft.client.Minecraft mc) {
        if (shooter == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            Vec3 drawn = acup.gunfeel.GunAtWall.drawnMuzzleWorld();
            if (drawn != null) return drawn;
        }
        Vec3 look = shooter.getViewVector(partial);
        Vec3 right = new Vec3(-look.z, 0, look.x);
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        return shooter.getEyePosition(partial).add(look.scale(1.0)).add(right.scale(0.28)).add(0, -0.32, 0);
    }

    // a flame bullet's flight's end: where it hit (its flight's block, at its end), its fuel stuck, splashed or a
    // fireball; in the air (its life out, or it hit a living thing: the server's word) a puff
    private static void gone(Shot s, ClientLevel level, boolean atHit) {
        EntityBulletBaseMK4 b = s.e;
        // where it is drawn (on its line): its end in the air there; a hit's is the server's bullet's
        Vec3 p = new Vec3(s.px + s.cx, s.py + s.cy, s.pz + s.cz);
        double vx = s.vx, vy = s.vy, vz = s.vz;
        int ramp = RAMP[s.fuel];
        float day = VoxelFire.sky(level, p.x, p.y, p.z) * VoxelFire.daylight;
        BlockHitResult hit = atHit ? s.hit : null;
        boolean block = hit != null, onMob = atHit && !block && s.mobAt != null;
        Vec3 at = block ? hit.getLocation() : onMob ? s.mobAt : p;
        // from the stream's end to where its bullet hit (its spread off the line), a splash on the way
        if ((block || onMob) && s.aimed) splash(p, at, ramp, day);
        if (block) VoxelFire.fed(at.x, at.y, at.z);
        VoxelFire.impact(at.x, at.y, at.z);
        if (acup.gunfeel.ParticleStandHooks.ON) {
            if (ENDS.size() < 400) ENDS.add(String.format(java.util.Locale.ROOT, "(%.2f %.2f %.2f %s)", at.x, at.y, at.z,
                    block ? hit.getDirection().getSerializedName().charAt(0) : onMob ? "mob" : "air"));
            if (STAND_ENDS.size() < 4000) STAND_ENDS.put(b.getId(), new double[] {at.x, at.y, at.z, block ? 0 : onMob ? 1 : 2, level.getGameTime()});
        }
        if (s.daybreaker) {
            fireball(level, at, ramp, day);
            if (block || onMob) flare(at, s.fuel);
            return;
        }
        float tx = (float) vx * 20F, ty = (float) vy * 20F, tz = (float) vz * 20F;
        if (onMob) {
            // splashed on the body (its fuel stuck to it is the server's word: StickyFuel)
            puff(at.x, at.y, at.z, 3, ramp, tx * 0.2F, ty * 0.2F + 0.5F, tz * 0.2F, ground(level, at.x, at.y, at.z, b), day);
            return;
        }
        if (!block) {
            // its puff on its way no further than the block ahead (a gas bullet's life ends short of a glass wall: its
            // puff went on through it)
            float sp = (float) Math.sqrt(tx * tx + ty * ty + tz * tz), most = 0.7F * (0.2F * sp + 0.6F);
            if (sp > 1e-3F && most > 0.05F) {
                double room = freeAhead(level, at.x, at.y, at.z, tx, ty, tz, most + 0.1, b) - 0.05;
                float k = (float) Math.max(0.0, Math.min(1.0, room / most));
                tx *= k;
                ty *= k;
                tz *= k;
            }
            puff(at.x, at.y, at.z, 3, ramp, tx, ty, tz, at.y - 3, day);
            return;
        }
        Direction face = hit.getDirection();
        if (face == Direction.UP) {
            // (a thick fuel's lumps lying there are the server's: FireLumps, VoxelFire.lumps)
            puff(at.x, at.y + 0.06, at.z, STICK[s.fuel] ? 3 : 2, ramp, tx * 0.3F, 2F, tz * 0.3F, at.y, day);
            return;
        }
        float nx = face.getStepX(), nz = face.getStepZ();
        double ox = at.x + nx * 0.05, oz = at.z + nz * 0.05;
        puff(ox, at.y, oz, 5, ramp, nx * 2F, 0F, nz * 2F, ground(level, ox, at.y, oz, b), day);
        if (face == Direction.DOWN || s.fuel == GAS) return;
        if (!STICK[s.fuel]) {
            // diesel does not stick: a little of it runs straight down the wall and burns a while at its foot
            if (VoxelFire.RNG.next() < 0.5F) {
                Spot w = new Spot();
                w.x = at.x + nx * 0.03;
                w.y = at.y;
                w.z = at.z + nz * 0.03;
                w.foot = ground(level, at.x + nx * 0.1, at.y, at.z + nz * 0.1, b);
                w.bottom = VoxelFire.faceBottom(level, w.x, w.y, w.z, nx, nz, w.foot);
                w.nx = nx;
                w.nz = nz;
                w.f = DROP[s.fuel] * 6F * 2F;
                w.v = VoxelFire.RNG.range(1.2F, 2.0F);
                w.burn = 1.5F;
                w.fuel = s.fuel;
                SPOTS.add(w);
            }
            return;
        }
        // the demo's: each drop that hit stuck there (nine a bullet: three spots of three), running down (its lump where it
        // hit is the server's: FireLumps)
        double foot = ground(level, at.x + nx * 0.1, at.y, at.z + nz * 0.1, b);
        for (int k = 0; k < 3; k++) {
            Spot w = new Spot();
            double along = (VoxelFire.RNG.next() - 0.5) * 0.3;
            w.x = at.x + nx * 0.03 - nz * along;
            w.y = at.y + (VoxelFire.RNG.next() - 0.5) * 0.2;
            w.z = at.z + nz * 0.03 + nx * along;
            w.foot = foot;
            w.bottom = VoxelFire.faceBottom(level, w.x, w.y, w.z, nx, nz, foot);
            w.nx = nx;
            w.nz = nz;
            w.f = DROP[s.fuel] * 6F * 3F;
            w.v = VoxelFire.RNG.range(0.2F, 0.5F);
            w.burn = BURN[s.fuel];
            w.fuel = s.fuel;
            SPOTS.add(w);
        }
    }

    // the ground under a place (a clip down 6 blocks), or 6 under it
    private static double ground(ClientLevel level, double x, double y, double z, Entity e) {
        BlockHitResult h = level.clip(new ClipContext(new Vec3(x, y, z), new Vec3(x, y - 6, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
        return h.getType() == HitResult.Type.BLOCK ? h.getLocation().y : y - 6;
    }

    // the demo's puff: tongues off a point, drifting a fifth of the way they were going
    private static void puff(double x, double y, double z, int k, int ramp, float vx, float vy, float vz, double floor, float day) {
        var r = VoxelFire.RNG;
        for (int i = 0; i < k; i++)
            VoxelFire.SIM.spawn(x + r.range(-0.05F, 0.05F), y + r.range(-0.05F, 0.05F), z + r.range(-0.05F, 0.05F), vx * 0.2F + r.range(-0.6F, 0.6F),
                    vy * 0.2F + r.range(0F, 1F), vz * 0.2F + r.range(-0.6F, 0.6F), r.range(0.3F, 0.7F), floor, ramp, r.next() * 100F, 1F, day);
    }

    // the Daybreaker's fireball where it hit
    private static void fireball(ClientLevel level, Vec3 at, int ramp, float day) {
        var r = VoxelFire.RNG;
        int n = (int) (360 * VoxelFire.density());
        VoxelFire.ballCubes += n;
        for (int i = 0; i < n; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F), len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-3F;
            float sp = r.range(1.5F, 5F) / len;
            VoxelFire.SIM.spawn(at.x + dx * 0.4, at.y + dy * 0.4 + 0.3, at.z + dz * 0.4, dx * sp, dy * sp + 1F, dz * sp, r.range(0.6F, 1.4F), at.y - 1,
                    ramp, r.next() * 100F, 1.3F, day);
        }
        FireLight.candidate(at.x, at.y + 1, at.z, 3, ramp);
    }

    // the Daybreaker's shell bursting on burning ground: its fire's (NTM's: 6 blocks across, balefire's 7.5; gas lays
    // none) flares up there
    private static void flare(Vec3 at, int fuel) {
        if (fuel == GAS) return;
        VoxelFire.flare(at.x, at.y, at.z, fuel == BALEFIRE ? 3.75F : 3F, fuel == BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
    }

    // a fixed random of a drop (0..1): the bullet's seed, the drop, the use
    private static float hash(long seed, int drop, int use) {
        long h = seed ^ (drop * 0xBF58476D1CE4E5B9L) ^ (use * 0x94D049BB133111EBL);
        h ^= h >>> 31;
        h *= 0x7FB5D5A4F2B2DCB1L;
        h ^= h >>> 29;
        return (h >>> 40) * 0x1.0p-24F;
    }

    /**
     * The frame: the stream's core where the bullets are, its tongues, drops and stuck fuel; {@code draw} false (NTM's
     * look) only the bullets gone forgotten.
     */
    static void frame(ClientLevel level, float dt, float partial, boolean draw) {
        if (acup.gunfeel.ParticleStandHooks.ON && draw) FireStreamProbe.begin(dt, VoxelFire.clock);
        shotsLast = 0;
        LIVE.clear();
        long now = level.getGameTime();
        for (var it = SHOTS.values().iterator(); it.hasNext();) {
            Shot s = it.next();
            boolean removed = s.e.isRemoved();
            if (s.e.level() != level || removed && !draw) {
                it.remove();
                continue;
            }
            if (!draw) continue;
            if (acup.gunfeel.ParticleStandHooks.ON) FireStreamProbe.bullet(s.seed);
            // (a jump of its time taken over a fifth of a second)
            if (s.slip != 0F) s.slip = Math.signum(s.slip) * Math.max(0F, Math.abs(s.slip) - 10F * dt);
            float t = Math.max(0F, now - s.born + partial + s.slip);
            s.ticks = t;
            if (s.done) {
                if (nozzleHit(s, t)) {
                    s.younger = null;
                    s.front = false;
                    LIVE.add(s);
                } else if (removed) it.remove();
                continue;
            }
            if (removed) {
                // the server took it away (it hit, or burnt out), not a chunk unloaded: where its flight is, or the block
                // it hits within two ticks more (the server's word a little early)
                var why = s.e.getRemovalReason();
                if (why != Entity.RemovalReason.KILLED && why != Entity.RemovalReason.DISCARDED) { it.remove(); continue; }
                s.at(level, t + 2F);
                if (s.ended(t + 2F) && (s.hit != null || s.mobAt != null)) {
                    gone(s, level, true);
                    s.done = true;
                    if (nozzleHit(s, t)) {
                        s.younger = null;
                        s.front = false;
                        LIVE.add(s);
                    } else it.remove();
                }
                else {
                    s.at(level, t);
                    gone(s, level, false);
                    it.remove();
                }
                continue;
            }
            s.at(level, t);
            // at its end before the server's word: what it hit, now (the server's bullet hits it this tick)
            if (s.ended(t)) {
                s.done = true;
                gone(s, level, s.hit != null || s.mobAt != null);
                if (nozzleHit(s, t)) {
                    s.younger = null;
                    s.front = false;
                    LIVE.add(s);
                }
                continue;
            }
            s.younger = null;
            s.front = true;
            LIVE.add(s);
        }
        shotsLast = LIVE.size();
        // what is free ahead of each: its tongues, quick (the gas's ten blocks a second), go no further than the first
        // block there (the owner 11-20: from afar the gas's fire went through glass)
        for (Shot s : LIVE) if (!s.daybreaker) s.free = freeAhead(level, s.px + s.cx, s.py + s.cy, s.pz + s.cz, s.lineVx, s.lineVy, s.lineVz, TONGUE_REACH, s.e);
        if (!draw) return;
        // each to the next fired: the youngest near where this one was a tick ago (further for a fast one)
        for (Shot s : LIVE) {
            if (s.daybreaker) continue;
            double tx = s.px + s.cx - s.lineVx, ty = s.py + s.cy - s.lineVy, tz = s.pz + s.cz - s.lineVz;
            double join = JOIN * Math.max(1.0, Math.sqrt(s.lineVx * s.lineVx + s.lineVy * s.lineVy + s.lineVz * s.lineVz)), best = join * join;
            for (Shot o : LIVE) {
                if (o == s || s.owner < 0 || o.owner != s.owner || o.fuel != s.fuel || o.daybreaker || o.born <= s.born) continue;
                double dx = o.px + o.cx - tx, dy = o.py + o.cy - ty, dz = o.pz + o.cz - tz, d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    s.younger = o;
                }
            }
        }
        for (Shot s : LIVE) if (s.younger != null) s.younger.front = false;
        if (acup.gunfeel.ParticleStandHooks.ON) wobble();
        if (dt > 0F) cores(level, dt, partial);
        if (dt > 0F) for (Shot s : LIVE) {
            // a hit close to the gun is drawn from the nozzle until the next bullet, not laid over it
            if (nozzleHit(s, s.ticks) && s.younger != null) continue;
            float day = VoxelFire.sky(level, s.px, s.py, s.pz) * VoxelFire.daylight;
            if (s.daybreaker) ball(s, dt, partial, day);
            else {
                core(s, dt, partial, day, level, false);
                // the stream's front on to where its bullet is a tick on: to what it hits, not short of it
                if (s.front && !nozzleHit(s, s.ticks)) core(s, dt, partial, day, level, true);
            }
            s.lx = s.px;
            s.ly = s.py;
            s.lz = s.pz;
        }
        spots(level, dt);
        // a light every few bullets (FireLight joins those near)
        for (int i = 0; i < LIVE.size(); i += 3) {
            Shot s = LIVE.get(i);
            FireLight.candidate(s.px + s.cx, s.py + s.cy, s.pz + s.cz, s.daybreaker ? 1.0 : 0.4, RAMP[s.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
        }
        if (acup.gunfeel.ParticleStandHooks.ON) FireStreamProbe.end();
    }

    private static boolean nozzleHit(Shot s, float t) {
        Vec3 at = s.mobAt != null ? s.mobAt : s.hit != null ? s.hit.getLocation() : null;
        return !s.daybreaker && t <= s.steps + 2.5F && at != null
                && at.distanceToSqr(new Vec3(s.qx + s.ox, s.qy + s.oy, s.qz + s.oz)) <= 36;
    }

    // a drop's place belongs to when it left the nozzle, not to when its bullet's packet came
    private static Vec3 corePoint(Shot s, ClientLevel level, float tick) {
        double d = Math.max(0, (tick + 1) * s.mult), bend = Math.max(BEND, 2 * s.mult);
        double u = Math.min(1, d / bend), k = 1 - u * u * (3 - 2 * u);
        Vec3 p = tick < 0 ? new Vec3(s.qx + s.hx * s.mult * (tick + 1), s.qy + s.hy * s.mult * (tick + 1), s.qz + s.hz * s.mult * (tick + 1))
                : s.aimed ? s.lineAt(level, tick - s.lead) : s.point(level, tick);
        return p.add(s.ox * k, s.oy * k, s.oz * k);
    }

    private static CoreId coreKey(Shot s) {
        return new CoreId(s.owner, s.fuel, s.owner < 0 ? s.seed : 0);
    }

    private static boolean sampledCore(Shot s) {
        return !s.daybreaker && (s.fuel == GAS || s.fuel == NAPALM);
    }

    // Join the flight samples once, then sample by distance, not by a changing fraction of each bullet's piece.
    // The half-cell at the nozzle is always present, including when a whole server tick's flight hit a near wall.
    private static void cores(ClientLevel level, float dt, float partial) {
        for (Core c : CORES.values()) c.shots.clear();
        for (Shot s : LIVE) if (sampledCore(s)) {
            Core c = CORES.computeIfAbsent(coreKey(s), k -> new Core());
            if (c.shots.isEmpty() && c.previous.isEmpty()) c.seed = s.seed;
            c.shots.add(s);
        }
        for (var it = CORES.values().iterator(); it.hasNext();) {
            Core c = it.next();
            if (c.shots.isEmpty()) { it.remove(); continue; }
            // seen() adjusts born/slip as move packets catch up. It must not reorder the source's bullets.
            c.shots.sort(java.util.Comparator.comparingLong((Shot s) -> s.firstSeen).reversed());
            Shot youngest = c.shots.getFirst();
            double idle = Math.max(0, level.getGameTime() + partial - youngest.firstSeen - 2.5);
            Vec3 muzzle = idle == 0 ? muzzle(youngest.e, partial) : c.muzzle;
            if (muzzle == null) muzzle = new Vec3(youngest.qx + youngest.ox, youngest.qy + youngest.oy, youngest.qz + youngest.oz);
            List<Vec3> curve = new ArrayList<>();
            curve.add(muzzle);
            Vec3 forward = new Vec3(youngest.lineVx, youngest.lineVy, youngest.lineVz).normalize();
            for (Shot s : c.shots) {
                Vec3 p = corePoint(s, level, s.ticks + s.lead);
                Vec3 end = s.mobAt != null ? s.mobAt : s.hit != null ? s.hit.getLocation() : null;
                if (end != null && s.done) p = end;
                // A late spawn can still be behind the visible barrel. It must not fold the curve back into it.
                if (p.subtract(curve.getLast()).dot(forward) > 1e-5) curve.add(p);
                if (end != null && s.done) break;
            }
            Shot oldest = c.shots.getLast();
            if (!oldest.done) {
                Vec3 p = corePoint(oldest, level, oldest.ticks + oldest.lead + 1F);
                if (p.subtract(curve.getLast()).dot(forward) > 1e-5) curve.add(p);
            }
            if (curve.size() < 2) continue;
            // Clip from the muzzle as well: path[0] may already be beyond a close target when first known.
            List<Vec3> clipped = new ArrayList<>();
            clipped.add(muzzle);
            for (int i = 1; i < curve.size(); i++) {
                Vec3 a = clipped.getLast(), b = curve.get(i);
                BlockHitResult hit = PassableClip.clip(level, a, b);
                boolean stop = hit.getType() == HitResult.Type.BLOCK;
                if (stop) b = hit.getLocation();
                Vec3 m = meet(level, a, b, i == 1, youngest.owner, youngest);
                if (m != null) { b = m; stop = true; }
                clipped.add(b);
                if (stop) break;
            }
            Vec3 motion = c.muzzle == null ? Vec3.ZERO : muzzle.subtract(c.muzzle);
            int index = 0;
            double traversed = 0, next = 0.5 / PER_BLOCK;
            float day = VoxelFire.sky(level, muzzle.x, muzzle.y, muzzle.z) * VoxelFire.daylight;
            for (int segment = 1; segment < clipped.size(); segment++) {
                Vec3 a = clipped.get(segment - 1), b = clipped.get(segment);
                double length = a.distanceTo(b);
                while (next < traversed + length && index < PATH * MOST) {
                    double u = (next - traversed) / length;
                    Vec3 p = a.lerp(b, u);
                    float age = (float) (next / Math.max(1e-6, youngest.mult * 20));
                    float spread = spreadOf(youngest.fuel, age, youngest.mult, age * 20), cone = coneOf(youngest.fuel, age, youngest.topaz);
                    Vec3 tangent = b.subtract(a).normalize(), right = new Vec3(tangent.z, 0, -tangent.x).normalize();
                    if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
                    Vec3 up = tangent.cross(right);
                    double across = (hash(c.seed, index, 1) * 2 - 1) * spread + gauss(c.seed, index, 2) * cone;
                    double vertical = (hash(c.seed, index, 3) * 2 - 1) * spread + gauss(c.seed, index, 4) * cone * 0.5;
                    p = p.add(right.scale(across)).add(up.scale(vertical)).add(0, curlOf(youngest.fuel, age), 0);
                    double weight = Math.max(0, 1 - next / Math.max(BEND, 2 * youngest.mult));
                    double falling = youngest.hy - youngest.grav * Math.max(0, Math.floor(age * 20 - 1));
                    double speed = 20 * youngest.mult * Math.sqrt(youngest.hx * youngest.hx + falling * falling + youngest.hz * youngest.hz);
                    double velocity = speed + motion.length() * weight / dt;
                    if (index < c.previous.size()) {
                        Vec3 old = c.previous.get(index).add(motion.scale(weight));
                        Vec3 delta = p.subtract(old);
                        // Packet changes alter the target curve, not the rendered sample's physical speed.
                        if (delta.lengthSqr() > speed * speed * dt * dt) p = old.add(delta.normalize().scale(speed * dt));
                        c.previous.set(index, p);
                    } else c.previous.add(p);
                    // No more spawn packets: the tail leaves the nozzle too, instead of feeding it for the whole
                    // life of the last bullet. Its samples keep their indices while that empty tail grows.
                    if (next >= idle * youngest.mult) {
                        if (acup.gunfeel.ParticleStandHooks.ON) FireStreamProbe.cube(c.seed, index, false, p.x, p.y, p.z, velocity, velocity);
                        float hot = day * young((float) next);
                        int ramp = RAMP[youngest.fuel];
                        VoxelFire.SIM.spawn(p.x, p.y, p.z, 0F, 0F, 0F, 1F, p.y - 1, ramp, 0F, 0F, day * (1 - hot), HOLD[youngest.fuel] + (WHITE - HOLD[youngest.fuel]) * hot);
                        if (hot > 0) halo(p.x, p.y, p.z, ramp, hot, VoxelFire.RNG);
                    }
                    next += 1.0 / PER_BLOCK;
                    index++;
                }
                traversed += length;
            }
            while (c.previous.size() > index) c.previous.removeLast();
            c.muzzle = muzzle;
        }
    }

    // a bullet's piece of the core: its drops from it to the next bullet fired (the nozzle for the youngest), tongues off
    // them, the drops that burn out or break off
    private static void core(Shot s, float dt, float partial, float day, ClientLevel level, boolean ahead) {
        var r = VoxelFire.RNG;
        int f = s.fuel, ramp = RAMP[f];
        float age = s.age(), last = s.last < 0 ? age : s.last;
        if (!ahead) s.last = age;
        // where it is drawn: bent toward the gun's muzzle near the gun
        float k0 = s.bend();
        double bx0 = s.px + s.ox * k0 + s.cx, by0 = s.py + s.oy * k0 + s.cy, bz0 = s.pz + s.oz * k0 + s.cz;
        boolean nozzle = nozzleHit(s, s.ticks);
        // its piece: to the next bullet (bent as it is), or (the youngest, just out) back to the muzzle now
        double ex, ey, ez;
        if (ahead) {
            // (no further than its bullet goes: where it ends, it ends)
            float on = s.over ? Math.min(s.ticks + 1F, s.steps) : s.ticks + 1F;
            Vec3 a = s.aimed ? s.lineAt(level, on) : s.point(level, on);
            ex = a.x + s.ox * k0;
            ey = a.y + s.oy * k0;
            ez = a.z + s.oz * k0;
        } else {
            Vec3 m = s.younger == null && s.ticks <= 2.5F ? muzzle(s.e, partial) : null;
            double mx = m != null ? m.x : s.qx + s.ox, my = m != null ? m.y : s.qy + s.oy, mz = m != null ? m.z : s.qz + s.oz;
            if (nozzle) {
                Vec3 at = s.mobAt != null ? s.mobAt : s.hit.getLocation();
                Vec3 d = at.subtract(mx, my, mz).normalize().scale((double) MOST / PER_BLOCK);
                bx0 = mx + d.x; by0 = my + d.y; bz0 = mz + d.z;
                ex = mx; ey = my; ez = mz;
            } else {
                Vec3 b = corePoint(s, level, s.ticks - 1);
                Vec3 e = s.younger != null && s.younger.born - s.born == 1
                        ? corePoint(s.younger, level, s.younger.ticks - 1) : corePoint(s, level, s.ticks - 2);
                bx0 = b.x; by0 = b.y; bz0 = b.z;
                ex = e.x; ey = e.y; ez = e.z;
            }
            // the pilot tongue at the muzzle while it fires
            if (s.younger == null && f != BALEFIRE && s.ticks <= 2.5F && r.next() < 60F * dt)
                VoxelFire.SIM.spawn(mx + r.range(-0.04F, 0.04F), my + r.range(-0.04F, 0.04F), mz + r.range(-0.04F, 0.04F), (float) s.lineVx * 2F + r.range(-0.2F, 0.2F),
                        r.range(0.2F, 0.6F), (float) s.lineVz * 2F + r.range(-0.2F, 0.2F), r.range(0.15F, 0.3F), my - 2, FireCubes.FIRE, r.next() * 100F, 0.6F, 0F);
        }
        if (ahead) {
            Vec3 b = corePoint(s, level, s.ticks - 1);
            bx0 = b.x; by0 = b.y; bz0 = b.z;
        }
        double dx = ex - bx0, dy = ey - by0, dz = ez - bz0, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) return;
        // across the stream: two ways at right angles to it (its line's)
        double fx = s.lineVx, fy = s.lineVy, fz = s.lineVz, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl < 1e-6) {
            fx = 0;
            fy = 0;
            fz = 1;
            fl = 1;
        }
        fx /= fl;
        fy /= fl;
        fz /= fl;
        double ux = fz, uz = -fx, ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double wx = fy * uz, wy = fz * ux - fx * uz, wz = -fy * ux;
        // the spread across the stream, its cone and (gas) its tip's curl, at this bullet and at its piece's other end (the
        // next bullet's, the muzzle's, a tick on): between them they go as the age does, not a step at each bullet (the
        // owner 11-20: the gas, a bullet two and a half blocks on a tick, went out in blocks)
        float flown = age * 20F;
        float age1 = nozzle ? 0F : ahead ? age + 0.05F : Math.max(0, age - 0.05F);
        float ticks1 = age1 * 20F;
        double mult1 = ahead || s.younger == null ? s.mult : s.younger.mult;
        float spread0 = spreadOf(f, age, s.mult, s.ticks), spread1 = spreadOf(f, age1, mult1, ticks1);
        float cone0 = coneOf(f, age, s.topaz), cone1 = coneOf(f, age1, s.topaz);
        double curl0 = curlOf(f, age), curl1 = curlOf(f, age1);
        float spread = Math.max(spread0, spread1), cone = Math.max(cone0, cone1);
        boolean gas = f == GAS;
        int n = nozzle ? MOST : Math.min(MOST, Math.max(1, Math.round((float) s.mult * PER_BLOCK * (ahead ? 2 : 1))));
        float dieAfter = 0.1F, die = DIE[f];
        // the day's blinding near the gun (none at night, where it is light added anyway): how far from the gun this
        // bullet is (a tick out of it when first seen), its piece's way toward the gun (or on, ahead)
        float blind = s.daybreaker ? 0F : day, fromGun = (s.ticks + 1F) * (float) s.mult;
        float tvx = (float) s.lineVx * 20F, tvy = (float) s.lineVy * 20F, tvz = (float) s.lineVz * 20F;
        double visible = nozzle ? (s.mobAt != null ? s.mobAt : s.hit.getLocation()).distanceTo(new Vec3(ex, ey, ez))
                : !ahead && s.ticks < 1 ? len * s.ticks : len;
        if (nozzle) {
            float fullAge = (float) (len / Math.max(1e-6, s.mult * 20));
            spread0 = spreadOf(f, fullAge, s.mult, fullAge * 20);
            spread1 = 0F;
            cone0 = coneOf(f, fullAge, s.topaz);
            cone1 = coneOf(f, 0, s.topaz);
            curl0 = curlOf(f, fullAge);
            curl1 = 0;
        }
        for (int j = 0; j < n; j++) {
            long seed = ahead ? s.seed ^ 0x5DEECE66DL : s.seed;
            // each drop's fixed share of its piece; what has not left the nozzle yet is not drawn
            float u = (j + 0.5F) / n;
            float t = ahead ? u : 1F - u;
            if (nozzle && u * len > visible) continue;
            if (!ahead && !nozzle && s.ticks < 1 && u < 1F - s.ticks) continue;
            float sp = spread0 + (spread1 - spread0) * t, cn = cone0 + (cone1 - cone0) * t, a, b;
            if (gas) {
                float rho = sp * (float) Math.sqrt(hash(seed, j, 1)), th = hash(seed, j, 2) * 6.2831855F;
                a = rho * (float) Math.cos(th) + (hash(seed, j, 3) * 2F - 1F) * cn;
                b = rho * (float) Math.sin(th) + (hash(seed, j, 4) * 2F - 1F) * cn;
            } else {
                a = (hash(seed, j, 1) * 2F - 1F) * sp + gauss(seed, j, 2) * cn;
                b = (hash(seed, j, 3) * 2F - 1F) * sp + gauss(seed, j, 4) * cn * 0.5F;
            }
            double curl = curl0 + (curl1 - curl0) * t;
            double x = bx0 + dx * t + ux * a + wx * b, y = by0 + dy * t + wy * b + curl, z = bz0 + dz * t + uz * a + wz * b;
            if (!ahead && die > 0F && flown > 2F) {
                // the drop's end in the air: past 2 blocks it goes at the demo's rate
                float end = dieAfter + (float) (-Math.log(1F - hash(s.seed, j, 5) * 0.999F) / die);
                if (age >= end) {
                    // (a thick fuel's drops that fall off are the server's lumps: FireLumps, VoxelFire.lumps)
                    if (last < end) puff(x, y, z, STICK[f] ? 2 : 4, ramp, tvx, tvy, tvz, y - 3, day);
                    continue;
                }
            }
            // by day its first blocks out of the nozzle blinding (the owner 11-19: as in life, not a coloured strip):
            // white-hot (the gas's blue-white), its light added to the frame as at night, a glow round it
            float hot = blind > 0F ? blind * young(nozzle ? u * (float) len : fromGun - (float) s.mult + (ahead ? t : -t) * (float) len) : 0F;
            // The joined curve above owns gas and napalm's visible core; their shedding times stay here.
            if (!sampledCore(s)) {
                if (acup.gunfeel.ParticleStandHooks.ON) {
                    Shot o = s.younger;
                    double v0 = 20 * Math.sqrt(s.lineVx * s.lineVx + s.lineVy * s.lineVy + s.lineVz * s.lineVz);
                    double v1 = o == null || ahead ? v0 : 20 * Math.sqrt(o.lineVx * o.lineVx + o.lineVy * o.lineVy + o.lineVz * o.lineVz);
                    FireStreamProbe.cube(s.seed, nozzle ? j + MOST : j, ahead, x, y, z, v0, v1);
                }
                if (hot <= 0F) VoxelFire.SIM.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day, HOLD[f]);
                else {
                    VoxelFire.SIM.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day * (1F - hot), HOLD[f] + (WHITE - HOLD[f]) * hot);
                    halo(x, y, z, ramp, hot, r);
                }
            }
        }
        // tongues off the core: the demo's per drop, so per block of it
        s.carry += FLAMES[f] * PER_BLOCK * (float) visible * dt * VoxelFire.density();
        int k = (int) s.carry;
        s.carry -= k;
        for (int i = 0; i < k; i++) {
            float t = ahead ? r.next() : 1F - r.next() * (float) (visible / len);
            // across all the stream, not in its level only (the owner 11-20: the gas's were a flat sheet, a line seen
            // from behind the gun)
            float reach = spread0 + (spread1 - spread0) * t + cone0 + (cone1 - cone0) * t, rho = reach * (float) Math.sqrt(r.next()), th = r.next() * 6.2831855F;
            float a = rho * (float) Math.cos(th), b = rho * (float) Math.sin(th);
            double curl = curl0 + (curl1 - curl0) * t;
            double x = bx0 + dx * t + ux * a + wx * b, y = by0 + dy * t + wy * b + curl, z = bz0 + dz * t + uz * a + wz * b;
            float vx = tvx * 0.2F + r.range(-0.6F, 0.6F), vy = tvy * 0.2F + r.range(0F, 1F), vz = tvz * 0.2F + r.range(-0.6F, 0.6F), life = r.range(0.3F, 0.7F);
            // its way on along the stream no further than the block ahead (its piece runs back to the gun, or ahead on)
            double behind = (s.px + s.cx - bx0) * fx + (s.py + s.cy - by0) * fy + (s.pz + s.cz - bz0) * fz;
            double room = (nozzle ? visible - (1 - t) * len : s.free + behind + (ahead ? -t : t) * len) - 0.05, on = vx * fx + vy * fy + vz * fz;
            if (on * life > room) {
                double cut = on - Math.max(0.0, room) / life;
                vx -= (float) (fx * cut);
                vy -= (float) (fy * cut);
                vz -= (float) (fz * cut);
            }
            double tongueX = x + r.range(-0.05F, 0.05F), tongueY = y + r.range(-0.05F, 0.05F), tongueZ = z + r.range(-0.05F, 0.05F);
            float tongueSeed = r.next() * 100F;
            if (acup.gunfeel.ParticleStandHooks.ON) FireStreamProbe.tongue(tongueX, tongueY, tongueZ, vx, vy, vz, life, y - 3, ramp, tongueSeed);
            VoxelFire.SIM.spawn(tongueX, tongueY, tongueZ, vx, vy, vz, life, y - 3, ramp, tongueSeed, 1F, day);
        }
    }

    /** Blocks a cube off the stream may fly on ahead of it at most (a gas tongue's: ten blocks a second, 0.7 s). */
    static final double TONGUE_REACH = 8;

    // how far from a place on along a way (vx, vy, vz) the first block's collision shape is, at most {@code most}
    private static double freeAhead(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, double most, Entity e) {
        double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (l < 1e-9) return most;
        Vec3 from = new Vec3(x, y, z), to = from.add(vx / l * most, vy / l * most, vz / l * most);
        BlockHitResult hit = PassableClip.clip(level, from, to);
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(from) : most;
    }

    // the stream's spread across at an age (the demo's, and as wide as the bullets go off the aim: their mean a and a
    // half, the same for each bullet, so the cone does not go with any one's spread)
    private static float spreadOf(int f, float age, double mult, float ticks) {
        return Math.max(SPREAD[f] * age * 20F, 1.5F * OFF[f] * (float) mult * ticks);
    }

    private static float coneOf(int f, float age, boolean topaz) {
        return CONE[f] * 0.86F * (float) Math.pow(Math.max(0F, age - 0.15F), 1.5) + (topaz ? 0.05F : 0F);
    }

    // the gas torch's tip curls up (the demo's 9 b/s² past 0.12 s)
    private static double curlOf(int f, float age) {
        return f == GAS ? 4.5 * Math.max(0F, age - 0.12F) * Math.max(0F, age - 0.12F) : 0;
    }

    // the stand's: how far the hits were from the stream's end drawn (its spread at its end, a wrong lag in a turn)
    private static double tipSum, tipMost;
    private static int tipN;

    // a splash from where the stream's end is drawn to where its bullet hit: a few short-lived cubes on the way, on to it
    private static void splash(Vec3 from, Vec3 to, int ramp, float day) {
        double d = from.distanceTo(to);
        if (acup.gunfeel.ParticleStandHooks.ON) {
            tipSum += d;
            tipMost = Math.max(tipMost, d);
            tipN++;
        }
        if (d < 0.12) return;
        var r = VoxelFire.RNG;
        int n = Math.min(6, (int) Math.round(d * PER_BLOCK * 0.6));
        float k = (float) (4.0 / d);
        for (int i = 0; i < n; i++) {
            double f = (i + r.next()) / Math.max(1, n);
            double x = from.x + (to.x - from.x) * f, y = from.y + (to.y - from.y) * f, z = from.z + (to.z - from.z) * f;
            VoxelFire.SIM.spawn(x, y, z, (float) (to.x - from.x) * k * 0.25F, (float) (to.y - from.y) * k * 0.25F, (float) (to.z - from.z) * k * 0.25F, r.range(0.15F, 0.3F),
                    y - 1, ramp, r.next() * 100F, 0F, day);
        }
    }

    /** The colour (a ramp's age) of the stream white-hot at the nozzle by day: its first, nearly white (gas: blue-white). */
    static final float WHITE = 0.045F;
    /** Glow cubes round each white-hot core cube (at its hottest), and their colour: the ramp's first, faint. */
    static final float HALO = 3F, HALO_HELD = 0.015F;

    // how hot (white, its light added) the stream is by day at a distance from the gun: all of it to 2.5 blocks, none
    // past 4
    static float young(float d) {
        float x = Math.max(0F, Math.min(1F, (d - 2.5F) / 1.5F));
        return 1F - x * x * (3F - 2F * x);
    }

    // a glow round a white-hot core cube: faint white cubes about it, a third of a block out at most, drawn a frame
    // each (new each frame, so it shimmers); their light added by day too
    private static void halo(double x, double y, double z, int ramp, float hot, VoxelFire.Rng r) {
        float e = HALO * hot;
        int m = (int) e;
        if (r.next() < e - m) m++;
        for (int i = 0; i < m; i++) {
            float ax = r.range(-1F, 1F), ay = r.range(-1F, 1F), az = r.range(-1F, 1F), d2 = ax * ax + ay * ay + az * az;
            if (d2 > 1F || d2 < 0.05F) continue;
            VoxelFire.SIM.spawn(x + ax * 0.3, y + ay * 0.3, z + az * 0.3, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, 0F, HALO_HELD);
        }
    }

    // about a normal spread (-2..2): three fixed randoms of a drop summed
    private static float gauss(long seed, int drop, int use) {
        return (hash(seed, drop, use) + hash(seed, drop, use + 10) + hash(seed, drop, use + 20)) * 2F - 3F;
    }

    // the Daybreaker's shot: a ball of fire with a tail along the way it came this frame
    private static void ball(Shot s, float dt, float partial, float day) {
        var r = VoxelFire.RNG;
        int ramp = RAMP[s.fuel];
        for (int i = 0; i < 48; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F);
            if (dx * dx + dy * dy + dz * dz > 1F) continue;
            VoxelFire.SIM.spawn(s.px + dx * 0.28, s.py + dy * 0.28, s.pz + dz * 0.28, 0F, 0F, 0F, 1F, s.py - 1, ramp, 0F, 0F, day, r.range(0.02F, 0.25F));
        }
        s.carry += 220F * dt * VoxelFire.density();
        int k = (int) s.carry;
        s.carry -= k;
        float tvx = (float) s.vx * 20F, tvy = (float) s.vy * 20F, tvz = (float) s.vz * 20F;
        for (int i = 0; i < k; i++) {
            float t = r.next();
            double x = s.lx + (s.px - s.lx) * t, y = s.ly + (s.py - s.ly) * t, z = s.lz + (s.pz - s.lz) * t;
            VoxelFire.SIM.spawn(x + r.range(-0.2F, 0.2F), y + r.range(-0.2F, 0.2F), z + r.range(-0.2F, 0.2F), -tvx * 0.05F + r.range(-0.5F, 0.5F),
                    -tvy * 0.05F + r.range(0F, 0.8F), -tvz * 0.05F + r.range(-0.5F, 0.5F), r.range(0.3F, 0.7F), y - 3, ramp, r.next() * 100F, 1F, day);
        }
    }

    // fuel stuck on walls: burns there, runs down faster and faster, drips; at the wall's foot a small pool
    private static void spots(ClientLevel level, float dt) {
        var r = VoxelFire.RNG;
        spotsLast = SPOTS.size();
        if (dt <= 0F) return;
        float per = FireFuel.CUBES * dt * VoxelFire.density() * 1.5F;
        for (int i = SPOTS.size() - 1; i >= 0; i--) {
            Spot w = SPOTS.get(i);
            int ramp = RAMP[w.fuel];
            w.f -= dt / w.burn;
            w.v = Math.min(Math.max(1.2F, w.v), w.v + 0.15F * dt);
            w.y -= w.v * dt;
            float day = VoxelFire.sky(level, w.x + w.nx * 0.5, w.y, w.z + w.nz * 0.5) * VoxelFire.daylight;
            // the face ends over the ground (a hanging block): it drips off its bottom, burning
            if (w.y <= w.bottom + 0.08 && w.bottom > w.foot + 0.13) {
                VoxelFire.SIM.spawn(w.x + w.nx * 0.06, w.bottom, w.z + w.nz * 0.06, w.nx * r.range(0.15F, 0.4F), 0F, w.nz * r.range(0.15F, 0.4F), 3F, w.foot, ramp,
                        r.next() * 100F, FALL, day, -HOLD[w.fuel]);
                SPOTS.remove(i);
                continue;
            }
            if (w.y <= w.foot + 0.08) {
                float until = VoxelFire.clock + w.burn * 0.5F;
                int c = FireFuel.PER_BLOCK;
                double px = w.x + w.nx * r.range(0.1F, 0.35F), pz = w.z + w.nz * r.range(0.1F, 0.35F);
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++)
                    POOLS.add(new Pool((int) Math.floor(px * c) + a, (int) Math.floor(pz * c) + b, w.foot, ramp, until, Math.max(0F, w.f) * 0.5F));
                SPOTS.remove(i);
                continue;
            }
            if (w.f <= 0F) {
                SPOTS.remove(i);
                continue;
            }
            // the thick fuel's lump itself, seen under its flames (redder as it burns down)
            if (STICK[w.fuel]) VoxelFire.SIM.spawn(w.x + w.nx * 0.03, w.y, w.z + w.nz * 0.03, 0F, 0F, 0F, 1F, w.foot, ramp, 0F, 0F, day,
                    HOLD[w.fuel] + 0.12F * (1F - Math.min(1F, w.f)));
            float e = per * w.f;
            int m = (int) e;
            if (r.next() < e - m) m++;
            for (int k = 0; k < m; k++) {
                float along = r.range(-0.08F, 0.08F), lat = r.range(-0.15F, 0.15F);
                VoxelFire.SIM.spawn(w.x + w.nx * 0.03 + w.nz * along, w.y + r.range(-0.08F, 0.08F), w.z + w.nz * 0.03 - w.nx * along,
                        w.nx * r.range(0.1F, 0.4F) + w.nz * lat, r.range(0.3F, 0.8F), w.nz * r.range(0.1F, 0.4F) - w.nx * lat, r.range(0.4F, 1.0F), w.foot, ramp,
                        r.next() * 100F, 1F, day);
                if (acup.gunfeel.ParticleStandHooks.ON) VoxelFire.standSupport(2, w.x + w.nx * 0.03 + w.nz * along, w.y, w.z + w.nz * 0.03 - w.nx * along, w.nx, w.nz);
            }
            // a burning drip off it now and then
            w.drip += 0.6F * dt;
            if (w.drip >= 1F || r.next() < 0.6F * dt) {
                w.drip = 0F;
                VoxelFire.SIM.spawn(w.x + w.nx * 0.06, w.y, w.z + w.nz * 0.06, w.nx * r.range(0.15F, 0.4F), 0F, w.nz * r.range(0.15F, 0.4F), 3F, w.foot, ramp,
                        r.next() * 100F, FALL, day, -HOLD[w.fuel]);
            }
            if (i % 3 == 0) FireLight.candidate(w.x + w.nx * 0.5, w.y, w.z + w.nz * 0.5, 0.3, ramp == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
        }
        // the pools at the walls' feet: their cells of the burning ground held till they burn out
        for (int i = POOLS.size() - 1; i >= 0; i--) {
            Pool p = POOLS.get(i);
            if (VoxelFire.clock > p.until) {
                POOLS.remove(i);
                continue;
            }
            int idx = VoxelFire.FUEL.find(FireFuel.key(p.cx, p.cz, p.y, p.ramp));
            if (idx < 0) {
                idx = VoxelFire.FUEL.touch(p.cx, p.cz, p.y, p.ramp);
                VoxelFire.FUEL.base[idx] = Math.min(1F, p.fuel);
                VoxelFire.FUEL.add(idx, p.fuel);
                VoxelFire.FUEL.sky[idx] = VoxelFire.sky(level, (p.cx + 0.5) / FireFuel.PER_BLOCK, p.y + 0.5, (p.cz + 0.5) / FireFuel.PER_BLOCK);
            }
            VoxelFire.FUEL.hold(idx, VoxelFire.clock);
        }
    }

    // the stand's: how the core goes side to side (the thrower aims along +z): the drawn core's x off its mean past the
    // first 3 blocks (its tip too) and the bullets' own; how far each bullet's drawn place went across its way since
    // last frame (a still gun's: none; in a turn too, each is on its own line), the most of it; how far each is off the
    // straight between the bullets either side of it (a zigzag)
    private static double wobX, wobSq, realX, realSq, jumpSq, jumpMost, zigSum, zigMost;
    private static int wobN, jumpN, zigN;

    private static void wobble() {
        for (Shot s : LIVE) {
            if (s.daybreaker) continue;
            double k0 = s.bend(), x = s.px + s.ox * k0 + s.cx, y = s.py + s.oy * k0 + s.cy, z = s.pz + s.oz * k0 + s.cz;
            double fx = s.px - s.path[0], fz = s.pz - s.path[2];
            boolean past = fx * fx + fz * fz >= 9;
            if (past) {
                wobX += x;
                wobSq += x * x;
                realX += s.px;
                realSq += s.px * s.px;
                wobN++;
                if (!Double.isNaN(s.wasX)) {
                    double ux = s.lineVx, uy = s.lineVy, uz = s.lineVz, ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
                    if (ul > 1e-6) {
                        ux /= ul;
                        uy /= ul;
                        uz /= ul;
                        double mx = x - s.wasX, my = y - s.wasY, mz = z - s.wasZ, on = mx * ux + my * uy + mz * uz;
                        double ax = mx - on * ux, ay = my - on * uy, az = mz - on * uz, across = ax * ax + ay * ay + az * az;
                        jumpSq += across;
                        jumpMost = Math.max(jumpMost, Math.sqrt(across));
                        jumpN++;
                    }
                }
                Shot y1 = s.younger;
                Shot o = null;
                for (Shot q : LIVE) if (q.younger == s) o = q;
                if (o != null && y1 != null) {
                    double ox = o.px + o.cx - (y1.px + y1.cx), oy = o.py + o.cy - (y1.py + y1.cy), oz = o.pz + o.cz - (y1.pz + y1.cz), ol = ox * ox + oy * oy + oz * oz;
                    double px = x - (y1.px + y1.cx), py = y - (y1.py + y1.cy), pz = z - (y1.pz + y1.cz);
                    double f = ol < 1e-9 ? 0 : Math.max(0, Math.min(1, (px * ox + py * oy + pz * oz) / ol));
                    double qx = px - ox * f, qy = py - oy * f, qz = pz - oz * f, off = Math.sqrt(qx * qx + qy * qy + qz * qz);
                    zigSum += off;
                    zigMost = Math.max(zigMost, off);
                    zigN++;
                }
            }
            s.wasX = past ? x : Double.NaN;
            s.wasY = y;
            s.wasZ = z;
        }
    }

    /** The stand's: the core's side-to-side since last asked (FireStream.wobble). */
    static String wobbleReport() {
        double mean = wobN == 0 ? 0 : wobX / wobN, rmean = wobN == 0 ? 0 : realX / wobN;
        String r = String.format(java.util.Locale.ROOT,
                "lateral_rms %.3f bullets_rms %.3f n %d across_rms %.4f across_most %.3f zig_mean %.4f zig_most %.3f tip_off_mean %.3f tip_off_most %.3f hits %d",
                wobN == 0 ? 0 : Math.sqrt(Math.max(0, wobSq / wobN - mean * mean)), wobN == 0 ? 0 : Math.sqrt(Math.max(0, realSq / wobN - rmean * rmean)), wobN,
                jumpN == 0 ? 0 : Math.sqrt(jumpSq / jumpN), jumpMost, zigN == 0 ? 0 : zigSum / zigN, zigMost, tipN == 0 ? 0 : tipSum / tipN, tipMost, tipN);
        wobX = wobSq = realX = realSq = jumpSq = jumpMost = zigSum = zigMost = tipSum = tipMost = 0;
        wobN = jumpN = zigN = tipN = 0;
        return r + " lag " + lagReport();
    }

    // the stand's: each shooter's lag (ticks) and how many bullets it was found off
    private static String lagReport() {
        StringBuilder b = new StringBuilder();
        for (var en : AIM.int2ObjectEntrySet()) b.append(String.format(java.util.Locale.ROOT, "%d:%.1f/%d ", en.getIntKey(), en.getValue().lag, en.getValue().nLag));
        return b.toString().trim();
    }

    // the stand's: where the streams ended (FireStream's, for its log)
    private static final List<String> ENDS = new ArrayList<>();

    /** The stand's: where the streams ended since last asked, a few of them; how many. */
    /** NTM's guard: ticks before a bullet can hit its own shooter (the flamethrowers' selfDamageDelay). */
    private static final int SELF_GUARD = 20;

    /**
     * Where the way from {@code a} to {@code b} first meets a mob, a player or another thing the server's bullet hits
     * (pickable, alive, no projectile; not {@code owner}), null: none. NTM tests their boxes 0.3 wider; a mob or player
     * whose model is caught, its parts' boxes (ModelHits, as the server's and Tracers' tests), and not its own box.
     * {@code first}: the way's start may be inside one (at the gun).
     */
    static Vec3 meet(ClientLevel level, Vec3 a, Vec3 b, boolean first, int owner, Shot s) {
        AABB area = new AABB(a, b).inflate(1.0);
        // NTM's fire hurts a thing not living and flies on (its bullet not removed); a Daybreaker's shell goes in its onImpact
        java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != owner && e != s.e
                && (s.daybreaker || e instanceof net.minecraft.world.entity.LivingEntity)
                && !(e instanceof net.minecraft.world.entity.projectile.Projectile) && !(e instanceof EntityBulletBaseMK4);
        List<Entity> near = level.getEntities((Entity) null, area, filter);
        if (near.isEmpty()) return null;
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : acup.gunfeel.ModelHits.candidates(level, null, near, area, filter)) {
            AABB box = e.getBoundingBox();
            // (a model's mob: its parts are tested, a miss of them is a miss)
            if (!(box instanceof acup.gunfeel.ModelAABB) && acup.gunfeel.ModelHits.hasPose(e)) continue;
            AABB wide = box.inflate(0.3);
            java.util.Optional<Vec3> h = first && wide.contains(a) ? java.util.Optional.of(a) : wide.clip(a, b);
            if (h.isEmpty()) continue;
            double d = h.get().distanceToSqr(a);
            if (d < bestD) {
                bestD = d;
                best = h.get();
                s.mob = e.getId();
            }
        }
        return best;
    }

    // the stand's: each flame bullet's end here (x, y, z, 0 a block 1 a mob 2 the air, the tick)
    private static final java.util.Map<Integer, double[]> STAND_ENDS = new java.util.HashMap<>();

    /**
     * The stand's: the streams' ends here against the server's hits (StickyFuel.STAND_IMPACTS), by the bullet: how far
     * off on blocks and on mobs, and the ends of another kind than the server's (a hit missed or one made up). An end
     * the server has no hit for is waited for 40 ticks (its bullet may still fly there).
     */
    public static String hitsReport(long now) {
        var server = StickyFuel.STAND_IMPACTS;
        int[] n = new int[2], over = new int[2], airAir = {0}, airHit = {0}, hitNone = {0}, wrongKind = {0};
        double[] sum = new double[2], max = new double[2];
        for (var it = STAND_ENDS.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            double[] c = e.getValue(), h = server.get(e.getKey());
            if (h == null) {
                if (now - c[4] < 40) continue;
                if (c[3] == 2) airAir[0]++;
                else hitNone[0]++;
                it.remove();
                continue;
            }
            server.remove(e.getKey());
            it.remove();
            int kind = (int) h[3];
            if (c[3] == 2) {
                airHit[0]++;
                continue;
            }
            if (c[3] != kind) {
                wrongKind[0]++;
                continue;
            }
            double d = Math.sqrt((c[0] - h[0]) * (c[0] - h[0]) + (c[1] - h[1]) * (c[1] - h[1]) + (c[2] - h[2]) * (c[2] - h[2]));
            n[kind]++;
            sum[kind] += d;
            max[kind] = Math.max(max[kind], d);
            if (d > 0.3) over[kind]++;
        }
        return String.format(java.util.Locale.ROOT, "block %d mean %.3f max %.3f over0.3 %d mob %d mean %.3f max %.3f over0.3 %d air_both %d missed_hit %d made_up_hit %d wrong_kind %d",
                n[0], n[0] == 0 ? 0 : sum[0] / n[0], max[0], over[0], n[1], n[1] == 0 ? 0 : sum[1] / n[1], max[1], over[1], airAir[0], airHit[0], hitNone[0], wrongKind[0]);
    }

    public static String ends() {
        int n = ENDS.size();
        String s = n + " " + String.join(" ", new java.util.LinkedHashSet<>(ENDS).stream().limit(10).toList());
        ENDS.clear();
        return s;
    }

    static void clear() {
        SHOTS.clear();
        STAND_ENDS.clear();
        AIM.clear();
        // the server's hits too: a phase with NTM's look leaves all its hits unmatched, and the map stops at 4000
        StickyFuel.STAND_IMPACTS.clear();
        LIVE.clear();
        CORES.clear();
        SPOTS.clear();
        POOLS.clear();
    }

    /** What is drawn gone; the bullets known kept (they are NTM's). */
    static void clearView() {
        CORES.clear();
        SPOTS.clear();
        POOLS.clear();
        for (Shot s : SHOTS.values()) s.last = -1F;
    }
}
