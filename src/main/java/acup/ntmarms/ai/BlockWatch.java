package acup.ntmarms.ai;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.fire.FireBlockWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block of a loaded chunk changes: the AI's tactical map marks what it copied of the section stale, its terrain layers
 * the chunk; the fire lying on it goes (FireBlockWatch). Told by the chunk's own setBlockState (MixinAiBlockChange) and by
 * NTM's nukes, which write their craters past it (MixinCarvedBlock). Leaves at once while no mob uses the AI and no fire
 * lies.
 */
public final class BlockWatch {
    private BlockWatch() {
    }

    /** Fire lies somewhere, and {@link #changing} is to be given the block as it was. */
    public static boolean fire() {
        return (FireBlockWatch.server | FireBlockWatch.client) != 0;
    }

    /** {@code was}: not looked at while there is no {@link #fire()} */
    public static void changing(Level level, BlockPos pos, @Nullable BlockState was, BlockState now) {
        long t0 = TacticalMap.costOn ? System.nanoTime() : 0L;
        if (TacticalMap.active && level instanceof ServerLevel server) TacticalMap.blockChanging(server, pos, now);
        if (AiTerrain.active && level instanceof ServerLevel server) AiTerrain.blockChanging(server, pos);
        if (was != null && fire()) FireBlockWatch.changing(level, pos, was, now);
        if (TacticalMap.costOn) {
            TacticalMap.hookNanos += System.nanoTime() - t0;
            TacticalMap.hookCalls++;
        }
    }
}
