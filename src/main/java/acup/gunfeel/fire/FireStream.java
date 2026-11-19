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
    static final int MOST = 30;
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
        // the stand's: where it was drawn last frame (NaN: not yet)
        double wasX = Double.NaN, wasY, wasZ;

        Shot(EntityBulletBaseMK4 e, int fuel, boolean topaz, boolean daybreaker, long born, Vec3 muzzle, Vec3 aim) {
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
            ox = muzzle == null ? 0 : muzzle.x - (sx - mx * mult);
            oy = muzzle == null ? 0 : muzzle.y - (sy - my * mult);
            oz = muzzle == null ? 0 : muzzle.z - (sz - mz * mult);
            // its heading off the aim (NTM's spread of it): drawn on the aim, the stream does not go from side to side
            // with each bullet's own (the owner 11-19: a straight stream, the spread left as it is)
            double len = Math.sqrt(mx * mx + my * my + mz * mz);
            if (aim != null && len > 1e-6 && !daybreaker) {
                dx = mx - aim.x * len;
                dy = my - aim.y * len;
                dz = mz - aim.z * len;
                // (a turn since it was fired: its own heading. Past a tenth of a radian, or three times the bullet's
                // spread: gas and topaz spread 0.05 a side, and a tenth took one bullet in seven for a turn)
                double turn = Math.max(0.1, 3 * (c == null ? 0 : c.spread));
                if (dx * dx + dy * dy + dz * dz > turn * turn * len * len) dx = dy = dz = 0;
                double off = Math.sqrt(dx * dx + dy * dy + dz * dz) / len;
                OFF[fuel] = OFF[fuel] * 0.9F + (float) off * 0.1F;
            }
        }

        /** Its heading off the aim (a tick's way, as the motion), 0 when it is not known. */
        double dx, dy, dz;
        /** Where it is drawn from where it is, now (at): on the aim. */
        double cx, cy, cz;

        // how far its drawing is put back onto the aim at t ticks (times its heading off it): all of it in flight, none
        // at its end (the last 2.5 blocks to where it hit, 1 to 3 ticks: its fire is where it hit; gas flies 2.5 a tick
        // and 4 ticks, and 3 ticks of it were the whole stream on the bullets' own way)
        double onAim(float t) {
            double win = Math.max(1, Math.min(3, 2.5 / Math.max(0.1, mult)));
            double keep = over ? Math.max(0, Math.min(1, 1 - (steps - t) / win)) : 0;
            keep = keep * keep * (3 - 2 * keep);
            return -mult * Math.max(0, t) * (1 - keep);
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
            BlockHitResult h = level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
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
                if (meet(level, a, b, steps == 1, steps >= SELF_GUARD ? -1 : owner, this) == null) {
                    steps--;
                    my += grav;
                    over = false;
                    mob = -1;
                    mobAt = null;
                    while (!over && steps < (int) t + 4) step(level);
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
            double back = onAim(t);
            cx = dx * back;
            cy = dy * back;
            cz = dz * back;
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
                over = false;
                hit = null;
                mob = -1;
                mobAt = null;
                done = false;
                tk = k1;
            }
            tx = t.x;
            ty = t.y;
            tz = t.z;
            // drawn a tick or more off the server's: on its time again
            long now = level.getGameTime();
            if (Math.abs(now - born - tk) >= 2) born = now - tk;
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

    private static final Int2ObjectOpenHashMap<Shot> SHOTS = new Int2ObjectOpenHashMap<>();
    private static final List<Shot> LIVE = new ArrayList<>();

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
        if (s == null) {
            int f = fuel(b.config);
            if (f < 0) return false;
            var shooter = shooter(b, 1F);
            SHOTS.put(b.getId(), s = new Shot(b, f, topaz(b.config), daybreaker(b.config), b.level().getGameTime(),
                    shooter == null ? null : muzzleOf(shooter, 1F, net.minecraft.client.Minecraft.getInstance()),
                    // where it aimed as it fired (a tick before it was first seen; NTM's bullet takes its heading off the
                    // thrower's yaw and pitch)
                    shooter == null ? null : Vec3.directionFromRotation(shooter.xRotO, shooter.yRotO)));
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
        Vec3 p = new Vec3(s.px, s.py, s.pz);
        double vx = s.vx, vy = s.vy, vz = s.vz;
        int ramp = RAMP[s.fuel];
        float day = VoxelFire.sky(level, p.x, p.y, p.z) * VoxelFire.daylight;
        BlockHitResult hit = atHit ? s.hit : null;
        boolean block = hit != null, onMob = atHit && !block && s.mobAt != null;
        Vec3 at = block ? hit.getLocation() : onMob ? s.mobAt : p;
        if (block) VoxelFire.fed(at.x, at.y, at.z);
        VoxelFire.impact(at.x, at.y, at.z);
        if (acup.gunfeel.ParticleStandHooks.ON) {
            if (ENDS.size() < 400) ENDS.add(String.format(java.util.Locale.ROOT, "(%.2f %.2f %.2f %s)", at.x, at.y, at.z,
                    block ? hit.getDirection().getSerializedName().charAt(0) : onMob ? "mob" : "air"));
            if (STAND_ENDS.size() < 4000) STAND_ENDS.put(b.getId(), new double[] {at.x, at.y, at.z, block ? 0 : onMob ? 1 : 2, level.getGameTime()});
        }
        if (s.daybreaker) {
            fireball(level, at, ramp, day);
            return;
        }
        float tx = (float) vx * 20F, ty = (float) vy * 20F, tz = (float) vz * 20F;
        if (onMob) {
            // splashed on the body (its fuel stuck to it is the server's word: StickyFuel)
            puff(at.x, at.y, at.z, 3, ramp, tx * 0.2F, ty * 0.2F + 0.5F, tz * 0.2F, ground(level, at.x, at.y, at.z, b), day);
            return;
        }
        if (!block) {
            puff(at.x, at.y, at.z, 3, ramp, tx, ty, tz, at.y - 3, day);
            return;
        }
        Direction face = hit.getDirection();
        if (face == Direction.UP) {
            puff(at.x, at.y + 0.06, at.z, STICK[s.fuel] ? 3 : 2, ramp, tx * 0.3F, 2F, tz * 0.3F, at.y, day);
            // a thick fuel's lumps lie where it hit, smouldering (FireCubes' lump)
            if (STICK[s.fuel]) for (int k = 0; k < 2; k++) {
                var r = VoxelFire.RNG;
                VoxelFire.SIM.spawn(at.x + r.range(-0.15F, 0.15F), at.y + FireCubes.LIFT, at.z + r.range(-0.15F, 0.15F), 0F, 0F, 0F, 3F, at.y, ramp, r.next() * 100F, 0F, day,
                        -HOLD[s.fuel]);
            }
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
        // the demo's: each drop that hit stuck there (nine a bullet: three spots of three)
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
        long now = level.getGameTime();
        for (var it = SHOTS.values().iterator(); it.hasNext();) {
            Shot s = it.next();
            boolean removed = s.e.isRemoved();
            if (s.e.level() != level || removed && !draw) {
                it.remove();
                continue;
            }
            if (!draw) continue;
            float t = Math.max(0F, now - s.born + partial);
            s.ticks = t;
            if (s.done) {
                if (removed) it.remove();
                continue;
            }
            if (removed) {
                it.remove();
                // the server took it away (it hit, or burnt out), not a chunk unloaded: where its flight is, or the block
                // it hits within two ticks more (the server's word a little early)
                var why = s.e.getRemovalReason();
                if (why != Entity.RemovalReason.KILLED && why != Entity.RemovalReason.DISCARDED) continue;
                s.at(level, t + 2F);
                if (s.ended(t + 2F) && (s.hit != null || s.mobAt != null)) gone(s, level, true);
                else {
                    s.at(level, t);
                    gone(s, level, false);
                }
                continue;
            }
            s.at(level, t);
            // at its end before the server's word: what it hit, now (the server's bullet hits it this tick)
            if (s.ended(t)) {
                s.done = true;
                gone(s, level, s.hit != null || s.mobAt != null);
                continue;
            }
            s.younger = null;
            s.front = true;
            LIVE.add(s);
        }
        shotsLast = LIVE.size();
        if (!draw) return;
        // each to the next fired: the youngest near where this one was a tick ago (further for a fast one)
        for (Shot s : LIVE) {
            if (s.daybreaker) continue;
            double tx = s.px - s.vx, ty = s.py - s.vy, tz = s.pz - s.vz;
            double join = JOIN * Math.max(1.0, Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz)), best = join * join;
            for (Shot o : LIVE) {
                if (o == s || o.fuel != s.fuel || o.daybreaker || o.born <= s.born) continue;
                double dx = o.px - tx, dy = o.py - ty, dz = o.pz - tz, d = dx * dx + dy * dy + dz * dz;
                if (d < best) {
                    best = d;
                    s.younger = o;
                }
            }
        }
        for (Shot s : LIVE) if (s.younger != null) s.younger.front = false;
        if (acup.gunfeel.ParticleStandHooks.ON) wobble();
        if (dt > 0F) for (Shot s : LIVE) {
            float day = VoxelFire.sky(level, s.px, s.py, s.pz) * VoxelFire.daylight;
            if (s.daybreaker) ball(s, dt, partial, day);
            else {
                core(s, dt, partial, day, level, false);
                // the stream's front on to where its bullet is a tick on: to what it hits, not short of it
                if (s.front) core(s, dt, partial, day, level, true);
            }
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
    private static void core(Shot s, float dt, float partial, float day, ClientLevel level, boolean ahead) {
        var r = VoxelFire.RNG;
        int f = s.fuel, ramp = RAMP[f];
        float age = s.age(), last = s.last < 0 ? age : s.last;
        if (!ahead) s.last = age;
        // where it is drawn: bent toward the gun's muzzle near the gun
        float k0 = s.bend();
        double bx0 = s.px + s.ox * k0 + s.cx, by0 = s.py + s.oy * k0 + s.cy, bz0 = s.pz + s.oz * k0 + s.cz;
        // its piece: to the next bullet (bent as it is), or (the youngest, just out) back to the muzzle now
        double ex, ey, ez;
        if (ahead) {
            Vec3 a = s.point(level, s.ticks + 1F);
            double k = s.onAim(s.ticks + 1F);
            ex = a.x + s.ox * k0 + s.dx * k;
            ey = a.y + s.oy * k0 + s.dy * k;
            ez = a.z + s.oz * k0 + s.dz * k;
        } else if (s.younger != null) {
            float k1 = s.younger.bend();
            ex = s.younger.px + s.younger.ox * k1 + s.younger.cx;
            ey = s.younger.py + s.younger.oy * k1 + s.younger.cy;
            ez = s.younger.pz + s.younger.oz * k1 + s.younger.cz;
        } else {
            Vec3 m = s.ticks <= 2.5F ? muzzle(s.e, partial) : null;
            double mx = m != null ? m.x : s.sx + s.ox, my = m != null ? m.y : s.sy + s.oy, mz = m != null ? m.z : s.sz + s.oz;
            double bx = mx - bx0, by = my - by0, bz = mz - bz0, len = Math.sqrt(bx * bx + by * by + bz * bz);
            double most = s.ticks <= 2.5F ? 1.0 + Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz) : 0.5;
            if (len > most) {
                double k = most / len;
                bx *= k;
                by *= k;
                bz *= k;
            }
            ex = bx0 + bx;
            ey = by0 + by;
            ez = bz0 + bz;
            // the pilot tongue at the muzzle while it fires
            if (f != BALEFIRE && s.ticks <= 2.5F && r.next() < 60F * dt)
                VoxelFire.SIM.spawn(mx + r.range(-0.04F, 0.04F), my + r.range(-0.04F, 0.04F), mz + r.range(-0.04F, 0.04F), (float) s.vx * 2F + r.range(-0.2F, 0.2F),
                        r.range(0.2F, 0.6F), (float) s.vz * 2F + r.range(-0.2F, 0.2F), r.range(0.15F, 0.3F), my - 2, FireCubes.FIRE, r.next() * 100F, 0.6F, 0F);
        }
        double dx = ex - bx0, dy = ey - by0, dz = ez - bz0, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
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
        // the spread across the stream: the demo's, and as wide as the bullets go off the aim (their mean a and a half,
        // this one's own), so each bullet's fire is within the stream's cone drawn on the aim
        float flown = age * 20F, off = (float) (Math.sqrt(s.dx * s.dx + s.dy * s.dy + s.dz * s.dz) * s.mult * s.ticks);
        float spread = Math.max(SPREAD[f] * flown, Math.max(1.5F * OFF[f] * (float) s.mult * s.ticks, 1.1F * off)), cone = CONE[f] * 0.86F * (float) Math.pow(Math.max(0F, age - 0.15F), 1.5) + (s.topaz ? 0.05F : 0F);
        // the gas torch's tip curls up (the demo's 9 b/s² past 0.12 s)
        double curl = f == GAS ? 4.5 * Math.max(0F, age - 0.12F) * Math.max(0F, age - 0.12F) : 0;
        int n = Math.min(MOST, Math.max(1, (int) Math.round(len * PER_BLOCK)));
        float dieAfter = 0.1F, die = DIE[f];
        // the day's blinding near the gun (none at night, where it is light added anyway): how far from the gun this
        // bullet is (a tick out of it when first seen), its piece's way toward the gun (or on, ahead)
        float blind = s.daybreaker ? 0F : day, fromGun = (s.ticks + 1F) * (float) s.mult;
        float tvx = (float) s.vx * 20F, tvy = (float) s.vy * 20F, tvz = (float) s.vz * 20F;
        for (int j = 0; j < n; j++) {
            long seed = ahead ? s.seed ^ 0x5DEECE66DL : s.seed;
            float t = (j + hash(seed, j, 0)) / n;
            float a = (hash(seed, j, 1) * 2F - 1F) * spread + gauss(seed, j, 2) * cone;
            float b = (hash(seed, j, 3) * 2F - 1F) * spread + gauss(seed, j, 4) * cone * 0.5F;
            double x = bx0 + dx * t + ux * a + wx * b, y = by0 + dy * t + wy * b + curl, z = bz0 + dz * t + uz * a + wz * b;
            if (!ahead && die > 0F && flown > 2F) {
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
            // by day its first blocks out of the nozzle blinding (the owner 11-19: as in life, not a coloured strip):
            // white-hot (the gas's blue-white), its light added to the frame as at night, a glow round it
            float hot = blind > 0F ? blind * young(fromGun + (ahead ? t : -t) * (float) len) : 0F;
            if (hot <= 0F) VoxelFire.SIM.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day, HOLD[f]);
            else {
                VoxelFire.SIM.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day * (1F - hot), HOLD[f] + (WHITE - HOLD[f]) * hot);
                halo(x, y, z, ramp, hot, r);
            }
        }
        // tongues off the core: the demo's per drop, so per block of it
        s.carry += FLAMES[f] * PER_BLOCK * (float) len * dt * VoxelFire.density();
        int k = (int) s.carry;
        s.carry -= k;
        for (int i = 0; i < k; i++) {
            float t = r.next();
            double x = bx0 + dx * t + ux * r.range(-spread - cone, spread + cone), y = by0 + dy * t + curl, z = bz0 + dz * t + uz * r.range(-spread - cone, spread + cone);
            VoxelFire.SIM.spawn(x + r.range(-0.05F, 0.05F), y + r.range(-0.05F, 0.05F), z + r.range(-0.05F, 0.05F), tvx * 0.2F + r.range(-0.6F, 0.6F),
                    tvy * 0.2F + r.range(0F, 1F), tvz * 0.2F + r.range(-0.6F, 0.6F), r.range(0.3F, 0.7F), y - 3, ramp, r.next() * 100F, 1F, day);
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
    private static double wobX, wobSq, realX, realSq, jumpSq, jumpMost, zigSum, zigMost, tipSum, tipMost;
    private static int wobN, jumpN, zigN, tipN;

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
                    double ux = s.vx, uy = s.vy, uz = s.vz, ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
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
        return r;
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
        java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != owner && e != s.e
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
        // the server's hits too: a phase with NTM's look leaves all its hits unmatched, and the map stops at 4000
        StickyFuel.STAND_IMPACTS.clear();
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
