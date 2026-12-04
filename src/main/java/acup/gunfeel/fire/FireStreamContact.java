package acup.gunfeel.fire;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Resolves a swept fuel drop against the block clip and living boxes in front of it. */
final class FireStreamContact {
    record Target(int id, boolean living, AABB box) { }

    static FireStreamDrops.Hit hit(Vec3 from, Vec3 to, int owner, BlockHitResult block, Iterable<Target> targets) {
        Vec3 end = block.getType() == HitResult.Type.BLOCK ? block.getLocation() : to;
        Vec3 nearest = null;
        double distance = Double.MAX_VALUE;
        for (Target target : targets) {
            if (!target.living || target.id == owner) continue;
            Vec3 at = target.box.contains(from) ? from : target.box.clip(from, end).orElse(null);
            if (at != null && at.distanceToSqr(from) < distance) { nearest = at; distance = at.distanceToSqr(from); }
        }
        return nearest != null ? new FireStreamDrops.Hit(acup.gunfeel.Vecs.of(nearest), FireStreamDrops.LIVING)
                : block.getType() == HitResult.Type.BLOCK ? new FireStreamDrops.Hit(acup.gunfeel.Vecs.of(end), block.getDirection().get3DDataValue()) : null;
    }
}
