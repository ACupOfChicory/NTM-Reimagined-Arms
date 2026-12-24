package acup.gunfeel;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** NTM's bullet with the rest of its tick (BulletRest; MixinBulletServer keeps it, MixinBulletRest tells of the block). */
public interface RestingBullet extends BulletRest.Bullet {
    BulletRest gunfeel$rest();

    /** NTM's hit on this block left the bullet alive; its place and motion as the tick took them up */
    void gunfeel$lived(BlockHitResult hit, Vec3 from, Vec3 motion);
}
