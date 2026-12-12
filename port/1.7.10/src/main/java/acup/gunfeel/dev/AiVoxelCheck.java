package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import acup.gunfeel.ai.BlockClasses;
import acup.gunfeel.ai.LiveVoxels;
import acup.gunfeel.ai.Voxel;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * The world as the AI's voxels in a running server (ai.BlockClasses, LiveVoxels; 1.7.10-ai-body.md section 4): stone,
 * air, glass, a ladder, water, leaves, tall grass; a wooden door shut and open, its upper half seen through only when
 * its lower one is open, the upper half at a section's floor too (its lower one in the section under it).
 */
public final class AiVoxelCheck {
    private static final Logger LOG = LogManager.getLogger("AiVoxelCheck");

    private final WorldServer level;
    private final List<String> wrong = new ArrayList<>();
    private final int x0, z0, y0 = 100;

    private AiVoxelCheck(WorldServer level) {
        this.level = level;
        x0 = (level.getSpawnPoint().posX + 200) & ~15;
        z0 = level.getSpawnPoint().posZ & ~15;
    }

    public static void run(MinecraftServer server) {
        AiVoxelCheck c = new AiVoxelCheck(server.worldServerForDimension(0));
        c.check();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("; ", c.wrong));
    }

    private void put(int x, int y, int z, Block b, int meta) {
        level.setBlock(x, y, z, b, meta, 2);
    }

    private int at(LiveVoxels v, int dx, int y, int dz) {
        return v.voxel(x0 + dx, y, z0 + dz);
    }

    private void expect(String what, boolean ok, int v) {
        if (!ok) wrong.add(what + ": " + BlockClasses.describe(v));
        else LOG.info("{}: {}", what, BlockClasses.describe(v));
    }

    private void check() {
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++)
                for (int y = y0 - 20; y < y0 + 10; y++) put(x, y, z, Blocks.air, 0);
        put(x0 + 1, y0, z0 + 1, Blocks.stone, 0);
        put(x0 + 2, y0, z0 + 1, Blocks.glass, 0);
        put(x0 + 3, y0, z0 + 1, Blocks.water, 0);
        put(x0 + 4, y0, z0 + 1, Blocks.leaves, 0);
        put(x0 + 5, y0, z0 + 1, Blocks.tallgrass, 1);
        put(x0 + 6, y0, z0 + 2, Blocks.stone, 0);
        put(x0 + 6, y0, z0 + 1, Blocks.ladder, 2);
        // a door shut at 8, one open at 10 (lower meta 4: open), one open across a section's floor at 12 (y 95 | 96)
        put(x0 + 8, y0, z0 + 1, Blocks.wooden_door, 0);
        put(x0 + 8, y0 + 1, z0 + 1, Blocks.wooden_door, 8);
        put(x0 + 10, y0, z0 + 1, Blocks.wooden_door, 4);
        put(x0 + 10, y0 + 1, z0 + 1, Blocks.wooden_door, 8);
        put(x0 + 12, 95, z0 + 1, Blocks.wooden_door, 4);
        put(x0 + 12, 96, z0 + 1, Blocks.wooden_door, 8);
        LiveVoxels v = new LiveVoxels(level);
        int stone = at(v, 1, y0, 1), air = at(v, 1, y0 + 1, 1), glass = at(v, 2, y0, 1), water = at(v, 3, y0, 1), leaves = at(v, 4, y0, 1),
                grass = at(v, 5, y0, 1), ladder = at(v, 6, y0, 1);
        expect("stone", Voxel.move(stone) == Voxel.SOLID && Voxel.sight(stone), stone);
        expect("air", air == Voxel.AIR, air);
        expect("glass", Voxel.move(glass) == Voxel.SOLID && !Voxel.sight(glass), glass);
        expect("water", (water & Voxel.WATER) != 0, water);
        expect("leaves", (leaves & Voxel.LEAVES) != 0, leaves);
        expect("tall grass", (grass & Voxel.GRASS) != 0 && Voxel.pass(grass), grass);
        expect("ladder", (ladder & Voxel.CLIMB) != 0, ladder);
        int shutLow = at(v, 8, y0, 1), shutHigh = at(v, 8, y0 + 1, 1), openLow = at(v, 10, y0, 1), openHigh = at(v, 10, y0 + 1, 1),
                floorHigh = at(v, 12, 96, 1);
        // a door (3/16 thick) covers too little of a side to hide or stop a bullet (core's BlockClassesBase, as 26.2):
        // its halves told apart by shut or open only, the upper read as its lower one
        expect("shut door", Voxel.shutDoor(shutLow), shutLow);
        expect("shut door's upper half", shutHigh == shutLow, shutHigh);
        expect("open door", (openLow & Voxel.DOOR) != 0 && Voxel.open(openLow), openLow);
        expect("open door's upper half", openHigh == openLow, openHigh);
        expect("open door's upper half over a section's floor", floorHigh == openHigh, floorHigh);
        // a chunk not loaded: a wall
        int far = new LiveVoxels(level).voxel(x0 + 16 * 400, y0, z0);
        expect("a chunk not loaded", far == Voxel.UNKNOWN, far);
    }
}
