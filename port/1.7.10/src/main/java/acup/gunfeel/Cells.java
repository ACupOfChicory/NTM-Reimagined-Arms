package acup.gunfeel;

import com.hbm.blocks.BlockDummyable;

import net.minecraft.block.Block;

/**
 * NTM's multiblocks (26.2: Cells). On 1.7.10 every block of a machine is the machine's own block (BlockDummyable), not a
 * shared cell: its rules are already the machine's.
 */
public final class Cells {
    private Cells() {
    }

    public static boolean machine(Block b) {
        return b instanceof BlockDummyable;
    }

    static boolean machine(int state) {
        return machine(BlockStates.block(state));
    }
}
