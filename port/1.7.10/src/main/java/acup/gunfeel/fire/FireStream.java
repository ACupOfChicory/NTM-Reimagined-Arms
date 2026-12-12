package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.BlockHit;
import acup.gunfeel.EntityBody;
import acup.gunfeel.GunAtWall;
import acup.gunfeel.ModelHits;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Independent client fuel drops, and the Daybreaker's existing projectile drawing. */
final class FireStream {
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    static final int[] RAMP = {FireCubes.DIESEL, FireCubes.GAS, FireCubes.FIRE, FireCubes.BALEFIRE};
    static final float FALL = FireAmbient.FALL;
    static final int PATH = FireShotFlight.PATH;
    static final float BEND = FireShotFlight.BEND;
    private static final float[] OFF = new float[4];

    static final class Shot extends FireShotFlight {
        final EntityBulletBaseMK4 e;
        final int fuel;
        final boolean topaz, daybreaker;
        // where it was first seen (a tick out of the gun on the server), where it was last frame, its age (s) last frame
        final double sx, sy, sz;
        double lx, ly, lz;
        float last = -1F;
        final long seed;
        float carry;
        // the client tick it was first seen, ticks since this frame (its flight: FireShotFlight, core's)
        final long firstSeen;
        float ticks;
        // burst: its fireball made, once; endedAt: the ticks when its end was reached
        boolean burst;
        float endedAt;
        long burstAt;
        // the gun's muzzle from where it was first seen (the stream leaves the gun, the bullet the eyes)
        final double ox, oy, oz;
        // its own client tick's sweep (VoxelFire.unseen: one out of sight is ticked there)
        int swept = -1;
        // blocks free ahead of where it is drawn, along its line (this frame's): the cubes off it fly no further
        double free = Double.MAX_VALUE;

        Shot(EntityBulletBaseMK4 e, int fuel, boolean topaz, boolean daybreaker, long born, Vec3d muzzle, FireAim aim) {
            super(e.posX, e.posY, e.posZ, e.motionX, e.motionY, e.motionZ,
                    (e.config == null ? 1F : e.config.velocity) + e.accel, e.config == null ? 0 : e.config.gravity, e.config == null ? PATH : e.config.expires, born);
            this.e = e;
            this.fuel = fuel;
            this.topaz = topaz;
            this.daybreaker = daybreaker;
            sx = e.posX;
            sy = e.posY;
            sz = e.posZ;
            lx = sx;
            ly = sy;
            lz = sz;
            seed = e.getEntityId() * 0x9E3779B97F4A7C15L + 1;
            firstSeen = born;
            BulletConfig c = e.config;
            // the line it is drawn on: its shooter's aim and eyes as the server's were as it fired (their history here,
            // so many ticks back as the server is behind), its spread off that aim not drawn (a still
            // gun's stream does not move at all, its spread only the cone's width and the scatter where it hits)
            double len = Math.sqrt(mx * mx + my * my + mz * mz);
            if (aim != null && aim.n > 0 && len > 1e-6 && !daybreaker) {
                aimed = true;
                double fired = aim.fired(born, mx / len, my / len, mz / len, c == null ? 0F : c.spread);
                Vec3d a = aim.dir(fired);
                hx = a.x() * len;
                hy = a.y() * len;
                hz = a.z() * len;
                // where it left the gun: the eyes then and the gun's offset off them (a running mean of its bullets', in
                // the aim's frame: the same for each, so a still gun's bullets are all on one line)
                // (its line's tick -1 a tick's way back from there on the aim, not on its own heading: that is its spread
                // off the aim)
                Vec3d o = aim.origin(fired, sx, sy, sz, mx, my, mz, mult);
                lead = aim.lastLead;
                qx = o.x() - hx * mult;
                qy = o.y() - hy * mult;
                qz = o.z() - hz * mult;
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
            ox = muzzle == null ? 0 : muzzle.x() - qx;
            oy = muzzle == null ? 0 : muzzle.y() - qy;
            oz = muzzle == null ? 0 : muzzle.z() - qz;
        }

        float age() {
            return ticks / 20F;
        }
    }

    private static final Int2ObjectOpenHashMap<FireAim> AIM = new Int2ObjectOpenHashMap<>();

    // a shooter's aim history (made, its aim now in it, when it first fires: the local player's is kept always)
    static FireAim aim(EntityLivingBase shooter) {
        FireAim a = AIM.get(shooter.getEntityId());
        if (a == null) {
            AIM.put(shooter.getEntityId(), a = new FireAim());
            Vec3d eye = eye(shooter, 1F);
            a.put(shooter.worldObj.getTotalWorldTime() - 1, shooter.rotationYaw, shooter.rotationPitch, eye.x(), eye.y(), eye.z());
        }
        return a;
    }

    /**
     * A client tick's end (VoxelFire): each shooter's yaw, pitch and eyes now, the player's own always; those that have
     * not fired for 30 s forgotten.
     */
    static void aims(World level) {
        Minecraft mc = Minecraft.getMinecraft();
        long now = level.getTotalWorldTime();
        if (mc.thePlayer != null && mc.thePlayer.worldObj == level) aim(mc.thePlayer);
        for (var it = AIM.int2ObjectEntrySet().iterator(); it.hasNext();) {
            var en = it.next();
            FireAim a = en.getValue();
            Entity e = level.getEntityByID(en.getIntKey());
            boolean own = mc.thePlayer != null && e == mc.thePlayer;
            if (!(e instanceof EntityLivingBase l) || e.isDead || !own && (a.lastFired == Long.MIN_VALUE || now - a.lastFired > 600)) {
                it.remove();
                continue;
            }
            Vec3d eye = eye(l, 1F);
            a.put(now, l.rotationYaw, l.rotationPitch, eye.x(), eye.y(), eye.z());
        }
    }

    private static final Int2ObjectOpenHashMap<Shot> SHOTS = new Int2ObjectOpenHashMap<>();
    private static final List<Shot> LIVE = new ArrayList<>();
    private FireStream() { }
    static void blocksChanged(it.unimi.dsi.fastutil.longs.LongSet blocks) { }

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
        if (b.config == null) b.config = b.getBulletConfig();
        if (fuel(b.config) < 0) return false;
        if (!daybreaker(b.config)) return FireStreamClient.tick(b);
        Shot s = SHOTS.get(b.getEntityId());
        if (s == null) {
            int f = fuel(b.config);
            if (f < 0) return false;
            var shooter = shooter(b, 1F);
            SHOTS.put(b.getEntityId(), s = new Shot(b, f, topaz(b.config), daybreaker(b.config), b.worldObj.getTotalWorldTime(),
                    shooter == null ? null : muzzleOf(shooter, 1F, Minecraft.getMinecraft()),
                    // its shooter's aim and eyes a tick at a time (NTM's bullet takes its heading off the thrower's yaw
                    // and pitch, its start off its eyes, as the server had them)
                    shooter == null ? null : aim(shooter)));
            s.owner = shooter == null ? -1 : shooter.getEntityId();
        }
        s.swept = VoxelFire.sweep;
        // where the server has it: what it lerps to, or where it is
        FireLerpTarget to = (FireLerpTarget) b;
        s.seen(new Flights(b.worldObj), to.gunfeel$lerping() ? new Vec3d(to.gunfeel$lerpX(), to.gunfeel$lerpY(), to.gunfeel$lerpZ()) : new Vec3d(b.posX, b.posY, b.posZ));
        return true;
    }

    /**
     * Whether a flame bullet followed here hits near a place (within {@code r} across, {@code up} up or down): a lingering
     * fire there is its own, just made (its entity is seen before the bullet's end is).
     */
    static boolean hitsNear(double x, double y, double z, double r, double up) {
        for (Shot s : SHOTS.values()) {
            if (s.hit == null) continue;
            Vec3d h = s.hit.at();
            if (Math.abs(h.x() - x) <= r && Math.abs(h.z() - z) <= r && Math.abs(h.y() - y) <= up) return true;
        }
        return false;
    }

    /** Whether a flame bullet's own client tick ran since the last sweep (VoxelFire.unseen). */
    static boolean ticked(EntityBulletBaseMK4 b) {
        Shot s = SHOTS.get(b.getEntityId());
        return s != null && s.swept == VoxelFire.sweep || FireStreamClient.ticked(b);
    }

    /** Who fired a flame bullet: its thrower, else the living thing whose eyes it is nearest (none: null). */
    static EntityLivingBase shooter(EntityBulletBaseMK4 b, float partial) {
        EntityLivingBase shooter = b.getThrower();
        if (shooter != null) return shooter;
        // (no thrower on this side: the living thing whose eyes it is nearest, within its first tick's way and a bit)
        double reach = 1.5 + Math.sqrt(b.motionX * b.motionX + b.motionY * b.motionY + b.motionZ * b.motionZ) * ((b.config == null ? 1F : b.config.velocity) + b.accel);
        double best = reach * reach;
        for (Object o : b.worldObj.getEntitiesWithinAABB(EntityLivingBase.class,
                AxisAlignedBB.getBoundingBox(b.posX, b.posY, b.posZ, b.posX, b.posY, b.posZ).expand(reach, reach, reach))) {
            EntityLivingBase l = (EntityLivingBase) o;
            double d = eye(l, partial).distanceToSqr(b.posX, b.posY, b.posZ);
            if (d < best) {
                best = d;
                shooter = l;
            }
        }
        return shooter;
    }

    /** its eyes, between its last two ticks */
    static Vec3d eye(EntityLivingBase e, float partial) {
        Body b = EntityBody.of(e);
        return new Vec3d(e.prevPosX + (e.posX - e.prevPosX) * partial, e.prevPosY + (e.posY - e.prevPosY) * partial + (b.y() - e.posY) + b.eyeHeight(),
                e.prevPosZ + (e.posZ - e.prevPosZ) * partial);
    }

    /**
     * Where a shooter's stream leaves the gun: the muzzle of the gun the player holds as first person draws it
     * (GunAtWall's, its hands' field of view taken in), else about where a held gun's is (a little down and right of the
     * eyes, as OverheatServer.muzzle has it).
     */
    static Vec3d muzzleOf(EntityLivingBase shooter, float partial, Minecraft mc) {
        if (shooter == mc.renderViewEntity && mc.gameSettings.thirdPersonView == 0) {
            Vector3d drawn = GunAtWall.drawnMuzzleWorld();
            if (drawn != null) return new Vec3d(drawn.x, drawn.y, drawn.z);
        }
        double[] look = new double[3];
        EntityBody.of(shooter).view(partial, look);
        double flat = Math.sqrt(look[0] * look[0] + look[2] * look[2]);
        double rx = flat < 1e-3 ? 1 : -look[2] / flat, rz = flat < 1e-3 ? 0 : look[0] / flat;
        return eye(shooter, partial).add(look[0] + rx * 0.28, look[1] - 0.32, look[2] + rz * 0.28);
    }

    // a flame bullet's flight's end: where it hit (its flight's block, at its end), its fuel stuck, splashed or a
    // fireball; in the air (its life out, or it hit a living thing: the server's word) a puff
    private static void gone(Shot s, World level, boolean atHit) {
        // where it is drawn (on its line): its end in the air there; a hit's is the server's bullet's
        Vec3d p = new Vec3d(s.px + s.cx, s.py + s.cy, s.pz + s.cz);
        double vx = s.vx, vy = s.vy, vz = s.vz;
        int ramp = RAMP[s.fuel];
        float day = VoxelFire.sky(level, p.x(), p.y(), p.z()) * VoxelFire.daylight;
        FireShotFlight.Block hit = atHit ? s.hit : null;
        boolean block = hit != null, onMob = atHit && !block && s.mobAt != null;
        Vec3d at = block ? hit.at() : onMob ? s.mobAt : p;
        if (block) VoxelFire.fed(at.x(), at.y(), at.z());
        VoxelFire.impact(at.x(), at.y(), at.z());
        fireball(level, at, ramp, day);
        if (block || onMob) flare(at, s.fuel);
    }

    /** Ticks a Daybreaker's shell's burst waits, past its end here, for the server's bullet to go. */
    static final float BURST_WAIT = 10F;

    private static void burst(Shot s, World level, boolean atHit) {
        s.burst = true;
        s.burstAt = level.getTotalWorldTime();
        gone(s, level, atHit);
    }

    // the Daybreaker's fireball where it hit
    private static void fireball(World level, Vec3d at, int ramp, float day) {
        var r = VoxelFire.RNG;
        int n = (int) (360 * VoxelFire.density());
        for (int i = 0; i < n; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F), len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-3F;
            float sp = r.range(1.5F, 5F) / len, lod = FireLod.thin(FireLod.STREAM, at.x(), at.y(), at.z(), r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawn(at.x() + dx * 0.4, at.y() + dy * 0.4 + 0.3, at.z() + dz * 0.4, dx * sp, dy * sp + 1F, dz * sp, r.range(0.6F, 1.4F), at.y() - 1,
                    ramp, r.next() * 100F, 1.3F, day), lod);
        }
        FireLight.candidate(at.x(), at.y() + 1, at.z(), 3, ramp);
    }

    // the Daybreaker's shell bursting on burning ground: its fire's (NTM's: 6 blocks across, balefire's 7.5; gas lays
    // none) flares up there
    private static void flare(Vec3d at, int fuel) {
        if (fuel == GAS) return;
        VoxelFire.flare(at.x(), at.y(), at.z(), fuel == BALEFIRE ? 3.75F : 3F, fuel == BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
    }

    static void frame(World level, float dt, float partial, boolean draw, boolean streamDone) {
        long now = level.getTotalWorldTime();
        Flights world = new Flights(level);
        LIVE.clear();
        for (var it = SHOTS.values().iterator(); it.hasNext();) {
            Shot s = it.next();
            boolean removed = s.e.isDead;
            if (s.e.worldObj != level || removed && !draw) { it.remove(); continue; }
            if (!draw) continue;
            if (s.slip != 0F) s.slip = Math.signum(s.slip) * Math.max(0F, Math.abs(s.slip) - 10F * dt);
            float t = Math.max(0F, now - s.born + partial + s.slip);
            s.ticks = t;
            // (kept two ticks after its burst: the sweep of what was not ticked (VoxelFire.unseen) ticks a gone bullet
            // again, and with its shot forgotten made it anew where its client copy lagged, and it burst again there)
            if (s.burst) { if (removed && now - s.burstAt > 2) it.remove(); continue; }
            // its fireball once, where the server's bullet went (one burst where it hit and another
            // earlier on its way: the client's flight ended there, then the server's places sent it on to the hit)
            if (removed) {
                s.at(world, t + 2F);
                boolean atHit = s.ended(t + 2F) && (s.hit != null || s.mobAt != null);
                if (!atHit) s.at(world, t);
                burst(s, level, atHit);
                continue;
            }
            if (s.done) {
                // the server's bullet not gone a while after its end here (its word lost): the burst where this one ended
                if (t - s.endedAt > BURST_WAIT) burst(s, level, s.hit != null || s.mobAt != null);
                continue;
            }
            s.at(world, t);
            if (s.ended(t)) { s.done = true; s.endedAt = t; continue; }
            LIVE.add(s);
        }
        if (!draw) return;
        if (dt > 0) for (Shot s : LIVE) {
            ball(s, dt, partial, VoxelFire.sky(level, s.px, s.py, s.pz) * VoxelFire.daylight);
            s.lx = s.px; s.ly = s.py; s.lz = s.pz;
        }
        for (int i = 0; i < LIVE.size(); i += 3) {
            Shot s = LIVE.get(i);
            FireLight.candidate(s.px + s.cx, s.py + s.cy, s.pz + s.cz, 1.0, RAMP[s.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE, true);
        }
        if (!streamDone) FireStreamClient.frame(level, dt, partial);
    }

    // the Daybreaker's shot: a ball of fire with a tail along the way it came this frame
    private static void ball(Shot s, float dt, float partial, float day) {
        var r = VoxelFire.RNG;
        int ramp = RAMP[s.fuel];
        for (int i = 0; i < 48; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F);
            if (dx * dx + dy * dy + dz * dz > 1F) continue;
            // (new each frame: far off fewer and bigger by chance, FireLod)
            float lod = FireLod.thin(FireLod.STREAM, s.px, s.py, s.pz, r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawn(s.px + dx * 0.28, s.py + dy * 0.28, s.pz + dz * 0.28, 0F, 0F, 0F, 1F, s.py - 1, ramp, 0F, 0F, day, r.range(0.02F, 0.25F)), lod);
        }
        s.carry += 220F * dt * VoxelFire.density();
        int k = (int) s.carry;
        s.carry -= k;
        float tvx = (float) s.vx * 20F, tvy = (float) s.vy * 20F, tvz = (float) s.vz * 20F;
        for (int i = 0; i < k; i++) {
            float t = r.next();
            double x = s.lx + (s.px - s.lx) * t, y = s.ly + (s.py - s.ly) * t, z = s.lz + (s.pz - s.lz) * t;
            float lod = FireLod.thin(FireLod.STREAM, x, y, z, r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawn(x + r.range(-0.2F, 0.2F), y + r.range(-0.2F, 0.2F), z + r.range(-0.2F, 0.2F), -tvx * 0.05F + r.range(-0.5F, 0.5F),
                    -tvy * 0.05F + r.range(0F, 0.8F), -tvz * 0.05F + r.range(-0.5F, 0.5F), r.range(0.3F, 0.7F), y - 3, ramp, r.next() * 100F, 1F, day), lod);
        }
    }

    // a flame bullet's world as its flight meets it (FireShotFlight, core's): the blocks as PassableClip has them, water,
    // the things the server's bullet hits, the game's time
    private record Flights(World level, FireWorld world) implements FireShotFlight.World {
        Flights(World level) {
            this(level, FireWorld.of(level));
        }

        @Override
        public FireShotFlight.Block clip(Vec3d a, Vec3d b) {
            BlockHit h = world.bullet(a, b);
            return h.miss() ? null : new FireShotFlight.Block(FireWorld.of(h.hitVec), h.sideHit);
        }

        @Override
        public boolean water(Vec3d p) {
            return world.water(p.x(), p.y(), p.z());
        }

        @Override
        public Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f) {
            return FireStream.meet(level, a, b, first, owner, (Shot) f);
        }

        @Override
        public long time() {
            return world.time();
        }
    }

    /**
     * Where the way from {@code a} to {@code b} first meets a mob, a player or another thing the server's bullet hits
     * (it can be, alive, no projectile; not {@code owner}), null: none. NTM tests their boxes 0.3 wider; a mob or player
     * whose model is known is met at its parts' boxes (ModelHits, as the server's and Tracers' tests).
     * {@code first}: the way's start may be inside one (at the gun).
     */
    static Vec3d meet(World level, Vec3d a, Vec3d b, boolean first, int owner, Shot s) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z())).expand(1.0, 1.0, 1.0);
        // NTM's fire hurts a thing not living and flies on (its bullet not removed); a Daybreaker's shell goes in its onImpact
        java.util.function.Predicate<Entity> filter = e -> e.canBeCollidedWith() && e.isEntityAlive() && e.getEntityId() != owner && e != s.e
                && (s.daybreaker || e instanceof EntityLivingBase) && !(e instanceof IProjectile) && !(e instanceof EntityFireball);
        List<Entity> near = new ArrayList<>();
        for (Object o : level.getEntitiesWithinAABBExcludingEntity(null, area)) if (filter.test((Entity) o)) near.add((Entity) o);
        Vec3d best = null;
        double bestD = Double.MAX_VALUE;
        Vec3 from = FireWorld.mc(a), to = FireWorld.mc(b);
        for (Entity e : ModelHits.candidates(level, null, near, area, filter)) {
            AxisAlignedBB wide = e.boundingBox.expand(0.3, 0.3, 0.3);
            Vec3d h = first && wide.isVecInside(from) ? a : ModelHits.clip(e, from, to, wide).map(FireWorld::of).orElse(null);
            if (h == null) continue;
            double d = h.distanceToSqr(a);
            if (d < bestD) {
                bestD = d;
                best = h;
                s.mob = e.getEntityId();
            }
        }
        return best;
    }

    static void clear() {
        SHOTS.clear();
        AIM.clear();
        LIVE.clear();
        FireStreamClient.clear();
    }

    /** What is drawn gone; the bullets known kept (they are NTM's). */
    static void clearView() {
        FireStreamClient.clear();
        for (Shot s : SHOTS.values()) s.last = -1F;
    }
}

