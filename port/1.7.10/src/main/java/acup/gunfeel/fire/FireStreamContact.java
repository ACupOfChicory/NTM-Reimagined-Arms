package acup.gunfeel.fire;

import acup.gunfeel.BlockHit;
import acup.gunfeel.Vec3d;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;

/** Resolves a swept fuel drop against the block clip and living boxes in front of it. */
final class FireStreamContact {
    record Target(int id, boolean living, AxisAlignedBB box) { }

    static FireStreamDrops.Hit hit(Vec3d from, Vec3d to, int owner, BlockHit block, Iterable<Target> targets) {
        Vec3d end = block.miss() ? to : FireWorld.of(block.hitVec), nearest = null;
        double distance = Double.MAX_VALUE;
        for (Target target : targets) {
            if (!target.living || target.id == owner) continue;
            Vec3d at = contains(target.box, from) ? from : clip(target.box, from, end);
            if (at != null && at.distanceToSqr(from) < distance) {
                nearest = at;
                distance = at.distanceToSqr(from);
            }
        }
        return nearest != null ? new FireStreamDrops.Hit(nearest, FireStreamDrops.LIVING)
                : !block.miss() ? new FireStreamDrops.Hit(end, block.sideHit) : null;
    }

    // (isVecInside leaves the near sides out)
    private static boolean contains(AxisAlignedBB b, Vec3d p) {
        return p.x() >= b.minX && p.x() < b.maxX && p.y() >= b.minY && p.y() < b.maxY && p.z() >= b.minZ && p.z() < b.maxZ;
    }

    private static Vec3d clip(AxisAlignedBB b, Vec3d from, Vec3d to) {
        MovingObjectPosition h = b.calculateIntercept(FireWorld.mc(from), FireWorld.mc(to));
        return h == null ? null : FireWorld.of(h.hitVec);
    }

    private FireStreamContact() {
    }
}
