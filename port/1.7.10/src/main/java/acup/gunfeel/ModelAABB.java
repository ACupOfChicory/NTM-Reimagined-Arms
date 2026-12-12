package acup.gunfeel;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * An entity's box that a bullet's segment meets where the entity's model is (26.2's ModelAABB): grown (NTM's 0.3) it
 * stays one; with no pose to take the game's box as it is; for a bullet its client decides, where the client saw it hit. Handed to NTM's bullet in place of entity.boundingBox
 * (MixinProjectileModelQuery).
 */
public final class ModelAABB extends AxisAlignedBB {
    private final Entity entity;
    /** a player's bullet whose client decides this tick's hits (ClientHits), or null */
    private final EntityBulletBaseMK4 client;

    public ModelAABB(Entity entity, AxisAlignedBB box) {
        this(entity, box, null);
    }

    public ModelAABB(Entity entity, AxisAlignedBB box, EntityBulletBaseMK4 client) {
        super(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        this.entity = entity;
        this.client = client;
    }

    /** the client's report decides where this box is met: no other test of it (no start inside it, no eyes) */
    public boolean client() {
        return client != null;
    }

    /** whose box this is */
    public Entity entity() {
        return entity;
    }

    @Override
    public AxisAlignedBB expand(double x, double y, double z) {
        return new ModelAABB(entity, super.expand(x, y, z), client);
    }

    @Override
    public MovingObjectPosition calculateIntercept(Vec3 from, Vec3 to) {
        // a player's bullet meets a mob or player where its client saw it do so, and no other (ClientHits)
        if (client != null) return ClientHits.clip(client, entity).map(p -> new MovingObjectPosition(entity, p)).orElse(null);
        Vec3d point = ModelHits.clipModel(entity, from, to);
        if (point == ModelHitsBase.FALLBACK) return super.calculateIntercept(from, to);
        return point == null ? null : new MovingObjectPosition(entity, ModelHits.mc(point));
    }
}
