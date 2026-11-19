package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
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
 * NTM's own flame particles off these bullets are not drawn while this draws (MixinFireFlame, MixinFireBullet).
 */
final class FireStream {
    // the demo's AMMO by fuel: ramp, spread (rad), cone, die (/s past 2 blocks), flames (/s a drop), drop (fuel a drop
    // leaves), stick, burn (s), the colour its core is held at
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    private static final int[] RAMP = {FireCubes.DIESEL, FireCubes.GAS, FireCubes.FIRE, FireCubes.BALEFIRE};
    private static final float[] SPREAD = {0.02F, 0.05F, 0.004F, 0.004F}, CONE = {0.9F, 0.5F, 0.08F, 0.08F}, DIE = {1.2F, 0F, 0.25F, 0.25F},
            FLAMES = {26F, 34F, 7F, 7F}, DROP = {0.07F, 0F, 0.11F, 0.11F}, BURN = {5F, 0F, 10F, 15F}, HOLD = {0.2F, 0.05F, 0.2F, 0.2F};
    private static final boolean[] STICK = {false, false, true, true};
    /** The demo's drops a block of stream (its 180 a second at 20 blocks a second). */
    static final int PER_BLOCK = 9;
    /** Drops a bullet's piece of core has at most (a fast sweep pulls a piece long). */
    static final int MOST = 30;
    /** The next bullet fired is joined to this one when within this far (blocks) of where this one was a tick ago. */
    static final double JOIN = 2.5;
    /** The demo's gravity of a falling drop (NTM's 0.02 a tick²), blocks a second². */
    static final float FALL = 8F;

    private static final class Shot {
        final EntityBulletBaseMK4 e;
        final int fuel;
        final boolean topaz, daybreaker;
        // where it was first seen (the nozzle), where it is this frame, a tick's way (blocks), its age (s) last frame
        final double sx, sy, sz;
        double px, py, pz, vx, vy, vz, lx, ly, lz;
        float last = -1F;
        final long seed;
        float carry;
        Shot younger;

        Shot(EntityBulletBaseMK4 e, int fuel, boolean topaz, boolean daybreaker) {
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
            seed = e.getId() * 0x9E3779B97F4A7C15L + 1;
        }

        float age(float partial) {
            return (e.tickCount + partial) / 20F;
        }
    }

    private static final Int2ObjectOpenHashMap<Shot> SHOTS = new Int2ObjectOpenHashMap<>();
    private static final List<Shot> LIVE = new ArrayList<>();

    // burning fuel stuck on a wall (the demo's wallFuel): its place, the way out of the wall, its fuel, its speed down
    private static final class Spot {
        double x, y, z, foot;
        float nx, nz, f, v, burn;
        int fuel;
        float drip;
    }

    private static final List<Spot> SPOTS = new ArrayList<>();

    // fuel run down to a wall's foot (the demo's pool there): a cell of the burning ground held till then
    private record Pool(int cx, int cz, double y, int ramp, float until, float fuel) {
    }

    private static final List<Pool> POOLS = new ArrayList<>();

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
        return c == XFactoryFlamer.flame_daybreaker_diesel || c == XFactoryFlamer.flame_daybreaker_gas || c == XFactoryFlamer.flame_daybreaker_napalm
                || c == XFactoryFlamer.flame_daybreaker_balefire;
    }

    /** A client tick of an NTM bullet (MixinFireBullet): a flame bullet is known from its first; true if it is one. */
    static boolean tick(EntityBulletBaseMK4 b) {
        Shot s = SHOTS.get(b.getId());
        if (s != null) return true;
        int f = fuel(b.config);
        if (f < 0) return false;
        SHOTS.put(b.getId(), new Shot(b, f, topaz(b.config), daybreaker(b.config)));
        return true;
    }

    // a flame bullet gone (the server's word): where it hit, its fuel stuck, splashed or a fireball
    private static void gone(Shot s, ClientLevel level) {
        EntityBulletBaseMK4 b = s.e;
        Vec3 p = b.position();
        double vx = s.vx, vy = s.vy, vz = s.vz;
        if (vx * vx + vy * vy + vz * vz < 1e-6) {
            Vec3 d = b.getDeltaMovement();
            vx = d.x;
            vy = d.y;
            vz = d.z;
        }
        int ramp = RAMP[s.fuel];
        float day = VoxelFire.sky(level, p.x, p.y, p.z) * VoxelFire.daylight;
        Vec3 from = p.subtract(vx * 0.5, vy * 0.5, vz * 0.5), to = p.add(vx * 1.5, vy * 1.5, vz * 1.5);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b));
        boolean block = hit.getType() == HitResult.Type.BLOCK;
        Vec3 at = block ? hit.getLocation() : p;
        if (s.daybreaker) {
            fireball(level, at, ramp, day);
            return;
        }
        float tx = (float) vx * 20F, ty = (float) vy * 20F, tz = (float) vz * 20F;
        if (!block) {
            puff(at.x, at.y, at.z, 3, ramp, tx, ty, tz, at.y - 3, day);
            return;
        }
        Direction face = hit.getDirection();
        if (face == Direction.UP) {
            puff(at.x, at.y + 0.06, at.z, STICK[s.fuel] ? 3 : 2, ramp, tx * 0.3F, 2F, tz * 0.3F, at.y, day);
            return;
        }
        float nx = face.getStepX(), nz = face.getStepZ();
        double ox = at.x + nx * 0.05, oz = at.z + nz * 0.05;
        puff(ox, at.y, oz, 5, ramp, nx * 2F, 0F, nz * 2F, ground(level, ox, at.y, oz, b), day);
        if (!STICK[s.fuel] || face == Direction.DOWN) return;
        // the demo's: each drop that hit stuck there (nine a bullet: three spots of three)
        double foot = ground(level, at.x + nx * 0.1, at.y, at.z + nz * 0.1, b);
        for (int k = 0; k < 3; k++) {
            Spot w = new Spot();
            double along = (VoxelFire.RNG.next() - 0.5) * 0.3;
            w.x = at.x + nx * 0.03 - nz * along;
            w.y = at.y + (VoxelFire.RNG.next() - 0.5) * 0.2;
            w.z = at.z + nz * 0.03 + nx * along;
            w.foot = foot;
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
        for (int i = 0; i < n; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F), len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-3F;
            float sp = r.range(1.5F, 5F) / len;
            VoxelFire.SIM.spawn(at.x + dx * 0.4, at.y + dy * 0.4 + 0.3, at.z + dz * 0.4, dx * sp, dy * sp + 1F, dz * sp, r.range(0.6F, 1.4F), at.y - 1,
                    ramp, r.next() * 100F, 1.3F, day);
        }
        FireLight.candidate(at.x, at.y + 1, at.z, 3, ramp);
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
        shotsLast = 0;
        LIVE.clear();
        for (var it = SHOTS.values().iterator(); it.hasNext();) {
            Shot s = it.next();
            if (s.e.isRemoved() || s.e.level() != level) {
                it.remove();
                // the server took it away (it hit, or burnt out), not a chunk unloaded
                var why = s.e.getRemovalReason();
                if (draw && s.e.level() == level && (why == Entity.RemovalReason.KILLED || why == Entity.RemovalReason.DISCARDED)) gone(s, level);
                continue;
            }
            if (!draw) continue;
            Vec3 p = s.e.getPosition(partial);
            s.px = p.x;
            s.py = p.y;
            s.pz = p.z;
            double vx = s.e.getX() - s.e.xo, vy = s.e.getY() - s.e.yo, vz = s.e.getZ() - s.e.zo;
            if (vx * vx + vy * vy + vz * vz > 1e-6) {
                s.vx = vx;
                s.vy = vy;
                s.vz = vz;
            } else if (s.vx == 0 && s.vy == 0 && s.vz == 0) {
                Vec3 d = s.e.getDeltaMovement();
                s.vx = d.x;
                s.vy = d.y;
                s.vz = d.z;
            }
            s.younger = null;
            LIVE.add(s);
        }
        shotsLast = LIVE.size();
        if (!draw) return;
        // each to the next fired: the youngest near where this one was a tick ago
        for (Shot s : LIVE) {
            if (s.daybreaker) continue;
            double tx = s.px - s.vx, ty = s.py - s.vy, tz = s.pz - s.vz, best = JOIN * JOIN;
            for (Shot o : LIVE) {
                if (o == s || o.fuel != s.fuel || o.daybreaker || o.e.tickCount >= s.e.tickCount) continue;
                double dx = o.px - tx, dy = o.py - ty, dz = o.pz - tz, d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    s.younger = o;
                }
            }
        }
        if (dt > 0F) for (Shot s : LIVE) {
            float day = VoxelFire.sky(level, s.px, s.py, s.pz) * VoxelFire.daylight;
            if (s.daybreaker) ball(s, dt, partial, day);
            else core(s, dt, partial, day);
            s.lx = s.px;
            s.ly = s.py;
            s.lz = s.pz;
        }
        spots(level, dt);
        // a light every few bullets (FireLight joins those near)
        for (int i = 0; i < LIVE.size(); i += 3) {
            Shot s = LIVE.get(i);
            FireLight.candidate(s.px, s.py, s.pz, s.daybreaker ? 1.0 : 0.4, RAMP[s.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
        }
    }

    // a bullet's piece of the core: its drops from it to the next bullet fired (the nozzle for the youngest), tongues off
    // them, the drops that burn out or break off
    private static void core(Shot s, float dt, float partial, float day) {
        var r = VoxelFire.RNG;
        int f = s.fuel, ramp = RAMP[f];
        float age = s.age(partial), last = s.last < 0 ? age : s.last;
        s.last = age;
        // its piece: to the next bullet, or (the youngest, still at the nozzle) to where it was fired from
        double ex, ey, ez;
        if (s.younger != null) {
            ex = s.younger.px;
            ey = s.younger.py;
            ez = s.younger.pz;
        } else {
            double bx = s.sx - s.px, by = s.sy - s.py, bz = s.sz - s.pz, len = Math.sqrt(bx * bx + by * by + bz * bz);
            double most = s.e.tickCount <= 2 ? 1.0 : 0.5;
            if (len > most) {
                double k = most / len;
                bx *= k;
                by *= k;
                bz *= k;
            }
            ex = s.px + bx;
            ey = s.py + by;
            ez = s.pz + bz;
            // the pilot tongue at the nozzle while it fires
            if (f != BALEFIRE && s.e.tickCount <= 2 && r.next() < 60F * dt)
                VoxelFire.SIM.spawn(s.sx + r.range(-0.04F, 0.04F), s.sy + r.range(-0.04F, 0.04F), s.sz + r.range(-0.04F, 0.04F), (float) s.vx * 2F + r.range(-0.2F, 0.2F),
                        r.range(0.2F, 0.6F), (float) s.vz * 2F + r.range(-0.2F, 0.2F), r.range(0.15F, 0.3F), s.sy - 2, FireCubes.FIRE, r.next() * 100F, 0.6F, day);
        }
        double dx = ex - s.px, dy = ey - s.py, dz = ez - s.pz, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        // across the stream: two ways at right angles to it
        double fx = s.vx, fy = s.vy, fz = s.vz, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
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
        float flown = age * 20F, spread = SPREAD[f] * flown, cone = CONE[f] * 0.86F * (float) Math.pow(Math.max(0F, age - 0.15F), 1.5) + (s.topaz ? 0.05F : 0F);
        // the gas torch's tip curls up (the demo's 9 b/s² past 0.12 s)
        double curl = f == GAS ? 4.5 * Math.max(0F, age - 0.12F) * Math.max(0F, age - 0.12F) : 0;
        int n = Math.min(MOST, Math.max(1, (int) Math.round(len * PER_BLOCK)));
        float dieAfter = 0.1F, die = DIE[f];
        float tvx = (float) s.vx * 20F, tvy = (float) s.vy * 20F, tvz = (float) s.vz * 20F;
        for (int j = 0; j < n; j++) {
            float t = (j + hash(s.seed, j, 0)) / n;
            float a = (hash(s.seed, j, 1) * 2F - 1F) * spread + gauss(s.seed, j, 2) * cone;
            float b = (hash(s.seed, j, 3) * 2F - 1F) * spread + gauss(s.seed, j, 4) * cone * 0.5F;
            double x = s.px + dx * t + ux * a + wx * b, y = s.py + dy * t + wy * b + curl, z = s.pz + dz * t + uz * a + wz * b;
            if (die > 0F && flown > 2F) {
                // the drop's end in the air: past 2 blocks it goes at the demo's rate
                float end = dieAfter + (float) (-Math.log(1F - hash(s.seed, j, 5) * 0.999F) / die);
                if (age >= end) {
                    if (last < end) {
                        if (STICK[f]) {
                            puff(x, y, z, 2, ramp, tvx, tvy, tvz, y - 3, day);
                            VoxelFire.SIM.spawn(x, y, z, tvx * 0.6F, tvy * 0.6F, tvz * 0.6F, 3F, ground(s, x, y, z), ramp, r.next() * 100F, FALL, day, -HOLD[f]);
                        } else puff(x, y, z, 4, ramp, tvx, tvy, tvz, y - 3, day);
                    }
                    continue;
                }
            }
            VoxelFire.SIM.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day, HOLD[f]);
        }
        // tongues off the core: the demo's per drop, so per block of it
        s.carry += FLAMES[f] * PER_BLOCK * (float) len * dt * VoxelFire.density();
        int k = (int) s.carry;
        s.carry -= k;
        for (int i = 0; i < k; i++) {
            float t = r.next();
            double x = s.px + dx * t + ux * r.range(-spread - cone, spread + cone), y = s.py + dy * t + curl, z = s.pz + dz * t + uz * r.range(-spread - cone, spread + cone);
            VoxelFire.SIM.spawn(x + r.range(-0.05F, 0.05F), y + r.range(-0.05F, 0.05F), z + r.range(-0.05F, 0.05F), tvx * 0.2F + r.range(-0.6F, 0.6F),
                    tvy * 0.2F + r.range(0F, 1F), tvz * 0.2F + r.range(-0.6F, 0.6F), r.range(0.3F, 0.7F), y - 3, ramp, r.next() * 100F, 1F, day);
        }
    }

    // a drop's ground: under the bullet's place, found once a bullet (its last frame's: drops break off rarely)
    private static double ground(Shot s, double x, double y, double z) {
        return ground((ClientLevel) s.e.level(), x, y, z, s.e);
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
            w.v = Math.min(1.2F, w.v + 0.15F * dt);
            w.y -= w.v * dt;
            float day = VoxelFire.sky(level, w.x + w.nx * 0.5, w.y, w.z + w.nz * 0.5) * VoxelFire.daylight;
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
            float e = per * w.f;
            int m = (int) e;
            if (r.next() < e - m) m++;
            for (int k = 0; k < m; k++) {
                float along = r.range(-0.08F, 0.08F), lat = r.range(-0.15F, 0.15F);
                VoxelFire.SIM.spawn(w.x + w.nx * 0.03 + w.nz * along, w.y + r.range(-0.08F, 0.08F), w.z + w.nz * 0.03 - w.nx * along,
                        w.nx * r.range(0.1F, 0.4F) + w.nz * lat, r.range(0.3F, 0.8F), w.nz * r.range(0.1F, 0.4F) - w.nx * lat, r.range(0.4F, 1.0F), w.foot, ramp,
                        r.next() * 100F, 1F, day);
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
            int idx = VoxelFire.FUEL.find(FireFuel.key(p.cx, p.cz, p.y));
            if (idx < 0) {
                idx = VoxelFire.FUEL.touch(p.cx, p.cz, p.y, p.ramp);
                VoxelFire.FUEL.base[idx] = Math.min(1F, p.fuel);
                VoxelFire.FUEL.add(idx, p.fuel);
                VoxelFire.FUEL.sky[idx] = VoxelFire.sky(level, (p.cx + 0.5) / FireFuel.PER_BLOCK, p.y + 0.5, (p.cz + 0.5) / FireFuel.PER_BLOCK);
            }
            VoxelFire.FUEL.hold(idx, VoxelFire.clock);
        }
    }

    static void clear() {
        SHOTS.clear();
        LIVE.clear();
        SPOTS.clear();
        POOLS.clear();
    }

    /** What is drawn gone; the bullets known kept (they are NTM's). */
    static void clearView() {
        SPOTS.clear();
        POOLS.clear();
        for (Shot s : SHOTS.values()) s.last = -1F;
    }
}
