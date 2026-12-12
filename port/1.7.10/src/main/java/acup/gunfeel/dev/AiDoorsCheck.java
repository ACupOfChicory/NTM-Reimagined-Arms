package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import acup.gunfeel.ai.AiDoors;
import acup.gunfeel.ai.LiveVoxels;
import acup.gunfeel.ai.Voxel;
import net.minecraft.block.Block;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * A mob's hand on doors in a running server (ai.AiDoors, golf's WorldEdit.openDoor): a wooden door, a gate, a wooden
 * hatch and NTM's metal door and steel hatch opened, and read open as voxels after; an iron door left shut, a wall to
 * the voxels; an open door not opened again.
 */
public final class AiDoorsCheck {
    private static final Logger LOG = LogManager.getLogger("AiDoorsCheck");

    private final WorldServer level;
    private final List<String> wrong = new ArrayList<>();
    private final int x0, z0, y = 100;

    private AiDoorsCheck(WorldServer level) {
        this.level = level;
        x0 = (level.getSpawnPoint().posX + 240) & ~15;
        z0 = level.getSpawnPoint().posZ & ~15;
    }

    public static void run(MinecraftServer server) {
        AiDoorsCheck c = new AiDoorsCheck(server.worldServerForDimension(0));
        c.check();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("; ", c.wrong));
    }

    private void check() {
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                level.setBlock(x, y - 1, z, Blocks.stone, 0, 2);
                for (int dy = 0; dy < 4; dy++) level.setBlock(x, y + dy, z, Blocks.air, 0, 2);
            }
        EntityZombie mob = new EntityZombie(level);
        mob.setPosition(x0 + 0.5, y, z0 + 0.5);
        door("wooden door", 1, Blocks.wooden_door, true, mob);
        door("iron door", 3, Blocks.iron_door, false, mob);
        single("gate", 5, Blocks.fence_gate, 0, true, mob);
        // a hatch on the upper half of its cell (meta 8): its own place, a mob comes up under it
        single("wooden hatch", 7, Blocks.trapdoor, 8, true, mob);
        Block ntmDoor = Block.getBlockFromName("hbm:tile.door_metal"), ntmHatch = Block.getBlockFromName("hbm:tile.trapdoor_steel");
        if (ntmDoor == null || ntmHatch == null) wrong.add("NTM's metal door or steel hatch not found");
        else {
            door("NTM's metal door", 9, ntmDoor, true, mob);
            single("NTM's steel hatch", 11, ntmHatch, 8, true, mob);
        }
        // the wooden door again, open now: not opened (a hand once only)
        if (AiDoors.open(level, mob, x0 + 1, y, z0 + 1)) wrong.add("an open door opened again");
    }

    private void door(String what, int dx, Block b, boolean opens, EntityZombie mob) {
        level.setBlock(x0 + dx, y, z0 + 1, b, 0, 2);
        level.setBlock(x0 + dx, y + 1, z0 + 1, b, 8, 2);
        outcome(what, dx, opens, AiDoors.open(level, mob, x0 + dx, y, z0 + 1), (level.getBlockMetadata(x0 + dx, y, z0 + 1) & 4) != 0);
    }

    private void single(String what, int dx, Block b, int meta, boolean opens, EntityZombie mob) {
        level.setBlock(x0 + dx, y, z0 + 1, b, meta, 2);
        outcome(what, dx, opens, AiDoors.open(level, mob, x0 + dx, y, z0 + 1), (level.getBlockMetadata(x0 + dx, y, z0 + 1) & 4) != 0);
    }

    private void outcome(String what, int dx, boolean opens, boolean said, boolean open) {
        int v = new LiveVoxels(level).voxel(x0 + dx, y, z0 + 1);
        // opened: open air to the voxels; one no hand opens (an iron door): a wall, not a door (Voxel.DOOR is a hand's)
        boolean ok = said == opens && open == opens && (opens ? Voxel.open(v) : !Voxel.pass(v));
        String line = what + ": opened " + said + ", open " + open + ", voxel " + acup.gunfeel.ai.BlockClasses.describe(v);
        if (ok) LOG.info(line);
        else wrong.add(line);
    }
}
