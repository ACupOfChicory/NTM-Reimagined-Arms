package acup.gunfeel.smoke;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.generic.BlockDoorGeneric;
import com.hbm.tileentity.TileEntityDoorGeneric;

import acup.gunfeel.BlockStates;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Which cells of a cloud are closed to smoke, read from the world (26.2: SmokeMask, the same on the server and a
 * client): a block whose collision fills the cell, a liquid (smoke over water, not in it), a shut door or trapdoor, a
 * glass pane or a wall (26.2's tag {@code ntmgunfeel:blocks_smoke}: thin, but a row of them is a wall), and a cell in a
 * chunk that is not loaded. A cloud reads all its cells when it is born and a twentieth of them again each step after.
 *
 * <p>A vanilla door keeps whether it is open in its lower half, NTM's large doors in the tile entity of their core,
 * which every cell of theirs points to.
 */
public final class SmokeMask extends SmokeMaskBase {
    /** A cloud reads a twentieth of its cells again each step: all of them once a second. */
    public static final int PARTS = SmokeCloudSet.PARTS;
    private static final int HEIGHT = 256;
    /** cells from a large door's edge to its core at most: NTM's own search has no limit, a broken door no core */
    private static final int DOOR_REACH = 64;

    private final World level;

    private SmokeMask(World level, SmokeClouds.Cloud cloud) {
        super(cloud);
        this.level = level;
    }

    /** The cloud's cells by the box it was born with (a box that moved downwind asks with its shift added). */
    public static SmokeMask of(World level, SmokeClouds.Cloud cloud) {
        return new SmokeMask(level, cloud);
    }

    @Override
    protected boolean closedAt(int x, int y, int z) {
        return closed(level, x, y, z);
    }

    /** The height the client has too: leaves count, a canopy keeps the wind off (core's roofed: above the box's top). */
    @Override
    protected int motionTop(int x, int z) {
        return Worlds.of(level).height(x, z, WorldView.HEIGHT_MOTION_BLOCKING);
    }

    public static boolean closed(World level, int x, int y, int z) {
        if (y < 0) return true;
        if (y >= HEIGHT) return false;
        if (!Worlds.of(level).hasChunk(x >> 4, z >> 4)) return true;
        Block b = level.getBlock(x, y, z);
        Material m = b.getMaterial();
        if (m == Material.air) return false;
        // 26.2's tag: glass panes and walls; iron bars are a pane here, but not glass, and let smoke through as on 26.2
        if (m.isLiquid() || b instanceof BlockPane && m == Material.glass || b instanceof BlockWall) return true;
        if (b instanceof BlockDoorGeneric door) return !ntmDoorOpen(level, door, x, y, z);
        int meta = level.getBlockMetadata(x, y, z);
        if (b instanceof BlockDoor) {
            // the upper half never says it is open: the half below does
            if ((meta & 8) != 0) {
                if (level.getBlock(x, y - 1, z) != b) return true;
                meta = level.getBlockMetadata(x, y - 1, z);
            }
            return (meta & 4) == 0;
        }
        WorldView world = Worlds.of(level);
        int state = BlockStates.number(b, meta), door = world.doorState(state);
        if ((door & BlockTable.HATCH) != 0) return (door & BlockTable.OPEN) == 0;
        return world.fullCollision(state);
    }

    // the door's core by NTM's own rule (BlockDummyable.findCoreRec: each cell's metadata points at the next one nearer
    // the core); not through NTM's method, whose list of visited cells is one for the server's thread and the client's
    private static boolean ntmDoorOpen(World level, Block door, int x, int y, int z) {
        for (int i = 0; i < DOOR_REACH; i++) {
            if (level.getBlock(x, y, z) != door) return false;
            int meta = level.getBlockMetadata(x, y, z);
            if (meta >= BlockDummyable.extra) meta -= BlockDummyable.extra;
            ForgeDirection to = ForgeDirection.getOrientation(meta);
            if (to == ForgeDirection.UNKNOWN)
                return level.getTileEntity(x, y, z) instanceof TileEntityDoorGeneric t && t.state != TileEntityDoorGeneric.STATE_CLOSED;
            to = to.getOpposite();
            x += to.offsetX;
            y += to.offsetY;
            z += to.offsetZ;
        }
        return false;
    }
}
