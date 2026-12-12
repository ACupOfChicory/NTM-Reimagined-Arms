package acup.gunfeel;

import java.io.InputStream;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.generic.BlockDoorGeneric;
import com.hbm.blocks.machine.BlockCargoElevator;
import com.hbm.tileentity.TileEntityDoorGeneric;
import com.hbm.tileentity.machine.TileEntityCargoElevator;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * NTM's multiblocks drawn as one big model (26.2: Structures, core's StructureCells): the cells a bullet meets in each of
 * their blocks, kept under the core's state and the block's place from the core. On 1.7.10:
 * <ul>
 * <li>a machine (BlockDummyable) has a shape for each of its core's metas, drawn as it stands:
 * {@code "hbm:machine_press[meta=12]@0,1,0"};</li>
 * <li>a big door is drawn in one frame and turned by its core's meta: {@code "hbm:cargo_door[open=false]@1,2,0"}, the
 * place in the model's frame (the core's meta 15, which RenderDoorGeneric does not turn). Whether it is open only its
 * block entity knows.</li>
 * </ul>
 * A block with no cells known, or a door on the move, keeps NTM's hitbox. NTM's wooden trench blocks are here too.
 */
public final class Structures {
    private Structures() {
    }

    /** a core: its state and, a door's, whether it is open */
    record Core(Placed at, boolean open) {
        Block block() {
            return at.block();
        }

        boolean door() {
            return block() instanceof BlockDoorGeneric;
        }
    }

    private static final StructureCells<World, Core, BlockAt, Vec3, BlockHit, Integer, Block, TileEntity, AxisAlignedBB, String> CELLS =
            new StructureCells<>(new StructureCells.Access<>() {
                // every multiblock of NTM's is taken: 1.7.10 has no list of others
                @Override public InputStream listedFile() { return null; }
                @Override public String identifier(String id) { return null; }
                @Override public Block resolve(String id) { return null; }
                @Override public void listedFailed(Exception failure) { }
                @Override public boolean door(Core core) { return core.door(); }
                @Override public boolean elevator(Core core) { return core.block() instanceof BlockCargoElevator; }
                @Override public TileEntity entity(World level, BlockAt pos) { return level.getTileEntity(pos.x(), pos.y(), pos.z()); }
                @Override public boolean doorEntity(TileEntity entity) { return entity instanceof TileEntityDoorGeneric; }
                @Override public int doorState(TileEntity entity) { return ((TileEntityDoorGeneric) entity).state; }
                @Override public boolean elevatorEntity(TileEntity entity) { return entity instanceof TileEntityCargoElevator; }
                @Override public double extension(TileEntity entity) { return ((TileEntityCargoElevator) entity).extension; }
                @Override public BlockAt core(World level, BlockAt pos, Core at) { return Structures.core(level, pos, at.at); }
                @Override public Core state(World level, BlockAt pos) { return coreAt(level, pos); }
                @Override public int x(BlockAt pos) { return pos.x(); }
                @Override public int y(BlockAt pos) { return pos.y(); }
                @Override public int z(BlockAt pos) { return pos.z(); }
                @Override public Integer toNorth(Core core) { return toModel(core); }
                @Override public BlockAt rotate(int dx, int dy, int dz, Integer r) {
                    int[] t = ModelSurfaceBase.turn(dx, dz, r);
                    return new BlockAt(t[0], dy, t[1]);
                }
                @Override public String northKey(Core core) { return modelKey(core); }
                @Override public int ordinal(Integer r) { return r; }
                @Override public Integer back(Integer r) { return 4 - r & 3; }
                @Override public long[] wood(World level, BlockAt pos, Core at) { return WoodBoxes.cells(level, pos.x(), pos.y(), pos.z(), at.at); }
                @Override public boolean meshAvailable() { return ElevatorMesh.available(); }
                @Override public BlockHit meshHit(BlockAt core, TileEntity elevator, BlockAt pos, Vec3 from, Vec3 to) {
                    return ElevatorMesh.hit(core, ((TileEntityCargoElevator) elevator).extension, pos, from, to);
                }
                @Override public long[] byKey(String key) { return ShapeTable.byKey(key); }
                @Override public boolean pending(String key) { return ShapePack.pending(key); }
                @Override public long[] rotate(long[] model, Integer back) { return ModelSurfaceBase.rotate(model, back); }
                @Override public AxisAlignedBB box(double x0, double y0, double z0, double x1, double y1, double z1) {
                    return AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1);
                }
                @Override public AxisAlignedBB move(AxisAlignedBB box, double x, double y, double z) { return box.getOffsetBoundingBox(x, y, z); }
                @Override public double minX(AxisAlignedBB box) { return box.minX; }
                @Override public double minY(AxisAlignedBB box) { return box.minY; }
                @Override public double minZ(AxisAlignedBB box) { return box.minZ; }
                @Override public double maxX(AxisAlignedBB box) { return box.maxX; }
                @Override public double maxY(AxisAlignedBB box) { return box.maxY; }
                @Override public double maxZ(AxisAlignedBB box) { return box.maxZ; }
                @Override public AxisAlignedBB intersect(AxisAlignedBB a, AxisAlignedBB b) {
                    return AxisAlignedBB.getBoundingBox(Math.max(a.minX, b.minX), Math.max(a.minY, b.minY), Math.max(a.minZ, b.minZ),
                            Math.min(a.maxX, b.maxX), Math.min(a.maxY, b.maxY), Math.min(a.maxZ, b.maxZ));
                }
                @Override public BlockHit clip(List<AxisAlignedBB> boxes, Vec3 from, Vec3 to, BlockAt pos) {
                    // the boxes are the block's own (26.2's AABB.clip adds its place), BlockHit's the level's
                    List<AxisAlignedBB> there = new java.util.ArrayList<>(boxes.size());
                    for (AxisAlignedBB b : boxes) there.add(b.getOffsetBoundingBox(pos.x(), pos.y(), pos.z()));
                    return BlockHit.clip(there, from, to, pos);
                }
            });

    /** the core of the multiblock this block belongs to, or null: no multiblock, or its core is not there */
    static @Nullable BlockAt core(World level, BlockAt pos, Placed at) {
        if (!(at.block() instanceof BlockDummyable b)) return null;
        int[] core;
        try {
            core = b.findCore(level, pos.x(), pos.y(), pos.z());
        } catch (RuntimeException e) {
            return null;
        }
        return core == null ? null : new BlockAt(core[0], core[1], core[2]);
    }

    static Core coreAt(World level, BlockAt core) {
        Placed at = Placed.of(level, core.x(), core.y(), core.z());
        boolean open = at.block() instanceof BlockDoorGeneric && level.getTileEntity(core.x(), core.y(), core.z()) instanceof TileEntityDoorGeneric d
                && d.state == TileEntityDoorGeneric.STATE_OPEN;
        return new Core(at, open);
    }

    /** quarters clockwise from the core as it stands to the frame its shape is kept in: a door's only */
    static int toModel(Core core) {
        if (!core.door()) return 0;
        // RenderDoorGeneric's turn for the core's facing, in quarters of glRotatef(90, 0, 1, 0), counterclockwise from above
        switch (core.at.meta() - BlockDummyable.offset) {
            case 2: return 1;
            case 4: return 2;
            case 3: return 3;
            default: return 0;
        }
    }

    static String modelKey(Core core) {
        return core.door() ? BlockIds.canonical(Block.blockRegistry.getNameForObject(core.block())) + "[open=" + core.open + "]" : core.at.key();
    }

    /** the key of the block at (dx, dy, dz) from the core, as it stands */
    static String key(World level, BlockAt core, int dx, int dy, int dz) {
        return CELLS.key(coreAt(level, core), dx, dy, dz);
    }

    // ---- what MeshShapes takes the cells by (mesh)

    /** the same by a core already looked at: nothing of the world is read (any thread) */
    static String key(Core core, int dx, int dy, int dz) {
        return CELLS.key(core, dx, dy, dz);
    }

    /** a core whose cells are taken from what is drawn: its meta is one of the core's own */
    static boolean taken(Block block, int meta) {
        return block instanceof BlockDummyable && meta >= BlockDummyable.offset + 2;
    }

    /** not a door on its way */
    static boolean atRest(World level, BlockAt pos, Core core) {
        return CELLS.atRest(level, pos, core);
    }

    /** the elevator's column is one block over and over */
    static int layer(Core core, int dy) {
        return CELLS.layer(core, dy);
    }

    /** its cells come from its renderer too (the elevator's do not: its platform moves, ElevatorMesh has it) */
    static boolean rendered(Core core) {
        return !(core.block() instanceof BlockCargoElevator);
    }

    /** the cells (as in the world) of the multiblock's block here, or null (none known, a door on its way) */
    static long @Nullable [] cells(World level, BlockAt pos, Placed at) {
        Block b = at.block();
        return b instanceof BlockDummyable || WoodBoxes.listed(b) ? CELLS.cells(level, pos, new Core(at, false)) : null;
    }

    /** what the bullet meets in this block besides its cells: the elevator's platform (and piston) */
    static @Nullable BlockHit solid(World level, BlockAt pos, Placed at, Vec3 from, Vec3 to) {
        return CELLS.solid(level, pos, new Core(at, false), from, to);
    }

    static void clear() {
        CELLS.clear();
    }
}
