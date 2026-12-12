package acup.gunfeel;

import java.util.concurrent.ConcurrentHashMap;

import com.hbm.blocks.generic.BlockModDoor;
import com.hbm.blocks.generic.BlockNTMTrapdoor;

import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.StateNumbers;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraftforge.fluids.IFluidBlock;

/**
 * 1.7.10's block table (BlockTable, core). 1.7.10 has no block states: a state here is a block with its metadata
 * ({@link State}). Its number is the mod's own (StateNumbers), by the Block object, never the game's id, which Forge
 * renumbers when a client joins a server. What the game answers only for a place (shapes, hardness, ladders) is asked
 * of the block alone in an empty world (StateWorld), as 26.2 asks with no level.
 */
public final class BlockStates implements BlockTable {
    /** a block with its metadata (0-15; more where a mod widens it) */
    public record State(Block block, int meta) {
    }

    private static final class Table {
        static final StateNumbers<State> T = new StateNumbers<>(new State(Blocks.air, 0), BlockFactsOf::of, BlockStates::key,
                s -> s.block.getMaterial() == Material.air, s -> T().facts(T().number(s)).machineOrPartial());

        // the lambdas above run only once the table is there; javac wants the name behind a method
        private static StateNumbers<State> T() {
            return T;
        }

        /** a block's numbers + 1 by metadata 0-15, 0 not numbered yet: no State made for a block already met */
        static final ConcurrentHashMap<Block, int[]> BY_BLOCK = new ConcurrentHashMap<>();
    }

    /** the number of the block with that metadata */
    public static int number(Block block, int meta) {
        if (meta < 0 || meta > 15) return Table.T.number(new State(block, meta));
        int[] of = Table.BY_BLOCK.get(block);
        if (of == null) {
            int[] made = new int[16];
            int[] there = Table.BY_BLOCK.putIfAbsent(block, made);
            of = there == null ? made : there;
        }
        int n = of[meta];
        // two threads may both ask the table: it gives them the same number
        if (n == 0) of[meta] = n = Table.T.number(new State(block, meta)) + 1;
        return n - 1;
    }

    /** the state with that number */
    public static State state(int number) {
        return Table.T.state(number);
    }

    public static Block block(int number) {
        return Table.T.state(number).block;
    }

    public static int meta(int number) {
        return Table.T.state(number).meta;
    }

    /** the facts of the state with that number (as {@link #facts}, for the port's own code) */
    public static BlockFacts factsOf(int number) {
        return Table.T.facts(number);
    }

    /** its shape cannot be told of the block alone: its facts call it a full block (the dev checks) */
    public static boolean needsWorld(int number) {
        return StateWorld.boxes(state(number)) == null;
    }

    /** every state's facts made anew when next asked (the Ore Dictionary changed after a state was met) */
    public static void forgetFacts() {
        Table.T.forgetFacts();
    }

    // "hbm:steel_wall[meta=3]": 1.7.10's only property; none for 0
    static String key(State s) {
        return BlockIds.state(Block.blockRegistry.getNameForObject(s.block), s.meta);
    }

    @Override public BlockFacts facts(int state) { return Table.T.facts(state); }
    @Override public String key(int state) { return Table.T.key(state); }
    @Override public boolean air(int state) { return Table.T.air(state); }
    @Override public boolean machineOrPartial(int state) { return Table.T.machineOrPartial(state); }
    @Override public boolean blockEntity(int state) { return Table.T.facts(state).blockEntity(); }
    @Override public boolean model(int state) { return Table.T.facts(state).modelShape(); }
    @Override public boolean fullCollision(int state) { return Table.T.facts(state).fullCollision(); }

    /** a liquid of any mod: vanilla's own class or Forge's */
    static boolean liquid(Block b) {
        return b instanceof BlockLiquid || b instanceof IFluidBlock || b.getMaterial().isLiquid();
    }

    @Override
    public int fluidKind(int state) {
        Block b = block(state);
        return !liquid(b) ? NO_FLUID : b.getMaterial() == Material.water ? WATER_FLUID : OTHER_FLUID;
    }

    @Override
    public boolean climbable(int state) {
        return StateWorld.climbable(state(state));
    }

    /**
     * 1.7.10 keeps a door's OPEN in its lower half only: the upper half's state never says {@link #OPEN}. NTM's doors
     * (BlockModDoor, no BlockDoor but of its metadata) and its trapdoor open by hand, iron or not.
     */
    @Override
    public int doorState(int state) {
        State s = state(state);
        boolean wood = s.block.getMaterial() == Material.wood, open = (s.meta & 4) != 0;
        if (s.block instanceof BlockDoor) return DOOR | (wood ? BY_HAND : 0) | (open && (s.meta & 8) == 0 ? OPEN : 0);
        if (s.block instanceof BlockModDoor) return DOOR | BY_HAND | (open && (s.meta & 8) == 0 ? OPEN : 0);
        if (s.block instanceof BlockFenceGate) return GATE | BY_HAND | (open ? OPEN : 0);
        if (s.block instanceof BlockTrapDoor) return HATCH | (wood || s.block instanceof BlockNTMTrapdoor ? BY_HAND : 0) | (open ? OPEN : 0);
        return 0;
    }
}
