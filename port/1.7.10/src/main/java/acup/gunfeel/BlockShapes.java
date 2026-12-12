package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.AxisAlignedBB;

/**
 * A block state's shapes as it stands alone (26.2: getCollisionShape and getShape against EmptyBlockGetter), for the
 * mob AI's voxels (ai.BlockClasses): its collision boxes, and the outline a look meets. Null where the block needs more of
 * a world than one block in the air (StateWorld). Server thread: the outline is the block's own bounds, which it sets
 * for every place it is asked about.
 */
public final class BlockShapes {
    private BlockShapes() {
    }

    /** its collision boxes in its own frame (0..1); null when it needs a real world */
    public static @Nullable List<AxisAlignedBB> collision(int state) {
        return StateWorld.boxes(BlockStates.state(state));
    }

    /** the box of its outline in its own frame (setBlockBoundsBasedOnState); null when it needs a real world */
    public static @Nullable AxisAlignedBB outline(int state) {
        return StateWorld.ask(BlockStates.state(state), null, (w, b) -> {
            b.setBlockBoundsBasedOnState(w, StateWorld.X, StateWorld.Y, StateWorld.Z);
            return AxisAlignedBB.getBoundingBox(b.getBlockBoundsMinX(), b.getBlockBoundsMinY(), b.getBlockBoundsMinZ(), b.getBlockBoundsMaxX(),
                    b.getBlockBoundsMaxY(), b.getBlockBoundsMaxZ());
        });
    }
}
