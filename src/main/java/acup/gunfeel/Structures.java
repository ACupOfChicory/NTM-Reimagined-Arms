package acup.gunfeel;

import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.blockentity.door.DoorBlockEntity;
import com.hbm.blockentity.machine.CargoElevatorBlockEntity;
import com.hbm.blocks.generic.GenericDoorBlock;
import com.hbm.blocks.machine.CargoElevatorBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// NTM multiblocks drawn as one big model (the cargo door's leaves, the cargo elevator's posts): the cells a bullet
// meets in each of their blocks, made by the client from what it draws (MeshShapes.structures) and kept like block
// shapes, under the core's state (facing turned to north) and the block's place from the core, turned the same way:
// "hbm:cargo_door[facing=north,open=false,skin=0]@1,2,0". One capture serves every facing.
// Every NTM multiblock core (MultiblockCoreBlock with a facing) and whatever "structures" in
// ntmgunfeel-bullet-shapes.properties adds. A block of one with no cells known yet, or a door on the move, keeps NTM's
// hitbox.
public final class Structures {
    private Structures() {
    }

    private static final StructureCells<Level,BlockState,BlockPos,Vec3,BlockHitResult,Rotation,Block,
            net.minecraft.world.level.block.entity.BlockEntity,AABB,Identifier> CELLS = new StructureCells<>(new StructureCells.Access<>() {
        public java.io.InputStream listedFile() { return Structures.class.getResourceAsStream("/ntmgunfeel-bullet-shapes.properties"); }
        public Identifier identifier(String id) { return Identifier.tryParse(id); }
        public Block resolve(Identifier id) { return BuiltInRegistries.BLOCK.getOptional(id).orElse(null); }
        public void listedFailed(Exception failure) { DebugLog.LOGGER.warn("Could not read the bullet structure list", failure); }
        public boolean door(BlockState state) { return Structures.door(state); }
        public boolean elevator(BlockState state) { return state.getBlock() instanceof CargoElevatorBlock; }
        public net.minecraft.world.level.block.entity.BlockEntity entity(Level level, BlockPos pos) { return level.getBlockEntity(pos); }
        public boolean doorEntity(net.minecraft.world.level.block.entity.BlockEntity entity) { return Structures.phase(entity) >= 0; }
        public int doorState(net.minecraft.world.level.block.entity.BlockEntity entity) { return Structures.phase(entity); }
        public boolean elevatorEntity(net.minecraft.world.level.block.entity.BlockEntity entity) { return entity instanceof CargoElevatorBlockEntity; }
        public double extension(net.minecraft.world.level.block.entity.BlockEntity entity) { return NtmApi.extension((CargoElevatorBlockEntity) entity); }
        public BlockPos core(Level level, BlockPos pos, BlockState state) { return Structures.core(level,pos,state); }
        public BlockState state(Level level, BlockPos pos) { return level.getBlockState(pos); }
        public int x(BlockPos pos) { return pos.getX(); }
        public int y(BlockPos pos) { return pos.getY(); }
        public int z(BlockPos pos) { return pos.getZ(); }
        public Rotation toNorth(BlockState state) { return Structures.toNorth(state.getValue(MultiblockCoreBlock.FACING)); }
        public BlockPos rotate(int dx, int dy, int dz, Rotation r) { return new BlockPos(dx,dy,dz).rotate(r); }
        public String northKey(BlockState state) {
            return PassableClip.key(NtmApi.firstSkin(state.setValue(MultiblockCoreBlock.FACING, Direction.NORTH)));
        }
        public int ordinal(Rotation r) { return r.ordinal(); }
        public Rotation back(Rotation r) {
            return switch (r) {
                case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
                case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
                default -> r;
            };
        }
        public long[] wood(Level level, BlockPos pos, BlockState state) { return WoodBoxes.cells(level,pos,state); }
        public boolean meshAvailable() { return ElevatorMesh.available(); }
        public BlockHitResult meshHit(BlockPos core, net.minecraft.world.level.block.entity.BlockEntity elevator, BlockPos pos, Vec3 from, Vec3 to) {
            return ElevatorMesh.hit(core,NtmApi.extension((CargoElevatorBlockEntity) elevator),pos,from,to);
        }
        public long[] byKey(String key) { return PassableClip.byKey(key); }
        public boolean pending(String key) { return ShapePack.pending(key); }
        public long[] rotate(long[] north, Rotation back) { return ModelSurface.rotate(north,back); }
        public AABB box(double x0, double y0, double z0, double x1, double y1, double z1) { return new AABB(x0,y0,z0,x1,y1,z1); }
        public AABB move(AABB box, double x, double y, double z) { return box.move(x,y,z); }
        public double minX(AABB box) { return box.minX; }
        public double minY(AABB box) { return box.minY; }
        public double minZ(AABB box) { return box.minZ; }
        public double maxX(AABB box) { return box.maxX; }
        public double maxY(AABB box) { return box.maxY; }
        public double maxZ(AABB box) { return box.maxZ; }
        public AABB intersect(AABB box, AABB other) { return box.intersect(other); }
        public BlockHitResult clip(List<AABB> boxes, Vec3 from, Vec3 to, BlockPos pos) { return AABB.clip(boxes,from,to,pos); }
    });



    public static synchronized Set<Block> listed() {
        return CELLS.listed();
    }

    // a core whose cells are read from what is drawn: any NTM multiblock core with a facing, or a listed block
    public static boolean taken(BlockState coreState) {
        return coreState.hasProperty(MultiblockCoreBlock.FACING)
                && (coreState.getBlock() instanceof MultiblockCoreBlock || listed().contains(coreState.getBlock()));
    }

    // the core of the multiblock this block belongs to, if its cells are read from what is drawn, or null
    public static @Nullable BlockPos core(Level level, BlockPos pos, BlockState state) {
        if (!MultiblockSurface.isSurface(state)) return null;
        BlockPos core;
        try {
            core = MultiblockSurface.coreOfAny(level, pos, state);
        } catch (Throwable t) {
            return null;
        }
        if (core == null) return null;
        BlockState coreState = level.getBlockState(core);
        return taken(coreState) ? core : null;
    }

    // On 26.2 the blast door has an open state of its own, set while its leaf still stands in the way: a door on the
    // move like the others. 1.21.1's has one state for both.
    private static boolean door(BlockState state) {
        //? if >=26 {
        if (state.getBlock() instanceof com.hbm.blocks.machine.BlastDoorBlock) return true;
        //?}
        return state.getBlock() instanceof GenericDoorBlock;
    }

    // NtmApi.phase of the door this block entity is, or -1
    static int phase(net.minecraft.world.level.block.entity.@Nullable BlockEntity entity) {
        //? if >=26 {
        if (entity instanceof com.hbm.blockentity.door.BlastDoorBlockEntity blast) return NtmApi.phase(blast);
        //?}
        return entity instanceof DoorBlockEntity door ? NtmApi.phase(door) : -1;
    }

    // its model stands still: a door shut or open, not on its way (its cells are then NTM's)
    public static boolean atRest(Level level, BlockPos core, BlockState coreState) {
        return CELLS.atRest(level, core, coreState);
    }

    // the elevator's sections above its base are all alike: one layer stands for them
    public static int layer(BlockState coreState, int dy) {
        return CELLS.layer(coreState, dy);
    }

    // the renderer's model counts (a door's leaves); not the elevator's: its platform moves, NTM's box stays for it
    public static boolean rendered(BlockState coreState) {
        return !(coreState.getBlock() instanceof CargoElevatorBlock);
    }

    // turns the core's facing to north
    public static Rotation toNorth(Direction facing) {
        return switch (facing) {
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.CLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    // the key of the block at (dx, dy, dz) from the core (in the world)
    public static String key(BlockState coreState, int dx, int dy, int dz) {
        return CELLS.key(coreState, dx, dy, dz);
    }

    // a cell (x, z) of a block turned by r, as BlockPos.rotate turns the block: {x, z}
    public static int[] turn(int x, int z, Rotation r) {
        return ModelSurfaceBase.turn(x, z, quarter(r));
    }

    static int quarter(Rotation r) {
        return switch (r) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 2;
            case COUNTERCLOCKWISE_90 -> 3;
        };
    }

    // the cells (as in the world) of the listed multiblock's block here, or null (none known, a door on its way)
    public static long @Nullable [] cells(Level level, BlockPos pos, BlockState state) {
        return CELLS.cells(level, pos, state);
    }


    static void clear() {
        CELLS.clear();
    }

    // /gunfeel holedebug: the elevator's platform as this side has it
    static String debug(Level level, BlockPos pos, BlockState state) {
        BlockPos core = core(level, pos, state);
        if (core == null || !(level.getBlockEntity(core) instanceof CargoElevatorBlockEntity elevator)) return "";
        return " elevator core=" + core.toShortString() + " extension=" + NtmApi.extension(elevator) + " height=" + NtmApi.height(elevator)
                + " platform y=" + (core.getY() + 0.75 + NtmApi.extension(elevator)) + ".." + (core.getY() + 1.0 + NtmApi.extension(elevator));
    }

    // what the bullet meets in this block besides its cells: the elevator's platform (and piston)
    public static @Nullable BlockHitResult solid(Level level, BlockPos pos, BlockState state, Vec3 from, Vec3 to) {
        return CELLS.solid(level, pos, state, from, to);
    }
}
