package acup.gunfeel.fire;

import java.util.ArrayList;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;

import acup.gunfeel.BlockHit;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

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
        Packet p = PACKETS.get(b.getEntityId());
        if (p == null) {
            EntityLivingBase shooter = FireStream.shooter(b, 1F);
            PACKETS.put(b.getEntityId(), p = new Packet(b, shooter == null ? -1 : shooter.getEntityId()));
            if (shooter != null) {
                Minecraft mc = Minecraft.getMinecraft();
                var e = SIM.emitter(shooter.getEntityId());
                e.lastBullet = SIM.time;
                if (shooter != mc.thePlayer) {
                    SIM.source(shooter.getEntityId(), FireStream.fuel(b.config), FireStream.topaz(b.config), FireBulletFlight.of(b.config),
                            FireStream.muzzleOf(shooter, 1F, mc), aimOf(shooter, 1F), true);
                    e.spawn = spawnOf(shooter, 1F);
                    e.remote = true;
                    e.lastPacket = SIM.time;
                }
            }
        }
        p.sweep = VoxelFire.sweep;
        return true;
    }

    static boolean ticked(EntityBulletBaseMK4 b) {
        Packet p = PACKETS.get(b.getEntityId());
        return p != null && p.sweep == VoxelFire.sweep;
    }

    // the player's own stream: its fire key held with a flame fuel loaded and not reloading, from its muzzle along its
    // aim now; held a while with none of its bullets coming, not
    private static void local(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null) return;
        int owner = player.getEntityId();
        BulletConfig config = null;
        ItemStack stack = player.getHeldItem();
        // (NTM's own word of its key: it takes the game's attack key from under a gun)
        if (stack != null && stack.getItem() instanceof ItemGunBaseNT gun && gun.getConfigCount() > 0 && mc.currentScreen == null
                && HbmPlayerProps.getData(player).getKeyPressed(EnumKeybind.GUN_PRIMARY)) {
            Receiver[] rs = gun.getConfig(stack, 0).getReceivers(stack);
            IMagazine<?> mag = rs == null || rs.length == 0 ? null : rs[0].getMagazine(stack);
            // only while NTM would fire it: not while it is drawn (just taken in hand), reloaded or jammed (a stream
            // let out on the key then is one no bullet follows)
            if (mag != null && mag.getAmount(stack, player.inventory) > 0 && FireBulletFlight.gunReady(ItemGunBaseNT.getState(stack, 0))
                    && mag.getType(stack, player.inventory) instanceof BulletConfig c && FireStream.fuel(c) >= 0 && !FireStream.daybreaker(c)) config = c;
        }
        var e = SIM.emitters.get(owner);
        if (config == null) {
            if (e != null) {
                e.firing = false;
                e.keyedSince = -1;
            }
            return;
        }
        e = SIM.source(owner, FireStream.fuel(config), FireStream.topaz(config), FireBulletFlight.of(config), FireStream.muzzleOf(player, partial, mc),
                aimOf(player, partial), true);
        e.spawn = spawnOf(player, partial);
        e.remote = false;
        e.lastPacket = SIM.time;
        if (e.keyedSince < 0) e.keyedSince = SIM.time;
        if (SIM.time - e.keyedSince > OWN_WAIT && SIM.time - e.lastBullet > OWN_WAIT) e.firing = false;
    }

    /**
     * Where NTM lets a shooter's bullets out (EntityBulletBaseMK4: its eye and its gun's projectile offset, scoped or
     * not, turned by its yaw and pitch); its eye with no NTM gun in hand.
     */
    static Vec3d spawnOf(EntityLivingBase shooter, float partial) {
        Vec3d eye = FireStream.eye(shooter, partial);
        ItemStack stack = shooter.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun)) return eye;
        try {
            Receiver receiver = gun.getConfig(stack, 0).getReceivers(stack)[0];
            Vec3 off = ItemGunBaseNT.getIsAiming(stack) ? receiver.getProjectileOffsetScoped(stack) : receiver.getProjectileOffset(stack);
            if (off == null) return eye;
            // (on, up, aside; NTM's own turns of it)
            Vec3 at = Vec3.createVectorHelper(off.zCoord, off.yCoord, off.xCoord);
            at.rotateAroundX(-pitchOf(shooter, partial) / 180F * (float) Math.PI);
            at.rotateAroundY(-yawOf(shooter, partial) / 180F * (float) Math.PI);
            return eye.add(at.xCoord, at.yCoord, at.zCoord);
        } catch (RuntimeException e) {
            // a gun whose config wants more than the stack
            return eye;
        }
    }

    // the frame's living things by 4-block columns (x, z), each in every column its box is over: gathered once for the
    // drops' hits, not looked for by each drop
    private static final ArrayList<EntityLivingBase> LIVING = new ArrayList<>();
    private static final Long2ObjectOpenHashMap<IntArrayList> COLUMNS = new Long2ObjectOpenHashMap<>();
    private static final ArrayList<IntArrayList> SPARE = new ArrayList<>();
    private static AxisAlignedBB[] boxes = new AxisAlignedBB[64];
    private static final int COLUMN = 2; // 4 blocks

    // (on the game's thread, at the frame's start: a list of the level's is not to be walked on another)
    private static void living(World level) {
        LIVING.clear();
        for (var list : COLUMNS.values()) {
            list.clear();
            SPARE.add(list);
        }
        COLUMNS.clear();
        for (int i = 0; i < level.loadedEntityList.size(); i++)
            if (level.loadedEntityList.get(i) instanceof EntityLivingBase l && l.isEntityAlive()) LIVING.add(l);
        if (boxes.length < LIVING.size()) boxes = new AxisAlignedBB[LIVING.size() * 2];
        for (int i = 0; i < LIVING.size(); i++) {
            // (1.7.10 moves the box itself: a copy)
            AxisAlignedBB b = boxes[i] = LIVING.get(i).boundingBox.copy();
            int x0 = FireWorld.floor(b.minX) >> COLUMN, x1 = FireWorld.floor(b.maxX) >> COLUMN, z0 = FireWorld.floor(b.minZ) >> COLUMN, z1 = FireWorld.floor(b.maxZ) >> COLUMN;
            // (a giant's box: at most 8 columns a side, the rest never hit by a drop)
            if (x1 - x0 > 8 || z1 - z0 > 8) {
                x1 = Math.min(x1, x0 + 8);
                z1 = Math.min(z1, z0 + 8);
            }
            for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
                long k = (long) cx << 32 | cz & 0xFFFFFFFFL;
                var list = COLUMNS.get(k);
                if (list == null) COLUMNS.put(k, list = SPARE.isEmpty() ? new IntArrayList(4) : SPARE.remove(SPARE.size() - 1));
                list.add(i);
            }
        }
    }

    // the game's smoke off the stream (FireAmbient), told on the cubes' thread, let out on the game's (smoke)
    private static final ArrayList<double[]> SMOKE = new ArrayList<>();
    private static final FireAmbient.Smoke SMOKES = (thick, x, y, z, vx, vy, vz) -> SMOKE.add(new double[] {thick ? 1 : 0, x, y, z, vx, vy, vz});

    static void smoke(World level) {
        for (double[] s : SMOKE) level.spawnParticle(s[0] == 1 ? "largesmoke" : "smoke", s[1], s[2], s[3], s[4], s[5], s[6]);
        SMOKE.clear();
    }

    static FireStreamDrops.World world(World level) {
        FireWorld world = FireWorld.of(level);
        return new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3d from, Vec3d to, int owner) {
                BlockHit h = world.bullet(from, to);
                Vec3d end = h.miss() ? to : FireWorld.of(h.hitVec);
                ArrayList<FireStreamContact.Target> targets = new ArrayList<>();
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(Math.min(from.x(), end.x()), Math.min(from.y(), end.y()), Math.min(from.z(), end.z()),
                        Math.max(from.x(), end.x()), Math.max(from.y(), end.y()), Math.max(from.z(), end.z())).expand(0.01, 0.01, 0.01);
                if (!COLUMNS.isEmpty()) {
                    int x0 = FireWorld.floor(box.minX) >> COLUMN, x1 = FireWorld.floor(box.maxX) >> COLUMN, z0 = FireWorld.floor(box.minZ) >> COLUMN, z1 = FireWorld.floor(box.maxZ) >> COLUMN;
                    for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
                        var list = COLUMNS.get((long) cx << 32 | cz & 0xFFFFFFFFL);
                        if (list == null) continue;
                        for (int j = 0; j < list.size(); j++) {
                            int i = list.getInt(j);
                            EntityLivingBase e = LIVING.get(i);
                            AxisAlignedBB b = boxes[i];
                            if (e.getEntityId() == owner || !b.intersectsWith(box) || !e.isEntityAlive()) continue;
                            // (one over two columns the drop's box is over: once)
                            boolean seen = false;
                            for (var t : targets) if (t.id() == e.getEntityId()) seen = true;
                            if (!seen) targets.add(new FireStreamContact.Target(e.getEntityId(), true, b));
                        }
                    }
                }
                return FireStreamContact.hit(from, to, owner, h, targets);
            }

            public boolean wet(Vec3d from, Vec3d to, int fuel) {
                int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 16));
                for (int i = 0; i <= steps; i++) {
                    Vec3d p = from.lerp(to, i / (double) steps);
                    // rain does not put out the stream (its bullets fly on and burn): only lying napalm goes out in it (FireLumps)
                    if (world.water(p.x(), p.y(), p.z())) return true;
                }
                return false;
            }

            public float day(Vec3d at) {
                return world.sky(at.x(), at.y(), at.z()) * VoxelFire.daylight;
            }

            public void drop(FireStreamDrops.Drop d) {
                Vec3d p = d.position;
                // one frame's cube, held at its fuel's colour (the first stream's core); by day its first blocks out of
                // the nozzle blinding(as in life, not a coloured strip): white-hot (the gas's
                // blue-white), its light added to the frame as at night, a glow round it
                int ramp = FireStream.RAMP[d.fuel];
                float hold = FireStreamDrops.HOLD[d.fuel], hot = d.day * young((float) d.out);
                // its looks at the nozzle (FireMuzzleLook: a fire shell, colour, ragged edges)
                FireMuzzleLook.cube(VoxelFire.SIM, d, ramp, d.day * (1F - hot), FireMuzzleLook.held(d, hold + (WHITE - hold) * hot, VoxelFire.clock));
                FireMuzzleLook.shell(VoxelFire.SIM, VoxelFire.STREAM_RNG, VoxelFire.clock, d, ramp, d.day);
                // what flies off it (sparks, embers, smoke, drips)
                FireAmbient.around(VoxelFire.SIM, VoxelFire.RNG, SMOKES, world.minY(), d, ramp);
                if (hot > 0F) halo(p.x(), p.y(), p.z(), ramp, hot, VoxelFire.STREAM_RNG);
                // the stream's light: its drops' middle (streamLights)
                if (d.id >= 0) {
                    double[] l = LIGHTS.computeIfAbsent(d.owner, k -> new double[] {0, 0, 0, 0, 0, 0, 0, 0});
                    l[3] += p.x();
                    l[4] += p.y();
                    l[5] += p.z();
                    l[6]++;
                    l[7] = FireStream.RAMP[d.fuel] == FireCubes.BALEFIRE ? FireCubes.BALEFIRE : FireCubes.FIRE;
                }
            }

            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day) {
                FireStreamClient.puff(world, at, count, FireStream.RAMP[fuel], velocity, day, 1F);
            }

            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day, float calm) {
                FireStreamClient.puff(world, at, count, FireStream.RAMP[fuel], velocity, day, calm);
            }

            public void tongue(int fuel, Vec3d at, Vec3d velocity, float day, float calm, double out, int owner) {
                if (!FireMuzzleLook.onTongues(fuel, out)) FireStreamClient.puff(world, at, 1, FireStream.RAMP[fuel], velocity, day, calm);
                else lookTongue(world, at, fuel, FireStream.RAMP[fuel], velocity, day, calm, out, owner);
            }

            public void fall(int fuel, Vec3d at, Vec3d v, float day) {
                var r = VoxelFire.STREAM_RNG;
                float lod = FireLod.thin(FireLod.STREAM, at.x(), at.y(), at.z(), r);
                if (lod == 0F) return;
                // (its ground the block it meets falling, not one under where it broke off: lobbed, that was 6 blocks
                // down at most, then it lay in the air)
                VoxelFire.sized(VoxelFire.SIM.spawn(at.x(), at.y(), at.z(), (float) v.x(), (float) v.y(), (float) v.z(), 3F, world.minY(), FireStream.RAMP[fuel], r.next() * 100F,
                        FireStream.FALL, day, -FireStreamDrops.HOLD[fuel]), lod);
            }

            public void pilot(Vec3d at, Vec3d v, float day) {
                var r = VoxelFire.STREAM_RNG;
                VoxelFire.SIM.spawn(at.x() + r.range(-0.04F, 0.04F), at.y() + r.range(-0.04F, 0.04F), at.z() + r.range(-0.04F, 0.04F), (float) v.x() + r.range(-0.2F, 0.2F),
                        r.range(0.2F, 0.6F), (float) v.z() + r.range(-0.2F, 0.2F), r.range(0.15F, 0.3F), at.y() - 2, FireCubes.FIRE, r.next() * 100F, 0.6F, 0F); // light added by day too
            }

            public void ended(FireStreamDrops.Drop d, FireStreamDrops.Hit hit) {
                if (hit != null) VoxelFire.impact(d.position.x(), d.position.y(), d.position.z());
            }
        };
    }

    // the ground under a place (6 blocks down at most)
    private static double floor(FireWorld world, Vec3d at) {
        RayHit h = world.clip(at.x(), at.y(), at.z(), at.x(), at.y() - 6, at.z(), WorldView.FLUID_ANY);
        return h.block ? h.y : at.y() - 6;
    }

    // a tongue by the nozzle with its looks (FireMuzzleLook.tongue), from a point jittered about the drop (its calm of
    // 0.05 blocks), not through a block
    private static void lookTongue(FireWorld world, Vec3d at, int fuel, int ramp, Vec3d v, float day, float calm, double out, int owner) {
        FireRng r = VoxelFire.STREAM_RNG;
        double floor = floor(world, at);
        FireMuzzleLook.tongue(VoxelFire.SIM, r, VoxelFire.clock, jittered(world, at, r, 0.05F * calm), floor, fuel, ramp, v, day, calm, out, owner, null);
    }

    private static Vec3d jittered(FireWorld world, Vec3d at, FireRng r, float jitter) {
        Vec3d p = at.add(r.range(-jitter, jitter), r.range(-jitter, jitter), r.range(-jitter, jitter));
        return world.bullet(at, p).miss() ? p : at;
    }

    // the demo's puff: tongues off a point, drifting a fifth of the way they were going, aside and up calm (0..1) of the
    // demo's (by the nozzle: there a tongue drifting off a jet 0.05 blocks wide looked one jumping about it); none through
    // a block
    private static void puff(FireWorld world, Vec3d at, int count, int ramp, Vec3d v, float day, float calm) {
        FireRng r = VoxelFire.STREAM_RNG;
        double floor = floor(world, at);
        float side = 0.6F * calm, jitter = 0.05F * calm;
        for (int i = 0; i < count; i++) {
            Vec3d p = jittered(world, at, r, jitter);
            float vx = (float) v.x() * 0.2F + r.range(-side, side), vy = (float) v.y() * 0.2F + r.range(0, calm), vz = (float) v.z() * 0.2F + r.range(-side, side);
            float life = r.range(0.3F, 0.7F), seed = r.next() * 100;
            float lod = FireLod.thin(FireLod.STREAM, p.x(), p.y(), p.z(), r);
            if (lod == 0F) continue;
            VoxelFire.sized(VoxelFire.SIM.spawnTongue(p.x(), p.y(), p.z(), vx, vy, vz, life, floor, ramp, seed, day, 1F), lod);
        }
    }

    /**
     * The streams' lights: one a stream (its owner's), where its drops are on the whole, moved only once that is more than
     * {@link #LIGHT_MOVE} off (the light flickered with many fires about: a light at every few
     * slices' drop, flying a block and more a frame, went into another of FireLight's cells each frame and the lights
     * picked changed with it). Its strength a burning mob's.
     */
    static final double LIGHT_MOVE = 1.0, LIGHT_STRENGTH = 1.5;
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
    private static World streamLevel;

    static void frame(World level, float dt, float partial) {
        Runnable r = begin(level, dt, partial);
        if (r != null) r.run();
    }

    /**
     * The frame's stream: what the render thread must read (who fires, from where, along what aim) taken now; the rest
     * (the drops' flight against the blocks and the mobs, the stream's cubes) the returned run, on the cubes' thread
     * while the world is drawn (a fifth of the render thread under a stream). Null: nothing to run.
     */
    static Runnable begin(World level, float dt, float partial) {
        if (dt <= 0) return null;
        if (level != streamLevel) {
            SIM.clear();
            PACKETS.clear();
            LIGHTS.clear();
            streamLevel = level;
        }
        PACKETS.values().removeIf(p -> p.bullet.isDead || p.bullet.worldObj != level);
        Minecraft mc = Minecraft.getMinecraft();
        // others: from their muzzle along their look now, while their bullets come
        for (var e : SIM.emitters.values()) {
            if (!e.remote) continue;
            if (level.getEntityByID(e.owner) instanceof EntityLivingBase shooter && shooter != mc.thePlayer) {
                e.muzzle = FireStream.muzzleOf(shooter, partial, mc);
                e.direction = aimOf(shooter, partial);
                e.spawn = spawnOf(shooter, partial);
                e.firing = SIM.time - e.lastPacket <= REMOTE_WAIT;
            } else {
                e.firing = false;
                e.remote = false;
            }
        }
        local(partial);
        SIM.density = VoxelFire.density();
        FireMuzzleLook.dt = Math.min(dt, 0.1F);
        FireMuzzleLook.frame();
        living(level);
        return () -> {
            SIM.frame(dt, world(level));
            streamLights();
        };
    }

    // a shooter's turn its bullets go by: the player's own as it is drawn; another's as NTM reads it (its body's yaw, not
    // its head's: EntityBulletBaseMK4 takes getYRot and getXRot), between its last two ticks
    private static float yawOf(EntityLivingBase shooter, float partial) {
        return shooter.prevRotationYaw + (shooter.rotationYaw - shooter.prevRotationYaw) * partial;
    }

    private static float pitchOf(EntityLivingBase shooter, float partial) {
        return shooter.prevRotationPitch + (shooter.rotationPitch - shooter.prevRotationPitch) * partial;
    }

    /** The way a shooter's bullets go: by the turn they are let out at (spawnOf's). */
    static Vec3d aimOf(EntityLivingBase shooter, float partial) {
        double p = Math.toRadians(pitchOf(shooter, partial)), y = Math.toRadians(yawOf(shooter, partial)), flat = Math.cos(p);
        return new Vec3d(-Math.sin(y) * flat, -Math.sin(p), Math.cos(y) * flat);
    }

    static void clear() {
        SIM.clear();
        PACKETS.clear();
        streamLevel = null;
        SMOKE.clear();
        LIVING.clear();
        COLUMNS.clear();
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
