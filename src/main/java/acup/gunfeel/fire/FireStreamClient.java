package acup.gunfeel.fire;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.PassableClip;
import acup.gunfeel.ParticleStandHooks;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The stream's world and who fires it (FireStreamDrops): the player's own stream from its fire key and its aim now (no
 * wait for its bullets to come back from the server: the stream leaves the muzzle when the key is pressed); another's
 * while its flame bullets come, from its muzzle along its look (the bullets' heading is its yaw and pitch, but each
 * off by its random spread: the stream does not follow that).
 */
final class FireStreamClient {
    static final FireStreamDrops SIM = new FireStreamDrops(0x5EED);
    /** The player's own: held this long (s) with none of its flame bullets seen, the gun is not firing (overheated, jammed). */
    static final double OWN_WAIT = 0.35;
    /** Another's: firing while one of its flame bullets was seen within this (s). */
    static final double REMOTE_WAIT = 0.15;
    private static final Int2ObjectOpenHashMap<Packet> PACKETS = new Int2ObjectOpenHashMap<>();

    private static final class Packet {
        final EntityBulletBaseMK4 bullet;
        final int owner;
        int sweep;
        Packet(EntityBulletBaseMK4 bullet, int owner) {
            this.bullet = bullet;
            this.owner = owner;
        }
    }

    /** A flame bullet's client tick (not the Daybreaker's): it tells who fires and with what; true. */
    static boolean tick(EntityBulletBaseMK4 b) {
        Packet p = PACKETS.get(b.getId());
        if (p == null) {
            LivingEntity shooter = FireStream.shooter(b, 1F);
            PACKETS.put(b.getId(), p = new Packet(b, shooter == null ? -1 : shooter.getId()));
            if (shooter != null) {
                var mc = Minecraft.getInstance();
                var e = SIM.emitter(shooter.getId());
                e.lastBullet = SIM.time;
                if (shooter != mc.player) {
                    SIM.source(shooter.getId(), FireStream.fuel(b.config), FireStream.topaz(b.config), FireBulletFlight.of(b.config),
                            Vecs.of(FireStream.muzzleOf(shooter, 1F, mc)), Vecs.of(aimOf(shooter, 1F)), true);
                    e.spawn = standBulletsAtMuzzle ? null : Vecs.of(spawnOf(shooter, 1F));
                    e.remote = true;
                    e.lastPacket = SIM.time;
                }
            }
            if (ParticleStandHooks.ON) acup.gunfeel.Wiring.checks().fire().streamBullet(b.getId());
        }
        p.sweep = VoxelFire.sweep;
        return true;
    }

    static boolean ticked(EntityBulletBaseMK4 b) {
        Packet p = PACKETS.get(b.getId());
        return p != null && p.sweep == VoxelFire.sweep;
    }

    // The stand drives its player's fire key itself (its camera may be detached from the player that shoots).
    static boolean standFiring;
    static BulletConfig standConfig;
    static Vec3 standMuzzle;
    static boolean standBulletsAtMuzzle;
    static Vec3 standOffset;

    // the player's own stream: its fire key held with a flame fuel loaded and not reloading, from its muzzle along its
    // aim now; held a while with none of its bullets coming, not
    private static void local(float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int owner = mc.player.getId();
        BulletConfig config = null;
        Vec3 muzzle = null;
        if (ParticleStandHooks.ON && standFiring && standConfig != null && !FireStream.daybreaker(standConfig)) {
            config = standConfig;
            muzzle = standMuzzle;
        // 1.21.1: the screen is a field; AmmoLock waits for GL-54's group
        //? if >=26 {
        } else if (mc.options.keyAttack.isDown() && mc.gui.screen() == null && !mc.player.isSpectator()) {
            var stack = mc.player.getMainHandItem();
            var mag = acup.gunfeel.AmmoLock.primary(stack);
        //?} else {
        /*} else if (mc.options.keyAttack.isDown() && mc.screen == null && !mc.player.isSpectator()) {
            var stack = mc.player.getMainHandItem();
            // AmmoLock.primary's lines (AmmoLock is not on the node yet): the gun's first receiver's magazine
            var rs = stack.getItem() instanceof ItemGunBaseNT gun && gun.getConfigCount() > 0 ? gun.getConfig(stack, 0).getReceivers(stack) : null;
            var mag = rs == null || rs.length == 0 ? null : rs[0].getMagazine(stack);
        *///?}
            // only while NTM would fire it: not while it is drawn (just taken in hand), reloaded or jammed (a stream
            // let out on the key then is one no bullet follows)
            if (mag != null && mag.getAmount(stack, mc.player.getInventory()) > 0 && FireBulletFlight.gunReady(ItemGunBaseNT.getState(stack, 0))
                    && mag.getType(stack, mc.player.getInventory()) instanceof BulletConfig c && FireStream.fuel(c) >= 0 && !FireStream.daybreaker(c)) config = c;
        }
        var e = SIM.emitters.get(owner);
        if (config == null) {
            if (e != null) {
                e.firing = false;
                e.keyedSince = -1;
            }
            return;
        }
        if (muzzle == null) muzzle = FireStream.muzzleOf(mc.player, partial, mc);
        e = SIM.source(owner, FireStream.fuel(config), FireStream.topaz(config), FireBulletFlight.of(config), Vecs.of(muzzle), Vecs.of(aimOf(mc.player, partial)), true);
        e.spawn = standBulletsAtMuzzle ? null : Vecs.of(spawnOf(mc.player, partial));
        e.remote = false;
        e.lastPacket = SIM.time;
        if (e.keyedSince < 0) e.keyedSince = SIM.time;
        if (SIM.time - e.keyedSince > OWN_WAIT && SIM.time - e.lastBullet > OWN_WAIT) e.firing = false;
    }

    /**
     * Where NTM lets a shooter's bullets out (EntityBulletBaseMK4: its eye and its gun's projectile offset, scoped or
     * not, turned by its yaw and pitch); its eye with no NTM gun in hand.
     */
    static Vec3 spawnOf(LivingEntity shooter, float partial) {
        Vec3 eye = shooter.getEyePosition(partial);
        float yaw = yawOf(shooter, partial), pitch = pitchOf(shooter, partial);
        if (ParticleStandHooks.ON && standOffset != null) return eye.add(standOffset.xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD));
        var stack = shooter.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return eye;
        try {
            var receiver = gun.getConfig(stack, 0).getReceivers(stack)[0];
            Vec3 off = ItemGunBaseNT.getIsAiming(stack) ? receiver.getProjectileOffsetScoped(stack) : receiver.getProjectileOffset(stack);
            if (off == null) return eye;
            return eye.add(new Vec3(off.z, off.y, off.x).xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD));
        } catch (RuntimeException e) {
            // a gun whose config wants more than the stack
            return eye;
        }
    }

    // the living things of the level, gathered once a frame for the drops' hits (12-03: the level's own search, each
    // drop's way each frame, was a twentieth of the frame with ten streams)
    // the frame's living things by 4-block columns (x, z), each in every column its box is over (12-03: every drop went
    // over all of them, 150 mobs in his world: a sixth of the frame's main thread under a stream)
    private static final java.util.ArrayList<LivingEntity> LIVING = new java.util.ArrayList<>();
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<it.unimi.dsi.fastutil.ints.IntArrayList> COLUMNS =
            new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private static final java.util.ArrayList<it.unimi.dsi.fastutil.ints.IntArrayList> SPARE = new java.util.ArrayList<>();
    private static AABB[] boxes = new AABB[64];
    private static boolean livingTaken;
    private static final int COLUMN = 2; // 4 blocks

    private static void living(ClientLevel level) {
        if (livingTaken) return;
        livingTaken = true;
        LIVING.clear();
        for (var list : COLUMNS.values()) {
            list.clear();
            SPARE.add(list);
        }
        COLUMNS.clear();
        for (var e : level.entitiesForRendering()) if (e instanceof LivingEntity l && l.isAlive()) LIVING.add(l);
        if (boxes.length < LIVING.size()) boxes = new AABB[LIVING.size() * 2];
        for (int i = 0; i < LIVING.size(); i++) {
            AABB b = boxes[i] = LIVING.get(i).getBoundingBox();
            int x0 = Mth.floor(b.minX) >> COLUMN, x1 = Mth.floor(b.maxX) >> COLUMN, z0 = Mth.floor(b.minZ) >> COLUMN, z1 = Mth.floor(b.maxZ) >> COLUMN;
            // (a giant's box: at most 8 columns a side, the rest never hit by a drop)
            if (x1 - x0 > 8 || z1 - z0 > 8) {
                x1 = Math.min(x1, x0 + 8);
                z1 = Math.min(z1, z0 + 8);
            }
            for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
                long k = (long) cx << 32 | cz & 0xFFFFFFFFL;
                var list = COLUMNS.get(k);
                if (list == null) COLUMNS.put(k, list = SPARE.isEmpty() ? new it.unimi.dsi.fastutil.ints.IntArrayList(4) : SPARE.removeLast());
                list.add(i);
            }
        }
    }

    static FireStreamDrops.World world(ClientLevel level) {
        return new FireStreamDrops.World() {
            // the game's smoke off the stream (FireAmbient)
            final FireAmbient.Smoke smoke = (thick, x, y, z, vx, vy, vz) -> level.addParticle(thick ? net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE
                    : net.minecraft.core.particles.ParticleTypes.SMOKE, x, y, z, vx, vy, vz);

            public FireStreamDrops.Hit hit(Vec3d fromD, Vec3d toD, int owner) {
                Vec3 from = Vecs.mc(fromD), to = Vecs.mc(toD);
                var h = PassableClip.clip(level, from, to);
                Vec3 end = h.getType() == HitResult.Type.BLOCK ? h.getLocation() : to;
                var targets = new java.util.ArrayList<FireStreamContact.Target>();
                AABB box = new AABB(from, end).inflate(0.01);
                living(level);
                if (!COLUMNS.isEmpty()) {
                    int x0 = Mth.floor(box.minX) >> COLUMN, x1 = Mth.floor(box.maxX) >> COLUMN, z0 = Mth.floor(box.minZ) >> COLUMN, z1 = Mth.floor(box.maxZ) >> COLUMN;
                    for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
                        var list = COLUMNS.get((long) cx << 32 | cz & 0xFFFFFFFFL);
                        if (list == null) continue;
                        for (int j = 0; j < list.size(); j++) {
                            int i = list.getInt(j);
                            LivingEntity e = LIVING.get(i);
                            AABB b = boxes[i];
                            if (e.getId() == owner || !b.intersects(box) || !e.isAlive()) continue;
                            // (one over two columns the drop's box is over: once)
                            boolean seen = false;
                            for (var t : targets) if (t.id() == e.getId()) seen = true;
                            if (!seen) targets.add(new FireStreamContact.Target(e.getId(), true, b));
                        }
                    }
                }
                return FireStreamContact.hit(from, to, owner, h, targets);
            }

            public boolean wet(Vec3d fromD, Vec3d toD, int fuel) {
                Vec3 from = Vecs.mc(fromD), to = Vecs.mc(toD);
                int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 16));
                for (int i = 0; i <= steps; i++) {
                    BlockPos p = BlockPos.containing(from.lerp(to, i / (double) steps));
                    // rain does not put out the stream (its bullets fly on and burn): only lying napalm goes out in it (FireLumps)
                    if (level.getFluidState(p).is(FluidTags.WATER)) return true;
                }
                return false;
            }

            public float day(Vec3d at) {
                return VoxelFire.sky(level, at.x(), at.y(), at.z()) * VoxelFire.daylight;
            }

            public void drop(FireStreamDrops.Drop d) {
                Vec3d p = d.position;
                // one frame's cube, held at its fuel's colour (the first stream's core); by day its first blocks out of
                // the nozzle blinding (the owner 11-19: as in life, not a coloured strip): white-hot (the gas's
                // blue-white), its light added to the frame as at night, a glow round it
                int ramp = FireStream.RAMP[d.fuel];
                float hold = FireStreamDrops.HOLD[d.fuel], hot = d.day * young((float) d.out);
                // its looks at the nozzle (the owner's F10, FireMuzzleLook: a fire shell, colour, ragged edges)
                FireMuzzleLook.cube(VoxelFire.SIM, d, ramp, d.day * (1F - hot), FireMuzzleLook.held(d, hold + (WHITE - hold) * hot, VoxelFire.clock));
                FireMuzzleLook.shell(VoxelFire.SIM, VoxelFire.STREAM_RNG, VoxelFire.clock, d, ramp, d.day);
                // what flies off it (the owner's F10, 12-03: sparks, embers, smoke, drips)
                //? if >=26 {
                FireAmbient.around(VoxelFire.SIM, VoxelFire.RNG, smoke, level.getMinY(), d, ramp);
                //?} else {
                /*FireAmbient.around(VoxelFire.SIM, VoxelFire.RNG, smoke, acup.gunfeel.McApi.minY(level), d, ramp);
                *///?}
                if (hot > 0F) halo(p.x(), p.y(), p.z(), ramp, hot, VoxelFire.STREAM_RNG);
                if (ParticleStandHooks.ON) acup.gunfeel.Wiring.checks().fire().streamDrop(d);
                // the stream's light: its drops' middle (streamLights); the stand's before (a light at every third
                // slice's first drop)
                if (standOldLight) {
                    if (d.id % 192 == 0) FireLight.candidate(p.x(), p.y(), p.z(), 0.4, FireStream.RAMP[d.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE, true);
                } else if (d.id >= 0) {
                    double[] l = LIGHTS.computeIfAbsent(d.owner, k -> new double[] {0, 0, 0, 0, 0, 0, 0, 0});
                    l[3] += p.x();
                    l[4] += p.y();
                    l[5] += p.z();
                    l[6]++;
                    l[7] = FireStream.RAMP[d.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
                }
            }

            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day) {
                FireStreamClient.puff(level, Vecs.mc(at), count, FireStream.RAMP[fuel], Vecs.mc(velocity), day, 1F);
            }

            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day, float calm) {
                FireStreamClient.puff(level, Vecs.mc(at), count, FireStream.RAMP[fuel], Vecs.mc(velocity), day, calm);
            }

            public void tongue(int fuel, Vec3d atD, Vec3d velocityD, float day, float calm, double out, int owner) {
                Vec3 at = Vecs.mc(atD), velocity = Vecs.mc(velocityD);
                if (!FireMuzzleLook.onTongues(fuel, out)) FireStreamClient.puff(level, at, 1, FireStream.RAMP[fuel], velocity, day, calm);
                else lookTongue(level, at, fuel, FireStream.RAMP[fuel], velocity, day, calm, out, owner);
            }

            public void fall(int fuel, Vec3d atD, Vec3d vD, float day) {
                Vec3 at = Vecs.mc(atD), v = Vecs.mc(vD);
                var r = VoxelFire.STREAM_RNG;
                float lod = FireLod.thin(FireLod.STREAM, at.x, at.y, at.z, r);
                if (lod == 0F) return;
                // (its ground the block it meets falling, not one under where it broke off: lobbed, that was 6 blocks
                // down at most, then it lay in the air)
                //? if >=26 {
                VoxelFire.sized(VoxelFire.SIM.spawn(at.x, at.y, at.z, (float) v.x, (float) v.y, (float) v.z, 3F, level.getMinY(), FireStream.RAMP[fuel], r.next() * 100F,
                //?} else {
                /*VoxelFire.sized(VoxelFire.SIM.spawn(at.x, at.y, at.z, (float) v.x, (float) v.y, (float) v.z, 3F, acup.gunfeel.McApi.minY(level), FireStream.RAMP[fuel], r.next() * 100F,
                *///?}
                        FireStream.FALL, day, -FireStreamDrops.HOLD[fuel]), lod);
            }

            public void pilot(Vec3d atD, Vec3d vD, float day) {
                Vec3 at = Vecs.mc(atD), v = Vecs.mc(vD);
                var r = VoxelFire.STREAM_RNG;
                VoxelFire.SIM.spawn(at.x + r.range(-0.04F, 0.04F), at.y + r.range(-0.04F, 0.04F), at.z + r.range(-0.04F, 0.04F), (float) v.x + r.range(-0.2F, 0.2F),
                        r.range(0.2F, 0.6F), (float) v.z + r.range(-0.2F, 0.2F), r.range(0.15F, 0.3F), at.y - 2, FireCubes.FIRE, r.next() * 100F, 0.6F, 0F); // light added by day too
            }

            public void ended(FireStreamDrops.Drop d, FireStreamDrops.Hit hit) {
                if (hit != null) VoxelFire.impact(d.position.x(), d.position.y(), d.position.z());
                if (ParticleStandHooks.ON) acup.gunfeel.Wiring.checks().fire().streamEnded(d);
            }
        };
    }

    // the ground under a place (6 blocks down at most)
    static double floor(ClientLevel level, Vec3 at) {
        var h = level.clip(new ClipContext(at, at.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return h.getType() == HitResult.Type.BLOCK ? h.getLocation().y : at.y - 6;
    }

    // a tongue by the nozzle with its looks (FireMuzzleLook.tongue), from a point jittered about the drop (its calm of
    // 0.05 blocks), not through a block
    static void lookTongue(ClientLevel level, Vec3 at, int fuel, int ramp, Vec3 v, float day, float calm, double out, int owner) {
        var r = VoxelFire.STREAM_RNG;
        double floor = floor(level, at);
        float jitter = 0.05F * calm;
        Vec3 p = at.add(r.range(-jitter, jitter), r.range(-jitter, jitter), r.range(-jitter, jitter));
        if (PassableClip.clip(level, at, p).getType() == HitResult.Type.BLOCK) p = at;
        FireMuzzleLook.tongue(VoxelFire.SIM, r, VoxelFire.clock, Vecs.of(p), floor, fuel, ramp, Vecs.of(v), day, calm, out, owner,
                ParticleStandHooks.ON ? FireStreamClient::standTongue : null);
    }

    // the stand's look at a tongue born by the nozzle (FireMuzzleLook.Probe): to the stand through the client's checks
    private static void standTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp,
            float seed, float timeScale) {
        acup.gunfeel.Wiring.checks().fire().streamTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, timeScale);
    }

    // the demo's puff: tongues off a point, drifting a fifth of the way they were going, aside and up calm (0..1) of the
    // demo's (by the nozzle: there a tongue drifting off a jet 0.05 blocks wide looked one jumping about it); none through
    // a block
    static void puff(ClientLevel level, Vec3 at, int count, int ramp, Vec3 v, float day, float calm) {
        var r = VoxelFire.STREAM_RNG;
        double floor = floor(level, at);
        float side = 0.6F * calm, jitter = 0.05F * calm;
        for (int i = 0; i < count; i++) {
            Vec3 p = at.add(r.range(-jitter, jitter), r.range(-jitter, jitter), r.range(-jitter, jitter));
            if (PassableClip.clip(level, at, p).getType() == HitResult.Type.BLOCK) p = at;
            float vx = (float) v.x * 0.2F + r.range(-side, side), vy = (float) v.y * 0.2F + r.range(0, calm), vz = (float) v.z * 0.2F + r.range(-side, side);
            float life = r.range(0.3F, 0.7F), seed = r.next() * 100;
            float lod = FireLod.thin(FireLod.STREAM, p.x, p.y, p.z, r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawnTongue(p.x, p.y, p.z, vx, vy, vz, life, floor, ramp, seed, day, 1F), lod);
            if (ParticleStandHooks.ON) acup.gunfeel.Wiring.checks().fire().streamTongue(p.x, p.y, p.z, vx, vy, vz, life, floor, ramp, seed, 1F);
        }
    }

    /**
     * The streams' lights: one a stream (its owner's), where its drops are on the whole, moved only once that is more than
     * {@link #LIGHT_MOVE} off (the owner 11-21: the light flickered again with many fires about: a light at every few
     * slices' drop, flying a block and more a frame, went into another of FireLight's cells each frame and the lights
     * picked changed with it). Its strength a burning mob's.
     */
    static final double LIGHT_MOVE = 1.0, LIGHT_STRENGTH = 1.5;
    /** The stand's: the streams' lights as before (fire-lt-30-so). */
    static boolean standOldLight;
    // owner to {its light's x, y, z, this frame's drops' sums x, y, z, their count, the ramp}
    private static final Int2ObjectOpenHashMap<double[]> LIGHTS = new Int2ObjectOpenHashMap<>();

    private static void streamLights() {
        for (var it = LIGHTS.values().iterator(); it.hasNext();) {
            double[] l = it.next();
            if (l[6] == 0) {
                it.remove();
                continue;
            }
            double x = l[3] / l[6], y = l[4] / l[6], z = l[5] / l[6];
            boolean fresh = l[0] == 0 && l[1] == 0 && l[2] == 0;
            if (fresh || (x - l[0]) * (x - l[0]) + (y - l[1]) * (y - l[1]) + (z - l[2]) * (z - l[2]) > LIGHT_MOVE * LIGHT_MOVE) {
                l[0] = x;
                l[1] = y;
                l[2] = z;
            }
            FireLight.candidate(l[0], l[1], l[2], LIGHT_STRENGTH, (int) l[7], true);
            l[3] = l[4] = l[5] = l[6] = 0;
        }
    }

    // the level the stream is in: another (a dimension changed, a world joined) and what flew in the last is gone
    private static ClientLevel streamLevel;

    static void frame(ClientLevel level, float dt, float partial) {
        Runnable r = begin(level, dt, partial);
        if (r != null) r.run();
    }

    /**
     * The frame's stream: what the render thread must read (who fires, from where, along what aim) taken now; the rest
     * (the drops' flight against the blocks and the mobs, the stream's cubes) the returned run, on the cubes' thread
     * while the world is drawn (12-03: a fifth of the render thread under a stream). Null: nothing to run.
     */
    static Runnable begin(ClientLevel level, float dt, float partial) {
        if (dt <= 0) return null;
        if (level != streamLevel) {
            SIM.clear();
            PACKETS.clear();
            LIGHTS.clear();
            streamLevel = level;
        }
        if (ParticleStandHooks.ON) {
            FireStand stand = acup.gunfeel.Wiring.checks().fire();
            stand.streamBegin(dt, VoxelFire.clock);
            if (stand.streamTaken()) stand.streamWalls(FireWalls.walls((a, b) -> PassableClip.clip(level, a, b)));
        }
        PACKETS.values().removeIf(p -> p.bullet.isRemoved() || p.bullet.level() != level);
        var mc = Minecraft.getInstance();
        // others: from their muzzle along their look now, while their bullets come
        for (var e : SIM.emitters.values()) {
            if (!e.remote) continue;
            if (level.getEntity(e.owner) instanceof LivingEntity shooter && shooter != mc.player) {
                e.muzzle = Vecs.of(FireStream.muzzleOf(shooter, partial, mc));
                e.direction = Vecs.of(aimOf(shooter, partial));
                e.spawn = standBulletsAtMuzzle ? null : Vecs.of(spawnOf(shooter, partial));
                e.firing = SIM.time - e.lastPacket <= REMOTE_WAIT;
            } else {
                e.firing = false;
                e.remote = false;
            }
        }
        local(partial);
        SIM.density = VoxelFire.density();
        long emitted = SIM.emitted, tongues = SIM.tongues, drawn = SIM.drawn;
        FireMuzzleLook.dt = Math.min(dt, 0.1F);
        FireMuzzleLook.frame();
        livingTaken = false;
        return () -> run(level, dt, partial, emitted, tongues, drawn);
    }

    private static void run(ClientLevel level, float dt, float partial, long emitted, long tongues, long drawn) {
        SIM.frame(dt, world(level));
        streamLights();
        FireStream.shotsLast = (int) (SIM.drawn - drawn);
        FireStream.spotsLast = 0;
        // (the stand's probe only while it is taken: the bullets against every slice cost a twentieth of the frame)
        FireStand stand = ParticleStandHooks.ON ? acup.gunfeel.Wiring.checks().fire() : FireStand.NONE;
        if (stand.streamTaken()) {
            stand.streamRates(SIM.emitted - emitted, SIM.tongues - tongues);
            // the bullets against the stream's line: the stream goes where they fly
            for (Packet p : PACKETS.values()) {
                double[] o = SIM.against(p.owner, Vecs.of(p.bullet.getPosition(partial)));
                if (o != null) stand.streamFollow(o[0], o[1], o[2]);
            }
            stand.streamEnd();
        }
    }

    static String report() {
        return "slices " + SIM.slices.size() + " emitters " + SIM.emitters.values().stream().filter(e -> e.firing).count();
    }

    // a shooter's turn its bullets go by: the player's own as it is drawn; another's as NTM reads it (its body's yaw, not
    // its head's: EntityBulletBaseMK4 takes getYRot and getXRot), between its last two ticks
    private static float yawOf(LivingEntity shooter, float partial) {
        return shooter == Minecraft.getInstance().player ? shooter.getViewYRot(partial) : Mth.rotLerp(partial, shooter.yRotO, shooter.getYRot());
    }

    private static float pitchOf(LivingEntity shooter, float partial) {
        return shooter == Minecraft.getInstance().player ? shooter.getViewXRot(partial) : Mth.lerp(partial, shooter.xRotO, shooter.getXRot());
    }

    /** The way a shooter's bullets go: by the turn they are let out at (spawnOf's). */
    static Vec3 aimOf(LivingEntity shooter, float partial) {
        return Vec3.directionFromRotation(pitchOf(shooter, partial), yawOf(shooter, partial));
    }

    static void clear() {
        SIM.clear();
        PACKETS.clear();
        streamLevel = null;
        standFiring = false;
        standMuzzle = null;
        standBulletsAtMuzzle = false;
        standOffset = null;
    }

    /** The colour (a ramp's age) of the stream white-hot at the nozzle by day: its first, nearly white (gas: blue-white). */
    static final float WHITE = 0.045F;
    /** Glow cubes round each white-hot core cube (at its hottest), and their colour: the ramp's first, faint. */
    static final float HALO = 3F, HALO_HELD = 0.015F;

    // how hot (white, its light added) the stream is by day at a way from the gun: all of it to 2.5 blocks, none past 4
    static float young(float d) {
        float x = Math.max(0F, Math.min(1F, (d - 2.5F) / 1.5F));
        return 1F - x * x * (3F - 2F * x);
    }

    // a glow round a white-hot core cube: faint white cubes about it, a third of a block out at most, drawn a frame
    // each (new each frame, so it shimmers); their light added by day too
    private static void halo(double x, double y, double z, int ramp, float hot, FireRng r) {
        float e = HALO * hot;
        int m = (int) e;
        if (r.next() < e - m) m++;
        for (int i = 0; i < m; i++) {
            float ax = r.range(-1F, 1F), ay = r.range(-1F, 1F), az = r.range(-1F, 1F), d2 = ax * ax + ay * ay + az * az;
            if (d2 > 1F || d2 < 0.05F) continue;
            float lod = FireLod.thin(FireLod.STREAM, x, y, z, r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawn(x + ax * 0.3, y + ay * 0.3, z + az * 0.3, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, 0F, HALO_HELD), lod);
        }
    }
}
