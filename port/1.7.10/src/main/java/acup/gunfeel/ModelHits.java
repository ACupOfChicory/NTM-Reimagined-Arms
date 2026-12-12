package acup.gunfeel;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// STUB (the fire's part) of the hitboxes' ModelHits, its signatures: no pose of any model is known, so a body is its box.
// The real one takes this file's place when the branches are merged.
public final class ModelHits {
    private ModelHits() {
    }

    /** the parts of the model as it stands in the world; empty: not known */
    public static List<ModelBox> worldBoxes(Entity target) {
        return List.of();
    }

    /** {@code original} and those whose model reaches into {@code area} */
    public static List<Entity> candidates(World level, Entity except, List<Entity> original, AxisAlignedBB area, Predicate<Entity> filter) {
        return original;
    }

    /** where the segment meets the target's model, or {@code fallback} when its pose is not known */
    public static Optional<Vec3> clip(Entity target, Vec3 from, Vec3 to, AxisAlignedBB fallback) {
        MovingObjectPosition hit = fallback.calculateIntercept(from, to);
        return hit == null ? Optional.empty() : Optional.of(hit.hitVec);
    }
}
