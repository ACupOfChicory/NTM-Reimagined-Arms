package acup.gunfeel;

import com.hbm.blocks.multiblock.MultiblockCellBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

// NTM's multiblocks are built of shared cell blocks (multiblock_cell_*): a bullet meeting a cell meets its machine,
// so the bullet rules (material, piercing, marks, hit sound, ricochet) are the machine's
public final class Cells {
    private Cells() {
    }

    // Тип многоблочной машины не зависит от материала и коллизии отдельной её части.
    public static boolean machine(BlockState state) {
        return state.getBlock() instanceof MultiblockCoreBlock || state.getBlock() instanceof MultiblockCellBlock;
    }

    // the core of the machine a cell at pos is part of, null: none known; any other block is its own
    public static @org.jspecify.annotations.Nullable BlockPos core(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof MultiblockCellBlock)) return pos;
        try {
            return level.isClientSide() ? MultiblockSurface.clientCoreOf(level, pos) : MultiblockSurface.coreOfAny(level, pos, state);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // the block whose rules apply at pos: a cell's machine, a copycat's cladding (of the part hit, when that is known), else
    // the block itself (also when no machine is known)
    public static BlockState ruleState(Level level, BlockPos pos, BlockState state) {
        return Cladding.of(level, pos, machineState(level, pos, state), null, null);
    }

    public static BlockState ruleState(Level level, BlockHitResult hit, BlockState state) {
        return Cladding.of(level, hit.getBlockPos(), machineState(level, hit.getBlockPos(), state), hit.getLocation(), hit.getDirection());
    }

    public static BlockState machineState(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof MultiblockCellBlock)) return state;
        try {
            BlockPos core = level.isClientSide() ? MultiblockSurface.clientCoreOf(level, pos) : MultiblockSurface.coreOfAny(level, pos, state);
            if (core != null) {
                BlockState machine = level.getBlockState(core);
                if (!machine.isAir()) return machine;
            }
        } catch (RuntimeException e) {
            // no core known here: the cell's own rules
        }
        return state;
    }
}
