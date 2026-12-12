package acup.gunfeel.ai;

import java.util.List;

import acup.gunfeel.BlockShapes;
import acup.gunfeel.BlockStates;
import acup.gunfeel.BulletRules;
import acup.gunfeel.host.BlockTable;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDeadBush;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;

/**
 * A block state's {@link Voxel} byte, worked out once per state on the server thread: movement from its collision
 * box, sight from whether it hides what is behind it, protection from the material the bullets meet in it
 * ({@link BulletRules#material}). Starts over when the bullet rules are read again.
 *
 * <p>1.7.10: a state is a block and its meta ({@link BlockStates}, by number). A door keeps OPEN in its lower half only;
 * the AI reads an upper half over an open lower one as meta 12 ({@link #UPPER_OPEN}), which the game never writes there,
 * so an open doorway is seen through at head height as on 26.2. A state whose shapes need a real world is
 * {@link Voxel#UNKNOWN}: a wall.
 */
public final class BlockClasses {
    private BlockClasses() {
    }

    /** an upper door half whose lower half is open, as the AI reads it (8: upper, 4: open) */
    public static final int UPPER_OPEN = 12;

    /** an upper door half's meta as the AI reads it: {@link #UPPER_OPEN} over an open lower half (4: its OPEN bit) */
    static int doorMeta(int meta, int lowerMeta) {
        return (meta & 8) != 0 && (lowerMeta & 4) != 0 ? UPPER_OPEN : meta;
    }

    private static final BlockClassesBase<BlockStates.State> CORE = new BlockClassesBase<>(new Staff());

    /** server thread only */
    public static byte of(int state) { return CORE.of(BlockStates.state(state)); }
    /** the byte (as unsigned) with the marks a live look reads: {@link LiveVoxels}; server thread only */
    public static int live(int state) { return CORE.live(BlockStates.state(state)); }

    /**
     * Leaves, and grass, ferns and bushes (short and tall, a dead bush) and the tall flowers: a look goes some way
     * through them (Senses)
     */
    static int veil(int state) { return CORE.veil(BlockStates.state(state)); }
    static final double COVERS = BlockClassesBase.COVERS, THICK = BlockClassesBase.THICK,
            CLIMB_PLATE = BlockClassesBase.CLIMB_PLATE;
    static byte classify(int state) { return CORE.classify(BlockStates.state(state)); }

    private static final class Staff implements BlockClassesBase.Staff<BlockStates.State> {
        private List<AxisAlignedBB> boxes;
        private static BlockTable blocks() { return AiBlockKindsBase.BLOCKS; }
        private static int n(BlockStates.State s) { return BlockStates.number(s.block(), s.meta()); }
        public int generation() { return BulletRules.generation(); }
        public int number(BlockStates.State s) { return n(s); }
        public Object fluid(BlockStates.State s) { return blocks().fluidKind(n(s)); }
        public boolean fluidEmpty(Object fluid) { return (Integer) fluid == BlockTable.NO_FLUID; }
        public boolean water(Object fluid) { return (Integer) fluid == BlockTable.WATER_FLUID; }
        public boolean finite(BlockStates.State s) { return finiteFluid(s.block().getClass()); }
        public boolean door(BlockStates.State s) {
            return blocks().doorState(n(s)) != 0 || s.block().getClass().getSimpleName().contains("Door");
        }
        public boolean climb(BlockStates.State s) { return blocks().climbable(n(s)); }
        // needs a real world: core makes it UNKNOWN
        public Object collision(BlockStates.State s) {
            List<AxisAlignedBB> b = BlockShapes.collision(n(s));
            if (b == null) throw new IllegalStateException(s + " has no collision of its own");
            return b;
        }
        @SuppressWarnings("unchecked")
        public boolean empty(Object shape) { return ((List<AxisAlignedBB>) shape).isEmpty(); }
        @SuppressWarnings("unchecked")
        public double top(Object shape) {
            double top = 0;
            for (AxisAlignedBB b : (List<AxisAlignedBB>) shape) top = Math.max(top, b.maxY);
            return top;
        }
        public Object look(BlockStates.State s) {
            AxisAlignedBB b = BlockShapes.outline(n(s));
            if (b == null) throw new IllegalStateException(s + " has no outline of its own");
            return java.util.Collections.singletonList(b);
        }
        @SuppressWarnings("unchecked")
        public int boxes(Object shape) { boxes = (List<AxisAlignedBB>) shape; return boxes.size(); }
        public void box(int index, double[] into) {
            AxisAlignedBB b = boxes.get(index);
            into[0] = b.minX; into[1] = b.minY; into[2] = b.minZ;
            into[3] = b.maxX; into[4] = b.maxY; into[5] = b.maxZ;
        }
        public boolean hasOpen(BlockStates.State s) {
            return (blocks().doorState(n(s)) & (BlockTable.DOOR | BlockTable.GATE | BlockTable.HATCH)) != 0;
        }
        public boolean open(BlockStates.State s) {
            return (blocks().doorState(n(s)) & BlockTable.OPEN) != 0 || s.block() instanceof BlockDoor && s.meta() == UPPER_OPEN;
        }
        public boolean through(BlockStates.State s) { return BulletRules.through(n(s)); }
        public acup.gunfeel.Materials.Material material(BlockStates.State s) { return BulletRules.material(n(s)).material(); }
        public boolean canOcclude(BlockStates.State s) { return s.block().isOpaqueCube(); }
        public boolean leaves(BlockStates.State s) { return s.block() instanceof BlockLeavesBase || s.block().getMaterial() == Material.leaves; }
        // not BlockBush: on 1.7.10 that is flowers, crops, saplings and mushrooms too
        public boolean grass(BlockStates.State s) {
            Block b = s.block();
            return b instanceof BlockTallGrass || b instanceof BlockDoublePlant || b instanceof BlockDeadBush;
        }
        public boolean byHand(BlockStates.State s) { return AiDoorsBase.byHand(blocks().doorState(n(s))); }
    }

    /**
     * NTM's finite fluids (corium) are blocks with no fluid of the game's in them: known by the class they come of,
     * by name (the mod's list of what it needs of NTM, NtmApiTest, stays as it is)
     */
    static boolean finiteFluid(Class<?> c) {
        return BlockClassesBase.finiteFluid(c, Block.class);
    }

    /** for the tests and /armsai: the name of a voxel byte */
    public static String describe(int v) {
        return BlockClassesBase.describe(v);
    }
}
