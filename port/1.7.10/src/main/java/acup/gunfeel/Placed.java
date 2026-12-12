package acup.gunfeel;

import java.util.Map;
import java.util.TreeMap;

import com.hbm.blocks.generic.BlockModDoor;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A block where it stands, as far as its drawn shape goes: its state's number and what 26.2 has in the block state but
 * 1.7.10 works out from around it ({@code around}): the neighbours a fence, a pane or a wall joins, both halves of a
 * door, whether NTM's big door is open. 0 for a block drawn alike wherever it stands.
 */
public record Placed(int number, int around) {
    static final Placed AIR = new Placed(BlockStates.number(Blocks.air, 0), 0);

    private static final int EAST = 1, NORTH = 2, SOUTH = 4, WEST = 8, POST = 16;

    static Placed of(IBlockAccess level, int x, int y, int z) {
        Block b = level.getBlock(x, y, z);
        if (b.getMaterial() == Material.air) return AIR;
        return new Placed(BlockStates.number(b, level.getBlockMetadata(x, y, z)), around(level, b, x, y, z));
    }

    private static int around(IBlockAccess level, Block b, int x, int y, int z) {
        if (b instanceof BlockPane p)
            return joins(p.canPaneConnectTo(level, x + 1, y, z, ForgeDirection.EAST), p.canPaneConnectTo(level, x, y, z - 1, ForgeDirection.NORTH),
                    p.canPaneConnectTo(level, x, y, z + 1, ForgeDirection.SOUTH), p.canPaneConnectTo(level, x - 1, y, z, ForgeDirection.WEST));
        if (b instanceof BlockFence f)
            return joins(f.canConnectFenceTo(level, x + 1, y, z), f.canConnectFenceTo(level, x, y, z - 1), f.canConnectFenceTo(level, x, y, z + 1),
                    f.canConnectFenceTo(level, x - 1, y, z));
        if (b instanceof BlockWall w) {
            int j = joins(w.canConnectWallTo(level, x + 1, y, z), w.canConnectWallTo(level, x, y, z - 1), w.canConnectWallTo(level, x, y, z + 1),
                    w.canConnectWallTo(level, x - 1, y, z));
            // RenderBlocks.renderBlockWall: no post on a straight wall with air above it
            return (j == (EAST | WEST) || j == (NORTH | SOUTH)) && level.isAirBlock(x, y + 1, z) ? j : j | POST;
        }
        // the lower half's side and open, the upper's hinge (16), 8 for the upper half
        if (b instanceof BlockDoor d) return d.func_150012_g(level, x, y, z);
        if (b instanceof BlockModDoor d) return d.func_150012_g(level, x, y, z);
        return 0;
    }

    private static int joins(boolean east, boolean north, boolean south, boolean west) {
        return (east ? EAST : 0) | (north ? NORTH : 0) | (south ? SOUTH : 0) | (west ? WEST : 0);
    }

    public Block block() {
        return BlockStates.block(number);
    }

    public int meta() {
        return BlockStates.meta(number);
    }

    boolean air() {
        return number == AIR.number;
    }

    /** its properties under 26.2's names (a fence's, a gate's and a wall's: FenceFamilies), and "meta", "door" of 1.7.10's own */
    Map<String, String> properties() {
        Map<String, String> p = new TreeMap<>();
        Block b = block();
        if (b instanceof BlockDoor || b instanceof BlockModDoor) {
            p.put("door", Integer.toString(around));
            return p;
        }
        if (meta() != 0) p.put("meta", Integer.toString(meta()));
        if (b instanceof BlockPane || b instanceof BlockFence || b instanceof BlockWall) {
            boolean wall = b instanceof BlockWall;
            side(p, "east", EAST, wall);
            side(p, "north", NORTH, wall);
            side(p, "south", SOUTH, wall);
            side(p, "west", WEST, wall);
            if (wall) p.put("up", Boolean.toString((around & POST) != 0));
        } else if (b instanceof BlockFenceGate) {
            // its meta: the way its placer looked, as 26.2's facing; 4 open
            p.put("facing", new String[] {"south", "west", "north", "east"}[meta() & 3]);
            p.put("open", Boolean.toString((meta() & 4) != 0));
        }
        return p;
    }

    private void side(Map<String, String> p, String name, int bit, boolean wall) {
        boolean on = (around & bit) != 0;
        // 1.7.10's wall has one height of side: 26.2's low
        p.put(name, wall ? on ? "low" : "none" : Boolean.toString(on));
    }

    /** its key in the table of shapes (ShapeTable): "minecraft:iron_bars[east=true,north=false,south=false,west=true]" */
    public String key() {
        StringBuilder b = new StringBuilder(BlockIds.canonical(Block.blockRegistry.getNameForObject(block())));
        char sep = '[';
        for (Map.Entry<String, String> e : properties().entrySet()) {
            b.append(sep).append(e.getKey()).append('=').append(e.getValue());
            sep = ',';
        }
        return sep == ',' ? b.append(']').toString() : b.toString();
    }
}
