package acup.gunfeel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** NTM's bullet with the rest of its tick (BulletRest) and the creatures it went through: MixinBulletServer keeps them, MixinBulletRest tells of a hit. */
public interface RestingBullet extends BulletRest.Bullet {
    BulletRest gunfeel$rest();

    /** NTM's hit on this block left the bullet alive; its place and motion as the tick took them up */
    void gunfeel$lived(BlockHitResult hit, Vec3 from, Vec3 motion);

    /** its way meets this creature: false, one it has gone through already (HitOnce) */
    boolean gunfeel$meets(Entity target);
}
