package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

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

    /** the stands: core's doors against the former code's (AiCheck), else null */
    static @Nullable AiN06bAlike alike;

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
        AiN06bAlike a = alike;
        if (a != null) a.beforeAhead(level, mob);
        AiDoorsBase.ahead(level, EntityBody.of(mob));
        if (a != null) a.afterAhead(mob);
    }

    /** the shut door or gate a hand opens here: opened by the mob; whether there was one */
    static boolean open(ServerLevel level, Mob mob, BlockPos at) {
        AiN06bAlike a = alike;
        boolean old = a != null && a.beforeOpen(level, mob, at);
        boolean answer = AiDoorsBase.open(level, EntityBody.of(mob), at.getX(), at.getY(), at.getZ());
        if (a != null) a.afterOpen(mob, at, old, answer);
        return answer;
    }

    /** the stands' check of N06b: the write core asked the version for (BulletServer.Reads.openDoor) */
    public static void written(int x, int y, int z, int kind) {
        AiN06bAlike a = alike;
        if (a != null) a.written(x, y, z, kind);
    }
}
