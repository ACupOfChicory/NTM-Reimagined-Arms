package acup.gunfeel.ai;

import acup.gunfeel.BlockStates;
import acup.gunfeel.EntityBody;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Doors on an AI mob's way: core's {@link AiDoorsBase}. Here the 26.2 code's calls with the game's level, mob and
 * position.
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
    public static boolean byHand(BlockState state) {
        return AiDoorsBase.byHand(AiBlockKindsBase.BLOCKS.doorState(BlockStates.number(state)));
    }

    /** a shut door in the next steps of its path, near enough: opened */
    static void ahead(ServerLevel level, Mob mob) {
        AiDoorsBase.ahead(level, EntityBody.of(mob));
    }

    /** the shut door or gate a hand opens here: opened by the mob; whether there was one */
    static boolean open(ServerLevel level, Mob mob, BlockPos at) {
        return AiDoorsBase.open(level, EntityBody.of(mob), at.getX(), at.getY(), at.getZ());
    }
}
