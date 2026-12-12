package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.generic.BlockWoodBarrier;
import com.hbm.blocks.generic.BlockWoodStructure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

// NTM's wooden trench blocks as bullets meet them (core's WoodBoxesBase: the keys and the boards as NTM draws them):
// here the block's kind and its neighbours are read, in the reads and order they were.
public final class WoodBoxes {
    private WoodBoxes() {
    }

    // the cells drawn in this block, or null when it is not one of them
    public static long @Nullable [] cells(BlockGetter level, BlockPos pos, BlockState state) {
        int kind;
        int key;
        if (state.getBlock() instanceof BlockWoodBarrier) {
            kind = WoodBoxesBase.BARRIER;
            key = WoodBoxesBase.barrierKey(BlockWoodBarrier.panel(state, Direction.WEST), BlockWoodBarrier.panel(state, Direction.EAST),
                    BlockWoodBarrier.panel(state, Direction.NORTH), BlockWoodBarrier.panel(state, Direction.SOUTH),
                    //? if >=26 {
                    level.getBlockState(pos.above()).isSolidRender());
                    //?} else {
                    /*level.getBlockState(pos.above()).isSolidRender(level, pos.above()));
                    *///?}
        } else if (state.getBlock() instanceof BlockWoodStructure w) {
            switch (w.kind) {
                case ROOF -> {
                    kind = WoodBoxesBase.ROOF;
                    key = WoodBoxesBase.roofKey(same(level, pos, state, Direction.WEST), same(level, pos, state, Direction.EAST));
                }
                case SCAFFOLD -> {
                    kind = WoodBoxesBase.SCAFFOLD;
                    key = WoodBoxesBase.scaffoldKey(same(level, pos, state, Direction.WEST), same(level, pos, state, Direction.EAST),
                            same(level, pos, state, Direction.NORTH), same(level, pos, state, Direction.SOUTH), same(level, pos, state, Direction.UP));
                }
                default -> {
                    kind = WoodBoxesBase.CEILING;
                    key = 0;
                }
            }
        } else {
            return null;
        }
        return WoodBoxesBase.cells(kind, key);
    }

    private static boolean same(BlockGetter level, BlockPos pos, BlockState state, Direction dir) {
        return level.getBlockState(pos.relative(dir)).is(state.getBlock());
    }
}
