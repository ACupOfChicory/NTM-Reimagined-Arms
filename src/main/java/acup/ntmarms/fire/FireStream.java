package acup.ntmarms.fire;

import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.ntmarms.PassableClip;
import acup.ntmarms.Vec3d;
import acup.ntmarms.Vecs;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Independent client fuel drops, and the Daybreaker's existing projectile drawing. */
final class FireStream {
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    static final int[] RAMP = {FireCubes.DIESEL, FireCubes.GAS, FireCubes.FIRE, FireCubes.BALEFIRE};
    static final float FALL = FireAmbient.FALL;
    static final int PATH = FireShotFlight.PATH;
    static final float BEND = FireShotFlight.BEND;
    private static final float[] OFF = new float[4];

    static final class Shot extends FireShotFlight {
        final BulletBaseMK4Entity e;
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
        // the stand's: where it was drawn last frame (NaN: not yet)
        double wasX = Double.NaN, wasY, wasZ;
        // blocks free ahead of where it is drawn, along its line (this frame's): the cubes off it fly no further
        double free = Double.MAX_VALUE;

        Shot(BulletBaseMK4Entity e, int fuel, boolean topaz, boolean daybreaker, long born, Vec3 muzzle, FireAim aim) {
            this(e, fuel, topaz, daybreaker, born, muzzle, aim, acup.ntmarms.BulletWay.heading(e));
        }

        private Shot(BulletBaseMK4Entity e, int fuel, boolean topaz, boolean daybreaker, long born, Vec3 muzzle, FireAim aim, Vec3 heading) {
            super(e.getX(), e.getY(), e.getZ(), heading.x, heading.y, heading.z,
                    (e.config == null ? 1F : e.config.velocity) + e.accel, e.config == null ? 0 : e.config.gravity, e.config == null ? PATH : e.config.expires, born);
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
            firstSeen = born;
            BulletConfig c = e.config;
            // the line it is drawn on: its shooter's aim and eyes as the server's were as it fired (their history here,
            // so many ticks back as the server is behind), its spread off that aim not drawn (the owner 11-19: a still
            // gun's stream does not move at all, its spread only the cone's width and the scatter where it hits)
            // (its heading as it came here, not its next move's: that has a fall in it on an NTM that falls first)
            double my = heading.y, len = Math.sqrt(mx * mx + my * my + mz * mz);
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
            ox = muzzle == null ? 0 : muzzle.x - qx;
            oy = muzzle == null ? 0 : muzzle.y - qy;
            oz = muzzle == null ? 0 : muzzle.z - qz;
        }

        float age() {
            return ticks / 20F;
        }
    }

    private static final Int2ObjectOpenHashMap<FireAim> AIM = new Int2ObjectOpenHashMap<>();

    // a shooter's aim history (made, its aim now in it, when it first fires: the local player's is kept always)
    static FireAim aim(net.minecraft.world.entity.LivingEntity shooter) {
        FireAim a = AIM.get(shooter.getId());
        if (a == null) {
            AIM.put(shooter.getId(), a = new FireAim());
            Vec3 eye = shooter.getEyePosition();
            a.put(VoxelFire.ticks - 1, shooter.getYRot(), shooter.getXRot(), eye.x, eye.y, eye.z);
        }
        return a;
    }

    /**
     * A client tick's end (VoxelFire): each shooter's yaw, pitch and eyes now, the player's own always; those that have
     * not fired for 30 s forgotten.
     */
    static void aims(ClientLevel level) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        long now = VoxelFire.ticks;
        if (mc.player != null && mc.player.level() == level) aim(mc.player);
        for (var it = AIM.int2ObjectEntrySet().iterator(); it.hasNext();) {
            var en = it.next();
            FireAim a = en.getValue();
            Entity e = level.getEntity(en.getIntKey());
            boolean own = mc.player != null && e == mc.player;
            if (!(e instanceof net.minecraft.world.entity.LivingEntity l) || e.isRemoved() || !own && (a.lastFired == Long.MIN_VALUE || now - a.lastFired > 600)) {
                it.remove();
                continue;
            }
            Vec3 eye = l.getEyePosition();
            a.put(now, l.getYRot(), l.getXRot(), eye.x, eye.y, eye.z);
        }
    }

    private static final Int2ObjectOpenHashMap<Shot> SHOTS = new Int2ObjectOpenHashMap<>();
    private static final List<Shot> LIVE = new ArrayList<>();
    static int shotsLast, spotsLast;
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
        return StickyFuel.daybreaker(c);
    }

    /** A client tick of an NTM bullet (MixinFireBullet): a flame bullet is known from its first; true if it is one. */
    static boolean tick(BulletBaseMK4Entity b) {
        if (b.config == null) b.config = b.getBulletConfig();
        if (fuel(b.config) < 0) return false;
        if (!daybreaker(b.config)) return FireStreamClient.tick(b);
        Shot s = SHOTS.get(b.getId());
        if (s == null) {
            int f = fuel(b.config);
            if (f < 0) return false;
            var shooter = shooter(b, 1F);
            SHOTS.put(b.getId(), s = new Shot(b, f, topaz(b.config), daybreaker(b.config), VoxelFire.ticks,
                    shooter == null ? null : muzzleOf(shooter, 1F, net.minecraft.client.Minecraft.getInstance()),
                    // its shooter's aim and eyes a tick at a time (NTM's bullet takes its heading off the thrower's yaw
                    // and pitch, its start off its eyes, as the server had them)
                    shooter == null ? null : aim(shooter)));
            s.owner = shooter == null ? -1 : shooter.getId();
        }
        s.swept = VoxelFire.sweep;
        if (b.level() instanceof ClientLevel level && b.getInterpolation() != null) s.seen(new Flights(level), Vecs.of(b.getInterpolation().position()));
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
    static boolean ticked(BulletBaseMK4Entity b) {
        Shot s = SHOTS.get(b.getId());
        return s != null && s.swept == VoxelFire.sweep || FireStreamClient.ticked(b);
    }

    /**
     * Where a flame bullet's stream leaves the gun: the muzzle of the gun the player holds as first person draws it
     * (GunAtWall's, its hands' field of view taken in), else about where a held gun's is (a little down and right of the
     * eyes, as OverheatServer.muzzle has it). The shooter: the living thing whose eyes the bullet came out of.
     */
    static Vec3 muzzle(BulletBaseMK4Entity b, float partial) {
        net.minecraft.world.entity.LivingEntity shooter = shooter(b, partial);
        return shooter == null ? null : muzzleOf(shooter, partial, net.minecraft.client.Minecraft.getInstance());
    }

    /** Who fired a flame bullet: its thrower, else the living thing whose eyes it is nearest (none: null). */
    static net.minecraft.world.entity.LivingEntity shooter(BulletBaseMK4Entity b, float partial) {
        Vec3 at = new Vec3(b.getX(), b.getY(), b.getZ());
        net.minecraft.world.entity.LivingEntity shooter = b.getThrower();
        if (shooter != null) return shooter;
        // (no thrower on this side: the living thing whose eyes it is nearest, within its first tick's way and a bit)
        double reach = 1.5 + acup.ntmarms.BulletWay.heading(b).length() * ((b.config == null ? 1F : b.config.velocity) + b.accel), best = reach * reach;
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
            Vec3 drawn = acup.ntmarms.GunAtWall.drawnMuzzleWorld();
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
        BulletBaseMK4Entity b = s.e;
        // where it is drawn (on its line): its end in the air there; a hit's is the server's bullet's
        Vec3 p = new Vec3(s.px + s.cx, s.py + s.cy, s.pz + s.cz);
        double vx = s.vx, vy = s.vy, vz = s.vz;
        int ramp = RAMP[s.fuel];
        float day = VoxelFire.sky(level, p.x, p.y, p.z) * VoxelFire.daylight;
        FireShotFlight.Block hit = atHit ? s.hit : null;
        boolean block = hit != null, onMob = atHit && !block && s.mobAt != null;
        Vec3 at = block ? Vecs.mc(hit.at()) : onMob ? Vecs.mc(s.mobAt) : p;
        if (block) VoxelFire.fed(at.x, at.y, at.z);
        VoxelFire.impact(at.x, at.y, at.z);
        if (acup.ntmarms.ParticleStandHooks.ON) {
            if (ENDS.size() < 400) ENDS.add(String.format(java.util.Locale.ROOT, "(%.2f %.2f %.2f %s)", at.x, at.y, at.z,
                    block ? Direction.from3DDataValue(hit.face()).getSerializedName().charAt(0) : onMob ? "mob" : "air"));
            if (STAND_ENDS.size() < 4000) STAND_ENDS.put(b.getId(), new double[] {at.x, at.y, at.z, block ? 0 : onMob ? 1 : 2, level.getGameTime()});
        }
        fireball(level, at, ramp, day);
        if (block || onMob) flare(at, s.fuel);
    }

    /** Ticks a Daybreaker's shell's burst waits, past its end here, for the server's bullet to go. */
    static final float BURST_WAIT = 10F;

    private static void burst(Shot s, ClientLevel level, boolean atHit) {
        s.burst = true;
        s.burstAt = VoxelFire.ticks;
        gone(s, level, atHit);
        if (acup.ntmarms.ParticleStandHooks.ON) STAND_BURSTS.merge(s.e.getId(), 1, Integer::sum);
    }

    // the Daybreaker's fireball where it hit
    private static void fireball(ClientLevel level, Vec3 at, int ramp, float day) {
        var r = VoxelFire.RNG;
        int n = (int) (360 * VoxelFire.density());
        VoxelFire.ballCubes += n;
        for (int i = 0; i < n; i++) {
            float dx = r.range(-1F, 1F), dy = r.range(-1F, 1F), dz = r.range(-1F, 1F), len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-3F;
            float sp = r.range(1.5F, 5F) / len, lod = FireLod.thin(FireLod.STREAM, at.x, at.y, at.z, r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawn(at.x + dx * 0.4, at.y + dy * 0.4 + 0.3, at.z + dz * 0.4, dx * sp, dy * sp + 1F, dz * sp, r.range(0.6F, 1.4F), at.y - 1,
                    ramp, r.next() * 100F, 1.3F, day), lod);
        }
        FireLight.candidate(at.x, at.y + 1, at.z, 3, ramp);
    }

    // the Daybreaker's shell bursting on burning ground: its fire's (NTM's: 6 blocks across, balefire's 7.5; gas lays
    // none) flares up there
    private static void flare(Vec3 at, int fuel) {
        if (fuel == GAS) return;
        VoxelFire.flare(at.x, at.y, at.z, fuel == BALEFIRE ? 3.75F : 3F, fuel == BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE);
    }

    static void frame(ClientLevel level, float dt, float partial, boolean draw, boolean streamDone) {
        long now = VoxelFire.ticks;
        var world = new Flights(level);
        LIVE.clear();
        for (var it = SHOTS.values().iterator(); it.hasNext();) {
            Shot s = it.next();
            boolean removed = s.e.isRemoved();
            if (s.e.level() != level || removed && !draw) { it.remove(); continue; }
            if (!draw) continue;
            if (s.slip != 0F) s.slip = Math.signum(s.slip) * Math.max(0F, Math.abs(s.slip) - 10F * dt);
            float t = Math.max(0F, now - s.born + partial + s.slip);
            s.ticks = t;
            // (kept two ticks after its burst: the sweep of what was not ticked (VoxelFire.unseen) ticks a gone bullet
            // again, and with its shot forgotten made it anew where its client copy lagged, and it burst again there)
            if (s.burst) { if (removed && now - s.burstAt > 2) it.remove(); continue; }
            // its fireball once, where the server's bullet went (the owner 11-21: one burst where it hit and another
            // earlier on its way: the client's flight ended there, then the server's places sent it on to the hit)
            if (removed) {
                var why = s.e.getRemovalReason();
                if (why != Entity.RemovalReason.KILLED && why != Entity.RemovalReason.DISCARDED) { it.remove(); continue; }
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

    static String wobbleReport() {
        return FireStreamClient.report();
    }

    // the stand's: where the streams ended (FireStream's, for its log)
    private static final List<String> ENDS = new ArrayList<>();

    /** The stand's: where the streams ended since last asked, a few of them; how many. */
    // a flame bullet's world as its flight meets it (FireShotFlight, core's): the blocks as PassableClip has them, water,
    // the things the server's bullet hits, the game's time
    private record Flights(ClientLevel level) implements FireShotFlight.World {
        @Override
        public FireShotFlight.Block clip(Vec3d a, Vec3d b) {
            BlockHitResult h = PassableClip.clip(level, Vecs.mc(a), Vecs.mc(b));
            return h.getType() == HitResult.Type.BLOCK ? new FireShotFlight.Block(Vecs.of(h.getLocation()), h.getDirection().get3DDataValue()) : null;
        }

        @Override
        public boolean water(Vec3d p) {
            return level.getFluidState(net.minecraft.core.BlockPos.containing(p.x(), p.y(), p.z())).is(net.minecraft.tags.FluidTags.WATER);
        }

        @Override
        public Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f) {
            Vec3 m = FireStream.meet(level, Vecs.mc(a), Vecs.mc(b), first, owner, (Shot) f);
            return m == null ? null : Vecs.of(m);
        }

        @Override
        public long time() {
            return VoxelFire.ticks;
        }
    }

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
                && !(e instanceof net.minecraft.world.entity.projectile.Projectile) && !(e instanceof BulletBaseMK4Entity);
        List<Entity> near = level.getEntities((Entity) null, area, filter);
        if (near.isEmpty()) return null;
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : acup.ntmarms.ModelHits.candidates(level, null, near, area, filter)) {
            AABB box = e.getBoundingBox();
            // (a model's mob: its parts are tested, a miss of them is a miss)
            if (!(box instanceof acup.ntmarms.ModelAABB) && acup.ntmarms.ModelHits.hasPose(e)) continue;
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

    // the stand's: each Daybreaker shell's bursts here
    private static final java.util.Map<Integer, Integer> STAND_BURSTS = new java.util.HashMap<>();

    /** The stand's: {Daybreaker shells burst here, the most bursts of one} since the scene began. */
    static int[] standBursts() {
        int most = 0;
        for (int n : STAND_BURSTS.values()) most = Math.max(most, n);
        return new int[] {STAND_BURSTS.size(), most};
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
        STAND_BURSTS.clear();
        AIM.clear();
        // the server's hits too: a phase with NTM's look leaves all its hits unmatched, and the map stops at 4000
        StickyFuel.STAND_IMPACTS.clear();
        LIVE.clear();
        FireStreamClient.clear();
    }

    /** What is drawn gone; the bullets known kept (they are NTM's). */
    static void clearView() {
        FireStreamClient.clear();
        for (Shot s : SHOTS.values()) s.last = -1F;
    }
}
