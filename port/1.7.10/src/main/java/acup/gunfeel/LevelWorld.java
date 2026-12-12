package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockPane;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * 1.7.10's world for core (WorldView): a level's blocks by the game's one table, BlockStates; its tick and side, its
 * ray, its shapes and free room.
 *
 * <p>The ray is the mod's own walk over the blocks with 26.2's rules, the shapes the game's: World.rayTraceBlocks gives
 * up after 200 blocks, meets an outline where a collision shape is asked for, and knows no fluid but a source.
 */
final class LevelWorld implements WorldView {
    private static final BlockTable TABLE = new BlockStates();
    private static final int HEIGHT = 256;

    // a place per thread: bullets ask on the server's thread, tracers on the client's
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final List<AxisAlignedBB> boxes = new ArrayList<>();
        double t;
        int face;
    }

    private final World level;
    private @Nullable GameRandom random;

    LevelWorld(World level) {
        this.level = Objects.requireNonNull(level);
    }

    @Override public int state(int x, int y, int z) { return BlockStates.number(level.getBlock(x, y, z), level.getBlockMetadata(x, y, z)); }
    @Override public float destroySpeed(int state, int x, int y, int z) { return BlockStates.block(state).getBlockHardness(level, x, y, z); }
    @Override public long gameTime() { return level.getTotalWorldTime(); }

    @Override
    public GameRandom random() {
        if (random == null) random = GameRandoms.of(level.rand);
        return random;
    }

    @Override public boolean client() { return level.isRemote; }

    // ---- shapes

    /** the block's boxes of a kind at the place, in the level's coordinates, into the scratch list (cleared first) */
    private List<AxisAlignedBB> shapes(Scratch s, Block b, int x, int y, int z, int kind, @Nullable Entity by) {
        List<AxisAlignedBB> out = s.boxes;
        out.clear();
        if (b.getMaterial() == Material.air || kind != COLLIDER && BlockStates.liquid(b)) return out;
        switch (kind) {
            case VISUAL:
                // 26.2's blocks one looks through: glass, panes and bars
                if (b.getMaterial() == Material.glass || b instanceof BlockPane) return out;
                // fall through: else the collision shape
            case COLLIDER:
                b.addCollisionBoxesToList(level, x, y, z, AxisAlignedBB.getBoundingBox(x - 1, y - 1, z - 1, x + 2, y + 2, z + 2), out, by);
                return out;
            case OUTLINE:
                b.setBlockBoundsBasedOnState(level, x, y, z);
                out.add(AxisAlignedBB.getBoundingBox(x + b.getBlockBoundsMinX(), y + b.getBlockBoundsMinY(), z + b.getBlockBoundsMinZ(),
                        x + b.getBlockBoundsMaxX(), y + b.getBlockBoundsMaxY(), z + b.getBlockBoundsMaxZ()));
                return out;
            default:
                throw new IllegalArgumentException("no block shape of kind " + kind);
        }
    }

    @Override
    public int boxes(int x, int y, int z, int kind, @Nullable Body by, double[] out) {
        List<AxisAlignedBB> boxes = shapes(SCRATCH.get(), level.getBlock(x, y, z), x, y, z, kind, EntityBody.entity(by));
        int n = boxes.size();
        if (out.length < n * 6) return -n;
        for (int i = 0; i < n; i++) {
            AxisAlignedBB b = boxes.get(i);
            out[i * 6] = b.minX - x;
            out[i * 6 + 1] = b.minY - y;
            out[i * 6 + 2] = b.minZ - z;
            out[i * 6 + 3] = b.maxX - x;
            out[i * 6 + 4] = b.maxY - y;
            out[i * 6 + 5] = b.maxZ - z;
        }
        return n;
    }

    @Override
    public boolean collisionEmpty(int state, int x, int y, int z) {
        return shapes(SCRATCH.get(), BlockStates.block(state), x, y, z, COLLIDER, null).isEmpty();
    }

    @Override
    public boolean free(@Nullable Body by, double x0, double y0, double z0, double x1, double y1, double z1) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1);
        Entity e = EntityBody.entity(by);
        if (e != null) return level.getCollidingBoundingBoxes(e, box).isEmpty();
        if (!level.func_147461_a(box).isEmpty()) return false;
        for (Object o : level.getEntitiesWithinAABBExcludingEntity(null, box.expand(0.25, 0.25, 0.25))) {
            // the box others bump into: a boat's; none for most
            AxisAlignedBB hard = ((Entity) o).getBoundingBox();
            if (hard != null && hard.intersectsWith(box)) return false;
        }
        return true;
    }

    // ---- the ray (26.2: Level.clip)

    @Override
    public boolean clip(double fx, double fy, double fz, double tx, double ty, double tz, int shape, int fluid, @Nullable Body by, RayHit out) {
        double dx = tx - fx, dy = ty - fy, dz = tz - fz;
        if (dx != 0 || dy != 0 || dz != 0) {
            Entity e = EntityBody.entity(by);
            Scratch s = SCRATCH.get();
            // the walk over the blocks: from a hair before the start to a hair past the end, as the game's
            double ax = fx - dx * 1e-7, ay = fy - dy * 1e-7, az = fz - dz * 1e-7;
            double wx = dx * (1 + 2e-7), wy = dy * (1 + 2e-7), wz = dz * (1 + 2e-7);
            int x = MathHelper.floor_double(ax), y = MathHelper.floor_double(ay), z = MathHelper.floor_double(az);
            int sx = wx > 0 ? 1 : wx < 0 ? -1 : 0, sy = wy > 0 ? 1 : wy < 0 ? -1 : 0, sz = wz > 0 ? 1 : wz < 0 ? -1 : 0;
            double stepX = sx == 0 ? Double.MAX_VALUE : sx / wx, stepY = sy == 0 ? Double.MAX_VALUE : sy / wy, stepZ = sz == 0 ? Double.MAX_VALUE : sz / wz;
            double nx = sx == 0 ? Double.MAX_VALUE : stepX * (sx > 0 ? 1 - (ax - x) : ax - x);
            double ny = sy == 0 ? Double.MAX_VALUE : stepY * (sy > 0 ? 1 - (ay - y) : ay - y);
            double nz = sz == 0 ? Double.MAX_VALUE : stepZ * (sz > 0 ? 1 - (az - z) : az - z);
            while (true) {
                if (cell(s, x, y, z, fx, fy, fz, dx, dy, dz, shape, fluid, e, out)) return true;
                if (nx > 1 && ny > 1 && nz > 1) break;
                if (nx < ny && nx < nz) {
                    x += sx;
                    nx += stepX;
                } else if (ny < nz) {
                    y += sy;
                    ny += stepY;
                } else {
                    z += sz;
                    nz += stepZ;
                }
            }
        }
        out.block = false;
        out.x = tx;
        out.y = ty;
        out.z = tz;
        out.face = nearest(-dx, -dy, -dz);
        out.bx = MathHelper.floor_double(tx);
        out.by = MathHelper.floor_double(ty);
        out.bz = MathHelper.floor_double(tz);
        out.inside = false;
        return false;
    }

    // the ray against what stands in one block's place: its shape and its fluid, the nearer of the two
    private boolean cell(Scratch s, int x, int y, int z, double fx, double fy, double fz, double dx, double dy, double dz, int shape, int fluid,
            @Nullable Entity by, RayHit out) {
        if (y < -1 || y > HEIGHT) return false;
        Block b = level.getBlock(x, y, z);
        if (b.getMaterial() == Material.air) return false;
        double best = Double.MAX_VALUE;
        int face = -1;
        boolean inside = false;
        if (shape == OUTLINE && !BlockStates.liquid(b)) {
            // the block's own: stairs, NTM's machines meet the ray part by part
            MovingObjectPosition hit = b.collisionRayTrace(level, x, y, z, Vec3.createVectorHelper(fx, fy, fz), Vec3.createVectorHelper(fx + dx, fy + dy, fz + dz));
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                best = ((hit.hitVec.xCoord - fx) * dx + (hit.hitVec.yCoord - fy) * dy + (hit.hitVec.zCoord - fz) * dz) / (dx * dx + dy * dy + dz * dz);
                face = hit.sideHit;
            }
        } else if (shape != FALLDAMAGE_RESETTING) {
            for (AxisAlignedBB a : shapes(s, b, x, y, z, shape, by)) {
                if (holds(a, fx + dx * 0.001, fy + dy * 0.001, fz + dz * 0.001)) {
                    inside = true;
                    best = 0.001;
                    face = nearest(-dx, -dy, -dz);
                    break;
                }
                if (slab(s, a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ, fx, fy, fz, dx, dy, dz) && s.t < best) {
                    best = s.t;
                    face = s.face;
                }
            }
        }
        double top = fluid == FLUID_NONE ? 0 : fluidTop(b, x, y, z, fluid);
        if (top > 0) {
            if (best > 0.001 && fx + dx * 0.001 > x && fx + dx * 0.001 < x + 1 && fy + dy * 0.001 > y && fy + dy * 0.001 < y + top && fz + dz * 0.001 > z
                    && fz + dz * 0.001 < z + 1) {
                inside = true;
                best = 0.001;
                face = nearest(-dx, -dy, -dz);
            } else if (slab(s, x, y, z, x + 1, y + top, z + 1, fx, fy, fz, dx, dy, dz) && s.t < best) {
                inside = false;
                best = s.t;
                face = s.face;
            }
        }
        if (face < 0) return false;
        out.block = true;
        out.x = fx + dx * best;
        out.y = fy + dy * best;
        out.z = fz + dz * best;
        out.face = face;
        out.bx = x;
        out.by = y;
        out.bz = z;
        out.inside = inside;
        return true;
    }

    // how high the fluid stands in the block, 0 for none of the kind asked for (26.2: FluidState.getShape)
    private double fluidTop(Block b, int x, int y, int z, int fluid) {
        if (!BlockStates.liquid(b) || fluid == FLUID_WATER && b.getMaterial() != Material.water) return 0;
        int meta = level.getBlockMetadata(x, y, z);
        if (fluid == FLUID_SOURCE_ONLY && meta != 0) return 0;
        // a falling one (8 and up) is as high as a source
        return level.getBlock(x, y + 1, z).getMaterial() == b.getMaterial() ? 1 : (8 - (meta >= 8 ? 0 : meta)) / 9.0;
    }

    private static boolean holds(AxisAlignedBB b, double x, double y, double z) {
        return x >= b.minX && x < b.maxX && y >= b.minY && y < b.maxY && z >= b.minZ && z < b.maxZ;
    }

    // where the ray enters the box from outside, into s (t of the whole way, the face); false when it does not
    private static boolean slab(Scratch s, double x0, double y0, double z0, double x1, double y1, double z1, double fx, double fy, double fz,
            double dx, double dy, double dz) {
        double in = -Double.MAX_VALUE, end = Double.MAX_VALUE;
        int face = -1;
        for (int axis = 0; axis < 3; axis++) {
            double f = axis == 0 ? fx : axis == 1 ? fy : fz, d = axis == 0 ? dx : axis == 1 ? dy : dz;
            double lo = axis == 0 ? x0 : axis == 1 ? y0 : z0, hi = axis == 0 ? x1 : axis == 1 ? y1 : z1;
            if (d == 0) {
                if (f <= lo || f >= hi) return false;
                continue;
            }
            double near = ((d > 0 ? lo : hi) - f) / d, far = ((d > 0 ? hi : lo) - f) / d;
            if (near > in) {
                in = near;
                // DOWN, UP, NORTH, SOUTH, WEST, EAST: the face looking back along the ray
                face = axis == 0 ? d > 0 ? 4 : 5 : axis == 1 ? d > 0 ? 0 : 1 : d > 0 ? 2 : 3;
            }
            end = Math.min(end, far);
        }
        if (face < 0 || in > end || in < 0 || in > 1) return false;
        s.t = in;
        s.face = face;
        return true;
    }

    // the face a way points most at (26.2: Direction.getNearest)
    private static int nearest(double x, double y, double z) {
        double ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z);
        if (ax == 0 && ay == 0 && az == 0) return 2;
        return ay >= ax && ay >= az ? y < 0 ? 0 : 1 : az >= ax ? z < 0 ? 2 : 3 : x < 0 ? 4 : 5;
    }

    // ---- columns and chunks

    @Override
    public int height(int x, int z, int kind) {
        if (kind < 0 || kind > HEIGHT_MOTION_BLOCKING_NO_LEAVES) throw new IllegalArgumentException("no heightmap of kind " + kind);
        Chunk c = level.getChunkFromBlockCoords(x, z);
        for (int y = Math.min(HEIGHT - 1, c.getTopFilledSegment() + 15); y >= 0; y--) {
            Block b = c.getBlock(x & 15, y, z & 15);
            Material m = b.getMaterial();
            if (m == Material.air) continue;
            boolean counts;
            switch (kind) {
                case HEIGHT_WORLD_SURFACE_WG: case HEIGHT_WORLD_SURFACE: counts = true; break;
                case HEIGHT_OCEAN_FLOOR_WG: case HEIGHT_OCEAN_FLOOR: counts = m.blocksMovement(); break;
                default:
                    counts = (m.blocksMovement() || BlockStates.liquid(b))
                            && (kind == HEIGHT_MOTION_BLOCKING || !(b instanceof BlockLeavesBase) && m != Material.leaves);
            }
            if (counts) return y + 1;
        }
        return 0;
    }

    /** The client's provider says yes to every chunk and gives an empty one for those it has not. */
    @Override
    public boolean hasChunk(int cx, int cz) {
        return level.isRemote ? !level.getChunkFromChunkCoords(cx, cz).isEmpty() : level.getChunkProvider().chunkExists(cx, cz);
    }

    @Override public int minY() { return 0; }

    // ---- the table's

    @Override public boolean air(int state) { return TABLE.air(state); }
    @Override public BlockFacts facts(int state) { return TABLE.facts(state); }
    @Override public String key(int state) { return TABLE.key(state); }
    @Override public boolean machineOrPartial(int state) { return TABLE.machineOrPartial(state); }
    @Override public boolean blockEntity(int state) { return TABLE.blockEntity(state); }
    @Override public boolean model(int state) { return TABLE.model(state); }
    @Override public boolean fullCollision(int state) { return TABLE.fullCollision(state); }
    @Override public int fluidKind(int state) { return TABLE.fluidKind(state); }
    @Override public boolean climbable(int state) { return TABLE.climbable(state); }
    @Override public int doorState(int state) { return TABLE.doorState(state); }
}
