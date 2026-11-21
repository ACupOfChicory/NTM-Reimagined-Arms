package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// One tick of an NTM bullet in water, on both sides (MixinThrowableHit): core's WaterTickBase (the path through liquid,
// the cut, the fuze on the surface, the damage share, the end of the tick) behind the typed hooks NTM's mixins call.
// The bullet's water state is core's (LiquidBullet, mixed in through WaterBullet); the bullet's entity is read through
// NtmBullets (DamageCap.Reads), points, hits, liquids and effects through WaterShots (WaterBlast.Reads).
public final class WaterTick extends WaterTickBase {
    private WaterTick() {
    }

    // the tick's path: the point to test blocks up to (the stop or the skip, else `to`)
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static Vec3 path(EntityBulletBaseMK4 bullet, Level level, Vec3 from, Vec3 to) {
        return (Vec3) pathOf(bullet, level, from, to);
    }

    // a stopped bullet that sinks rather than goes: one with an impact fuze
    public static boolean sinks(EntityBulletBaseMK4 bullet) {
        return sinksOf(bullet);
    }

    // the level part of a motion, of length 1; null when there is next to none (straight down or up)
    static @Nullable Vec3 flat(Vec3 v) {
        double h = flatLength(v.x, v.z);
        return h < FLAT_MIN ? null : new Vec3(v.x / h, 0, v.z / h);
    }

    // the block NTM's path test found (or a miss): a hit under the liquid's surface is the bottom of shallow water. An
    // impact fuze coming from the air goes off on the surface (waterFuze): the hit NTM gets is the surface's
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static BlockHitResult blocks(EntityBulletBaseMK4 bullet, BlockHitResult hit) {
        return (BlockHitResult) blocksOf(bullet, hit);
    }

    // a hit is this tick's surface fuze (WaterImpact, ExplosiveDamage: no hole on water)
    public static boolean surfaceHit(Entity bullet, HitResult hit) {
        return surfaceHitOf(bullet, hit);
    }

    // NTM's test of a mob's hitbox: not past where water stopped or turned the bullet. `to`'s point is unpacked here
    // (a Vec3's own final fields, nothing else read); a null `to` fails in the base where the old read of it did
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static Vec3 mobsTo(Entity bullet, Vec3 to) {
        double x = 0, y = 0, z = 0;
        if (to != null) {
            x = to.x;
            y = to.y;
            z = to.z;
        }
        return (Vec3) mobsToOf(bullet, x, y, z, to);
    }

    // what is left of the bullet's damage at a point of its path: (f there / f the damage is counted at)²
    public static float k(Entity bullet, @Nullable Vec3 at) {
        return kAt(bullet, at);
    }

    // the end of the tick (after NTM moved the bullet and hit what it hit)
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static void end(EntityBulletBaseMK4 bullet) {
        WaterBullet w = (WaterBullet) bullet;
        // the level way it goes while it flies (its motion is of length 1, NTM's speed is motionMult): kept for its
        // model once it sinks (SunkBullets.headingOf). On the client this also holds when the server stopped it and
        // only its motion came here (0, at most 0.05 down, 0)
        Vec3 d = bullet.getDeltaMovement();
        if (d.x * d.x + d.z * d.z > 0.01) w.gunfeel$sunkHeading(flat(d));
        endOf(bullet);
    }
}
