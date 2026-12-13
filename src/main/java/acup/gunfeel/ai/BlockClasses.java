package acup.gunfeel.ai;

import acup.gunfeel.BlockStates;
import acup.gunfeel.BulletRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
//? if >=26 {
import net.minecraft.world.level.block.DryVegetationBlock;
//?} else {
/*import net.minecraft.world.level.block.DeadBushBlock;
*///?}
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block state's {@link Voxel} byte, worked out once per state on the server thread: movement from its collision
 * box, sight from whether it hides what is behind it, protection from the material the bullets meet in it
 * ({@link BulletRules#material}). Starts over when the bullet rules are read again.
 */
public final class BlockClasses {
    private BlockClasses() {
    }

    private static final BlockClassesBase<BlockState> CORE = new BlockClassesBase<>(new Staff());

    /** server thread only */
    public static byte of(BlockState state) { return CORE.of(state); }
    /** the byte (as unsigned) with the marks a live look reads: {@link LiveVoxels}; server thread only */
    public static int live(BlockState state) { return CORE.live(state); }

    /**
     * Leaves, and grass, ferns and bushes (short and tall, dry ones too, a dead bush) and the tall flowers: a look goes
     * some way through them (Senses)
     */
    static int veil(BlockState state) { return CORE.veil(state); }
    static final double COVERS = BlockClassesBase.COVERS, THICK = BlockClassesBase.THICK,
            CLIMB_PLATE = BlockClassesBase.CLIMB_PLATE;
    static byte classify(BlockState state) { return CORE.classify(state); }

    private static final class Staff implements BlockClassesBase.Staff<BlockState> {
        private java.util.List<AABB> boxes;
        public int generation() { return BulletRules.generation(); }
        public int number(BlockState state) { return BlockStates.number(state); }
        public Object fluid(BlockState state) { return state.getFluidState(); }
        public boolean fluidEmpty(Object fluid) { return ((FluidState) fluid).isEmpty(); }
        public boolean water(Object fluid) { return ((FluidState) fluid).is(FluidTags.WATER); }
        public boolean finite(BlockState state) { return finiteFluid(state.getBlock().getClass()); }
        public boolean door(BlockState state) {
            return state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.TRAPDOORS)
                    || state.getBlock().getClass().getSimpleName().contains("Door");
        }
        public boolean climb(BlockState state) { return state.is(BlockTags.CLIMBABLE); }
        public Object collision(BlockState state) { return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }
        public boolean empty(Object shape) { return ((VoxelShape) shape).isEmpty(); }
        public double top(Object shape) { return ((VoxelShape) shape).max(Direction.Axis.Y); }
        public Object look(BlockState state) { return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }
        public int boxes(Object shape) { boxes = ((VoxelShape) shape).toAabbs(); return boxes.size(); }
        public void box(int index, double[] into) {
            AABB b = boxes.get(index);
            into[0] = b.minX; into[1] = b.minY; into[2] = b.minZ;
            into[3] = b.maxX; into[4] = b.maxY; into[5] = b.maxZ;
        }
        public boolean hasOpen(BlockState state) { return state.hasProperty(BlockStateProperties.OPEN); }
        public boolean open(BlockState state) { return state.getValue(BlockStateProperties.OPEN); }
        public boolean through(BlockState state) { return BulletRules.through(state); }
        public acup.gunfeel.Materials.Material material(BlockState state) { return BulletRules.material(state).material(); }
        public boolean canOcclude(BlockState state) { return state.canOcclude(); }
        public boolean leaves(BlockState state) { return state.is(BlockTags.LEAVES); }
        public boolean grass(BlockState state) {
            Block b = state.getBlock();
            //? if >=26 {
            return b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof BushBlock || b instanceof DryVegetationBlock;
            //?} else {
            /*// (BushBlock is every plant's parent there, crops and flowers too; 26.2's is the bush alone)
            return b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof DeadBushBlock;
            *///?}
        }
        public boolean byHand(BlockState state) { return AiDoors.byHand(state); }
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
