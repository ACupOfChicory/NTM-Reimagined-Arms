package acup.ntmarms;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.jspecify.annotations.Nullable;

import com.hbm.backport.SubLevelSpace;

import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

// The blocks of moving builds (Sable: Aeronautics' ships). Sable keeps them far off in the same level and finds them on a
// line in its own Level.clip alone, which PassableClip's walk does not go through: asked here for the builds without the
// world. Nothing of Sable's is needed to compile or run: without it the answer is none.
final class MovingBuilds {
    private MovingBuilds() {
    }

    // Sable's switch on a ClipContext: the world's own blocks left out
    private static final @Nullable MethodHandle BUILDS_ONLY = buildsOnly();

    private static @Nullable MethodHandle buildsOnly() {
        try {
            return MethodHandles.publicLookup().findVirtual(ClipContext.class, "sable$setIgnoreMainLevel", MethodType.methodType(void.class, boolean.class));
        } catch (NoSuchMethodException | IllegalAccessException e) {
            return null;
        }
    }

    // the first block of a build from `from` to `to`: its point and face in the world, its place in the level; else null
    static @Nullable BlockHitResult clip(Level level, Vec3 from, Vec3 to) {
        // a line begun in a build's own place in the level stays there, as before
        if (BUILDS_ONLY == null || SubLevelSpace.inSubLevel(level, from.x, from.z)) return null;
        ClipContext way = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
        try {
            BUILDS_ONLY.invokeExact(way, true);
        } catch (Throwable e) {
            throw new IllegalStateException("Sable's ClipContext", e);
        }
        BlockHitResult hit = level.clip(way);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        Vec3 at = hit.getLocation();
        Direction face = hit.getDirection();
        Vec3 world = SubLevelSpace.toWorld(level, at.x, at.y, at.z);
        Vec3 out = SubLevelSpace.toWorld(level, at.x + face.getStepX(), at.y + face.getStepY(), at.z + face.getStepZ()).subtract(world);
        return new BlockHitResult(world, Direction.getNearest(out.x, out.y, out.z), hit.getBlockPos(), false);
    }
}
