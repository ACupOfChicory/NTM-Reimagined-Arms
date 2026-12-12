package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.generic.BlockBarrier;
import com.hbm.blocks.generic.BlockWoodStructure;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;

/**
 * NTM's wooden trench blocks as bullets meet them (core's WoodBoxesBase: the keys and the boards as NTM draws them): the
 * block's kind and its neighbours, by the same tests as NTM 1.7.10's renderers (renderWorldBlock, a client's method).
 */
public final class WoodBoxes {
    private WoodBoxes() {
    }

    static boolean listed(Block b) {
        return b instanceof BlockBarrier || b instanceof BlockWoodStructure;
    }

    /** the cells drawn in this block, or null when it is not one of them */
    public static long @Nullable [] cells(IBlockAccess level, int x, int y, int z, Placed at) {
        Block b = at.block();
        int meta = at.meta();
        if (b instanceof BlockBarrier) {
            // a side with a solid neighbour, or the one its meta faces away from
            return WoodBoxesBase.cells(WoodBoxesBase.BARRIER, WoodBoxesBase.barrierKey(solid(level, x - 1, y, z) || meta == 5,
                    solid(level, x + 1, y, z) || meta == 4, solid(level, x, y, z - 1) || meta == 3, solid(level, x, y, z + 1) || meta == 2,
                    solid(level, x, y + 1, z)));
        }
        if (!(b instanceof BlockWoodStructure)) return null;
        switch (Math.abs(meta % 3)) {
            case 0:
                return WoodBoxesBase.cells(WoodBoxesBase.ROOF, WoodBoxesBase.roofKey(same(level, at, x - 1, y, z), same(level, at, x + 1, y, z)));
            case 1:
                return WoodBoxesBase.cells(WoodBoxesBase.SCAFFOLD, WoodBoxesBase.scaffoldKey(same(level, at, x - 1, y, z), same(level, at, x + 1, y, z),
                        same(level, at, x, y, z - 1), same(level, at, x, y, z + 1), same(level, at, x, y + 1, z)));
            default:
                return WoodBoxesBase.cells(WoodBoxesBase.CEILING, 0);
        }
    }

    private static boolean solid(IBlockAccess level, int x, int y, int z) {
        Block b = level.getBlock(x, y, z);
        return b.isOpaqueCube() || b.isNormalCube();
    }

    private static boolean same(IBlockAccess level, Placed at, int x, int y, int z) {
        return level.getBlock(x, y, z) == at.block() && level.getBlockMetadata(x, y, z) == at.meta();
    }
}
