package acup.gunfeel;

import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.StateNumbers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 26.2's block table (BlockTable, core): one for the game, every level and both sides. A state's number is ours, by
 * the state object (StateNumbers), not the game's (Block.BLOCK_STATE_REGISTRY, which NeoForge renumbers when a client
 * joins a server: the states stay the same objects); the game's number (BLOCK_STATE_REGISTRY.getId) is read nowhere
 * here. Facts: BlockFactsOf; the key: PassableClip.key; air: BlockState.isAir; machine or partial: BulletRules.machineOrPartial. The table is made the first time a number is asked for, not
 * with the port (Wiring makes its ports before the game's blocks are there).
 */
public final class BlockStates implements BlockTable {
    private static final class Table {
        static final StateNumbers<BlockState> T = new StateNumbers<>(Blocks.AIR.defaultBlockState(), BlockFactsOf::of, PassableClip::key,
                BlockState::isAir, BulletRules::machineOrPartial);

        // the game's block tags applied anew (a /reload; a server's, on joining it): the facts with them. Listened to from
        // the table's making on: no state has facts before it
        static {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.TagsUpdatedEvent.class, e -> forgetFacts());
        }
    }

    /** the state's number in the game's table */
    public static int number(BlockState state) {
        return Table.T.number(state);
    }

    /** the state with that number */
    public static BlockState state(int number) {
        return Table.T.state(number);
    }

    /** the facts of the state with that number (as {@link #facts}, for 26.2's own code) */
    public static BlockFacts factsOf(int number) {
        return Table.T.facts(number);
    }

    /** the game's tags changed (a /reload, a server's on joining it): every state's facts made anew when next asked */
    public static void forgetFacts() {
        Table.T.forgetFacts();
    }

    @Override
    public BlockFacts facts(int state) {
        return Table.T.facts(state);
    }

    @Override
    public String key(int state) {
        return Table.T.key(state);
    }

    @Override
    public boolean air(int state) {
        return Table.T.air(state);
    }

    @Override
    public boolean machineOrPartial(int state) {
        return Table.T.machineOrPartial(state);
    }

    @Override
    public boolean blockEntity(int state) {
        return Reads.blockEntity(state);
    }

    @Override
    public boolean model(int state) {
        return Reads.model(state);
    }

    @Override
    public boolean fullCollision(int state) {
        return Reads.fullCollision(state);
    }

    @Override
    public int fluidKind(int state) {
        return Reads.fluidKind(state);
    }

    @Override
    public boolean climbable(int state) {
        return state(state).is(net.minecraft.tags.BlockTags.CLIMBABLE);
    }

    @Override
    public int doorState(int state) {
        net.minecraft.world.level.block.state.BlockState s = state(state);
        net.minecraft.world.level.block.Block b = s.getBlock();
        if (b instanceof net.minecraft.world.level.block.DoorBlock d)
            return DOOR | (d.type().canOpenByHand() ? BY_HAND : 0) | (s.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) ? OPEN : 0);
        if (b instanceof net.minecraft.world.level.block.FenceGateBlock)
            return GATE | BY_HAND | (s.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN) ? OPEN : 0);
        if (b instanceof net.minecraft.world.level.block.TrapDoorBlock t)
            return HATCH | (((acup.gunfeel.mixin.mc.TrapDoorAccess) t).gunfeel$type().canOpenByHand() ? BY_HAND : 0)
                    | (s.getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN) ? OPEN : 0);
        return 0;
    }

    private static final class Reads {
        static boolean blockEntity(int number) {
            return state(number).hasBlockEntity();
        }

        static boolean model(int number) {
            return state(number).getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL;
        }

        static boolean fullCollision(int number) {
            return net.minecraft.world.level.block.Block.isShapeFullBlock(state(number).getCollisionShape(
                    net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO));
        }

        static int fluidKind(int number) {
            var f = state(number).getFluidState();
            return f.is(net.minecraft.tags.FluidTags.WATER) ? WATER_FLUID : f.isEmpty() ? NO_FLUID : OTHER_FLUID;
        }
    }
}
