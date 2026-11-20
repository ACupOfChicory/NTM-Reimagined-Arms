package acup.gunfeel.fire;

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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** World and input adapter for the demo's independent particles. */
final class FireStreamClient {
    static final FireStreamDrops SIM = new FireStreamDrops(0x5EED);
    private static final float[] HELD = {0.2F, 0.05F, 0.2F, 0.2F};
    private static final Int2ObjectOpenHashMap<Packet> PACKETS = new Int2ObjectOpenHashMap<>();
    private static final class Packet {
        final EntityBulletBaseMK4 bullet;
        int sweep;
        Packet(EntityBulletBaseMK4 bullet) { this.bullet = bullet; }
    }

    static boolean tick(EntityBulletBaseMK4 b) {
        Packet p = PACKETS.get(b.getId());
        if (p == null) {
            PACKETS.put(b.getId(), p = new Packet(b));
            LivingEntity shooter = FireStream.shooter(b, 1F);
            if (shooter != null) {
                Vec3 direction = b.getDeltaMovement().normalize();
                if (direction.lengthSqr() < 1e-9) direction = shooter.getViewVector(1F);
                SIM.packet(shooter.getId(), FireStream.fuel(b.config), FireStream.muzzleOf(shooter, 1F, Minecraft.getInstance()), direction, speed(b.config, b));
            }
            if (ParticleStandHooks.ON) FireStreamProbe.bullet(b.getId());
        }
        p.sweep = VoxelFire.sweep;
        return true;
    }

    static boolean ticked(EntityBulletBaseMK4 b) {
        Packet p = PACKETS.get(b.getId());
        return p != null && p.sweep == VoxelFire.sweep;
    }

    static double speed(BulletConfig config, EntityBulletBaseMK4 bullet) {
        double heading = bullet == null ? 1 : bullet.getDeltaMovement().length();
        return Math.max(0.01, heading * (config == null ? 1 : config.velocity) * 20);
    }

    // The stand drives input explicitly because its camera can be detached from its shooting player.
    static boolean standFiring;
    static BulletConfig standConfig;
    static Vec3 standMuzzle;

    private static void local(float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int owner = mc.player.getId();
        var old = SIM.emitters.get(owner);
        if (old != null) { old.firing = false; old.remote = false; }
        if (ParticleStandHooks.ON && standFiring && standConfig != null && !FireStream.daybreaker(standConfig)) {
            SIM.source(owner, FireStream.fuel(standConfig), standMuzzle != null ? standMuzzle : FireStream.muzzleOf(mc.player, 1F, mc),
                    mc.player.getViewVector(1F), speed(standConfig, null), true).lastPacket = SIM.time;
            return;
        }
        if (!mc.options.keyAttack.isDown() || mc.gui.screen() != null || mc.player.isSpectator()) return;
        var stack = mc.player.getMainHandItem();
        var mag = acup.gunfeel.AmmoLock.primary(stack);
        if (mag == null || mag.getAmount(stack, mc.player.getInventory()) <= 0
                || ItemGunBaseNT.getState(stack, 0) == ItemGunBaseNT.GunState.RELOADING) return;
        if (!(mag.getType(stack, mc.player.getInventory()) instanceof BulletConfig config)
                || FireStream.fuel(config) < 0 || FireStream.daybreaker(config)) return;
        SIM.source(owner, FireStream.fuel(config), FireStream.muzzleOf(mc.player, 1F, mc), mc.player.getViewVector(1F), speed(config, null), true)
                .lastPacket = SIM.time;
    }

    static FireStreamDrops.World world(ClientLevel level) {
        return new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3 from, Vec3 to, int owner) {
                var h = PassableClip.clip(level, from, to);
                Vec3 end = h.getType() == HitResult.Type.BLOCK ? h.getLocation() : to;
                var targets = new java.util.ArrayList<FireStreamContact.Target>();
                for (var e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(0.01), e -> e.isAlive() && e.getId() != owner))
                    targets.add(new FireStreamContact.Target(e.getId(), true, e.getBoundingBox()));
                return FireStreamContact.hit(from, to, owner, h, targets);
            }
            public boolean wet(Vec3 from, Vec3 to, int fuel) {
                int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 16));
                for (int i = 0; i <= steps; i++) {
                    BlockPos p = BlockPos.containing(from.lerp(to, i / (double) steps));
                    // rain does not put out a drop in flight (its bullet flies on and burns): only lying napalm goes out in it (FireLumps)
                    if (level.getFluidState(p).is(FluidTags.WATER)) return true;
                }
                return false;
            }
            public void puff(FireStreamDrops.Drop d, Vec3 at, int count, Vec3 velocity) {
                FireStreamClient.puff(level, at, count, FireStream.RAMP[d.fuel], velocity.scale(1 / d.timeScale), (float) d.timeScale);
            }
            public void ended(FireStreamDrops.Drop d, FireStreamDrops.Hit hit) {
                if (hit != null) VoxelFire.impact(d.position.x, d.position.y, d.position.z);
                if (ParticleStandHooks.ON) FireStreamProbe.ended(d);
            }
        };
    }

    private static void puff(ClientLevel level, Vec3 at, int count, int ramp, Vec3 v, float timeScale) {
        var r = VoxelFire.RNG;
        var floorHit = level.clip(new ClipContext(at, at.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        double floor = floorHit.getType() == HitResult.Type.BLOCK ? floorHit.getLocation().y : at.y - 6;
        float day = VoxelFire.sky(level, at.x, at.y, at.z) * VoxelFire.daylight;
        for (int i = 0; i < count; i++) {
            Vec3 p = at.add(r.range(-0.05F, 0.05F), r.range(-0.05F, 0.05F), r.range(-0.05F, 0.05F));
            if (PassableClip.clip(level, at, p).getType() == HitResult.Type.BLOCK) p = at;
            float vx = (float) v.x * 0.2F + r.range(-0.6F, 0.6F), vy = (float) v.y * 0.2F + r.range(0, 1), vz = (float) v.z * 0.2F + r.range(-0.6F, 0.6F);
            float life = r.range(0.3F, 0.7F), seed = r.next() * 100;
            VoxelFire.SIM.spawnTongue(p.x, p.y, p.z, vx, vy, vz, life, floor, ramp, seed, day, timeScale);
            if (ParticleStandHooks.ON) FireStreamProbe.tongue(p.x, p.y, p.z, vx, vy, vz, life, floor, ramp, seed, timeScale);
        }
    }

    static void frame(ClientLevel level, float dt, float partial) {
        if (dt <= 0) return;
        if (ParticleStandHooks.ON) {
            FireStreamProbe.begin(dt, VoxelFire.clock);
            if (FireStreamProbe.capture != null) FireStreamProbe.capture.obstacles((a, b) -> PassableClip.clip(level, a, b));
        }
        PACKETS.values().removeIf(p -> p.bullet.isRemoved() || p.bullet.level() != level);
        var mc = Minecraft.getInstance();
        for (var e : SIM.emitters.values()) {
            e.firing = SIM.time - e.lastPacket <= 0.15;
            if (level.getEntity(e.owner) instanceof LivingEntity shooter) e.muzzle = FireStream.muzzleOf(shooter, partial, mc);
            else { e.firing = false; e.remote = false; }
        }
        local(partial);
        long emitted = SIM.emitted, tongues = SIM.tongues;
        SIM.frame(dt, world(level));
        if (ParticleStandHooks.ON) FireStreamProbe.rates(SIM.emitted - emitted, SIM.tongues - tongues);
        for (var d : SIM.drops) {
            Vec3 p = d.position;
            float day = VoxelFire.sky(level, p.x, p.y, p.z) * VoxelFire.daylight;
            // A render snapshot of a persistent particle; the demo holds its fuel's ramp at 0.05 / 0.2.
            VoxelFire.SIM.spawn(p.x, p.y, p.z, 0, 0, 0, 1, p.y - 1, FireStream.RAMP[d.fuel], 0, 0, day, HELD[d.fuel]);
            if (ParticleStandHooks.ON) FireStreamProbe.drop(d);
            if (d.id % 27 == 0) FireLight.candidate(p.x, p.y, p.z, 0.4, FireStream.RAMP[d.fuel]);
        }
        FireStream.shotsLast = SIM.drops.size(); FireStream.spotsLast = 0;
        if (ParticleStandHooks.ON) FireStreamProbe.end();
    }

    static String report() { return "drops " + SIM.drops.size() + " emitters " + SIM.emitters.values().stream().filter(e -> e.firing).count(); }
    static void clear() { SIM.clear(); PACKETS.clear(); standFiring = false; standMuzzle = null; }
}
