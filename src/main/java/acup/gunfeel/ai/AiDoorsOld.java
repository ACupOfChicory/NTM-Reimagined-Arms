package acup.gunfeel.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Doors on an AI mob's way. A shut door, gate or trapdoor (a hatch) that a hand opens (wooden doors, fence gates,
 * wooden trapdoors and NTM's steel one; not iron doors, not NTM's doors) is a cell of the map like any other (CellBuilder; the voxel still hides and stops as the shut door
 * does), a path goes through it (PathSearch), and the mob opens it as it comes up to it ({@link #ahead}). It is left
 * open.
 */
final class AiDoorsOld { // alike: the former AiDoors run dry for the stands' check (N06b): no write, a journal of what it would open
    // alike: KEY and on are the working AiDoorsBase's
    /** within this of a shut door on its path, blocks, it opens it */
    static final double REACH = 2.0;
    /** its hand goes to the door and back in this many ticks (AiPose.DOOR) */
    static final int HAND_TICKS = 10;
    // alike: opened is the working AiDoorsBase's

    private AiDoorsOld() {
    }

    // alike: no tick (the working one sets PathSearch.doors)

    /** a door or a gate a hand opens, shut or open */
    public static boolean byHand(BlockState state) {
        return state.getBlock() instanceof DoorBlock d && d.type().canOpenByHand() || state.getBlock() instanceof FenceGateBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock t && ((acup.gunfeel.mixin.mc.TrapDoorAccess) t).gunfeel$type().canOpenByHand();
    }

    /** a shut door in the next steps of its path, near enough: opened */
    static void ahead(ServerLevel level, Mob mob) {
        if (!PathSearch.doors) { AiN06bAlike.hit(AiN06bAlike.Branch.OFF); return; } // alike: hit
        Path p = mob.getNavigation().getPath();
        if (p == null) { AiN06bAlike.hit(AiN06bAlike.Branch.NO_PATH); return; } // alike: hit (the former one line: null || done)
        if (p.isDone()) { AiN06bAlike.hit(AiN06bAlike.Branch.DONE); return; } // alike: hit
        int from = p.getNextNodeIndex();
        for (int i = from; i < Math.min(p.getNodeCount(), from + 2); i++) {
            BlockPos at = p.getNodePos(i);
            // the way goes down: a hatch shut under its feet (it stands on it) is lifted (the next point under the
            // hatch may be further than REACH: a shaft's top rung)
            // (straight down: the next point in its own column, a ladder or open air under the hatch)
            if (at.getY() < mob.getBlockY() && at.getX() == mob.getBlockX() && at.getZ() == mob.getBlockZ()) {
                BlockPos under = BlockPos.containing(mob.getX(), mob.getY() - 0.1, mob.getZ());
                if (level.getBlockState(under).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock && shaftUnder(level, under)) { AiN06bAlike.hit(AiN06bAlike.Branch.DOWN_HATCH); open(level, mob, under); } // alike: hit
            }
            // the way goes up out of a shaft: a hatch shut over its head is lifted
            if (at.getY() > mob.getBlockY() && mob.onClimbable())
                for (int up = 1; up <= 2; up++) {
                    BlockPos over = mob.blockPosition().above(up);
                    if (level.getBlockState(over).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock) { AiN06bAlike.hit(AiN06bAlike.Branch.UP_HATCH); open(level, mob, over); } // alike: hit
                }
            if (at.distToCenterSqr(mob.getX(), mob.getY() + 0.5, mob.getZ()) > REACH * REACH) { AiN06bAlike.hit(AiN06bAlike.Branch.FAR); continue; } // alike: hit
            AiN06bAlike.hit(AiN06bAlike.Branch.IN_REACH); // alike: hit
            open(level, mob, at);
            // a hatch over the top rung of a ladder: at the head of the cell (climbing up to it, or going down into it)
            BlockPos over = at.above();
            if (level.getBlockState(over).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock && shaftUnder(level, over)) { AiN06bAlike.hit(AiN06bAlike.Branch.OVER_HATCH); open(level, mob, over); } // alike: hit
        }
    }

    /** under a hatch a shaft goes down: a ladder (or vines) or open air, not a floor it is a lid on for show */
    private static boolean shaftUnder(ServerLevel level, BlockPos hatch) {
        BlockState below = level.getBlockState(hatch.below());
        return below.is(net.minecraft.tags.BlockTags.CLIMBABLE) || below.getCollisionShape(level, hatch.below()).isEmpty();
    }

    /** the shut door or gate a hand opens here: opened by the mob; whether there was one */
    static boolean open(ServerLevel level, Mob mob, BlockPos at) {
        if (!PathSearch.doors) { AiN06bAlike.hit(AiN06bAlike.Branch.OFF); return false; } // alike: hit
        BlockState state = level.getBlockState(at);
        if (!byHand(state)) { AiN06bAlike.hit(AiN06bAlike.Branch.NOT_BY_HAND); return false; } // alike: hit
        // alike: dry, a door this call already opened reads as open (the working call's write would have opened it)
        if (AiN06bAlike.dryOpened(at)) { AiN06bAlike.hit(AiN06bAlike.Branch.ALREADY_OPEN); return false; } // alike
        if (state.getBlock() instanceof DoorBlock d) {
            if (state.getValue(DoorBlock.OPEN)) { AiN06bAlike.hit(AiN06bAlike.Branch.ALREADY_OPEN); return false; } // alike: hit
            AiN06bAlike.hit(AiN06bAlike.Branch.DOOR); // alike: hit
            AiN06bAlike.dry(at, acup.gunfeel.host.BlockTable.DOOR); // alike: dry, for d.setOpen(mob, level, state, at, true)
        } else if (state.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock t) {
            // a hatch: lifted as a hand lifts it
            if (state.getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN)) { AiN06bAlike.hit(AiN06bAlike.Branch.ALREADY_OPEN); return false; } // alike: hit
            AiN06bAlike.hit(AiN06bAlike.Branch.HATCH); // alike: hit
            AiN06bAlike.dry(at, acup.gunfeel.host.BlockTable.HATCH); // alike: dry, for setBlock 2, the sound, BLOCK_OPEN
        } else {
            if (state.getValue(FenceGateBlock.OPEN)) { AiN06bAlike.hit(AiN06bAlike.Branch.ALREADY_OPEN); return false; } // alike: hit
            AiN06bAlike.hit(AiN06bAlike.Branch.GATE); // alike: hit
            AiN06bAlike.dry(at, acup.gunfeel.host.BlockTable.GATE); // alike: dry, for setBlock 10, levelEvent 1008, BLOCK_OPEN
        }
        // alike: opened++ and the gesture are the working call's
        return true;
    }
}
