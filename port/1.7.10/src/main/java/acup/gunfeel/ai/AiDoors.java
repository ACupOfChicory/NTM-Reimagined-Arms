package acup.gunfeel.ai;

import acup.gunfeel.BlockStates;
import acup.gunfeel.EntityBody;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLiving;
import net.minecraft.world.WorldServer;

/**
 * Doors, gates and hatches a mob opens on its way: core's {@link AiDoorsBase} over BlockStates.doorState and
 * golf's WorldEdit.openDoor (vanilla's and NTM's doors, gates, hatches). A door's OPEN is in its lower half only on
 * 1.7.10: a path's cells are its feet's, the lower half's.
 */
public final class AiDoors {
    /** the server setting: AI mobs open doors and gates on their way */
    public static final String KEY = AiDoorsBase.KEY;
    /** within this of a shut door on its path, blocks, it opens it */
    static final double REACH = AiDoorsBase.REACH;
    /** its hand goes to the door and back in this many ticks (AiPose.DOOR) */
    static final int HAND_TICKS = AiDoorsBase.HAND_TICKS;

    private AiDoors() {
    }

    /** every server tick (AiBots.tick) */
    static void tick() {
        AiDoorsBase.tick();
    }

    /** a door or a gate a hand opens, shut or open */
    public static boolean byHand(Block block, int meta) {
        return AiDoorsBase.byHand(AiBlockKindsBase.BLOCKS.doorState(BlockStates.number(block, meta)));
    }

    /** the shut door or gate a hand opens here: opened by the mob; whether there was one (public for the dev checks) */
    public static boolean open(WorldServer level, EntityLiving mob, int x, int y, int z) {
        return AiDoorsBase.open(level, EntityBody.of(mob), x, y, z);
    }
}
