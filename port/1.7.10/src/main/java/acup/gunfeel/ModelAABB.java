package acup.gunfeel;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * An entity's box that a bullet's segment meets where the entity's model is (26.2's ModelAABB): grown (NTM's 0.3) it
 * stays one; with no pose to take the game's box as it is. Handed to NTM's bullet in place of entity.boundingBox
 * (MixinProjectileModelQuery).
 */
public final class ModelAABB extends AxisAlignedBB {
    private final Entity entity;

    public ModelAABB(Entity entity, AxisAlignedBB box) {
        super(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        this.entity = entity;
    }

    /** whose box this is */
    public Entity entity() {
        return entity;
    }

    @Override
    public AxisAlignedBB expand(double x, double y, double z) {
        return new ModelAABB(entity, super.expand(x, y, z));
    }

    @Override
    public MovingObjectPosition calculateIntercept(Vec3 from, Vec3 to) {
        Vec3d point = ModelHits.clipModel(entity, from, to);
        if (point == ModelHitsBase.FALLBACK) return super.calculateIntercept(from, to);
        return point == null ? null : new MovingObjectPosition(entity, ModelHits.mc(point));
    }
}
