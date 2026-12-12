package acup.gunfeel;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * The model hitboxes' pose for the burning fuel stuck on a body (fire/StickyFuel): what 26.2's ModelHits gives it in
 * public (worldBoxes, clip), here read from the 1.7.10 ModelHits' core in this package.
 */
public final class FireModelHits {
    private FireModelHits() {
    }

    /** The parts of the body's pose in the world; empty when no pose is known. */
    public static List<ModelBox> worldBoxes(Entity target) {
        synchronized (ModelHits.class) {
            return ModelHits.BASE.worldBoxes(target);
        }
    }

    /** Where the way from one point to the other enters the body's model; its box's, when no pose; null when neither. */
    public static Vec3 clip(Entity target, Vec3 from, Vec3 to, AxisAlignedBB fallback) {
        Vec3d point;
        synchronized (ModelHits.class) {
            point = ModelHits.BASE.clip(target, new Vec3d(from.xCoord, from.yCoord, from.zCoord), new Vec3d(to.xCoord, to.yCoord, to.zCoord));
        }
        if (point == ModelHitsBase.FALLBACK) {
            if (fallback.isVecInside(from)) return from;
            MovingObjectPosition m = fallback.calculateIntercept(from, to);
            return m == null ? null : m.hitVec;
        }
        return point == null ? null : Vec3.createVectorHelper(point.x(), point.y(), point.z());
    }
}
