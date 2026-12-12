package acup.gunfeel;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.generic.BlockMetalFence;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBreakable;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * A bullet's path through blocks, the same on the server (hits) and the client (tracers, holes): 26.2's PassableClip on
 * 1.7.10's types, the decisions core's (BulletClip, BulletShapes). The game's ray (World.func_147447_a) has no say in it:
 * it gives up after 200 blocks and cannot be told to leave a block out.
 *
 * <p>A block is met by its model's cells where the table has them (ShapeTable, by {@link Placed#key}), a fence, a gate or
 * a wall by its family's, NTM's multiblocks by {@link Structures}, any other by its collision boxes. 26.2's pixel masks
 * are not here: such a block's cells are in the table like any model's. Nor its tag bullet_passable: the bullet rules'
 * "path ... through" does the same.
 */
public final class PassableClip {
    private PassableClip() {
    }

    /** /gunfeel holedebug: the steps through blocks, to the log */
    public static volatile boolean debug;

    private static final Object[] SIDES = {0, 1, 2, 3, 4, 5};

    /** one look along a path: core asks for its ends by it */
    private record Look(Vec3 from, Vec3 to, Set<BlockAt> skip) {
    }

    private static final BulletClip<World, Placed, BlockAt, Vec3, BlockHit, List<AxisAlignedBB>> CLIP = new BulletClip<>(new BulletClip.Access<>() {
        @Override public Vec3 location(BlockHit h) { return h.hitVec; }
        @Override public BlockAt pos(BlockHit h) { return h.pos; }
        @Override public int face(BlockHit h) { return h.sideHit; }
        @Override public boolean inside(BlockHit h) { return h.inside; }
        @Override public boolean miss(BlockHit h) { return h.miss(); }
        @Override public boolean glass(BlockHit h) { return h instanceof ModelSurface.GlassHit; }
        @Override public int x(BlockAt p) { return p.x(); }
        @Override public int y(BlockAt p) { return p.y(); }
        @Override public int z(BlockAt p) { return p.z(); }
        @Override public double vx(Vec3 v) { return v.xCoord; }
        @Override public double vy(Vec3 v) { return v.yCoord; }
        @Override public double vz(Vec3 v) { return v.zCoord; }
        @Override public Vec3 subtract(Vec3 a, Vec3 b) { return Vec3.createVectorHelper(a.xCoord - b.xCoord, a.yCoord - b.yCoord, a.zCoord - b.zCoord); }
        @Override public Vec3 addScaled(Vec3 at, Vec3 dir, double s) {
            return Vec3.createVectorHelper(at.xCoord + dir.xCoord * s, at.yCoord + dir.yCoord * s, at.zCoord + dir.zCoord * s);
        }
        @Override public double distanceSqr(Vec3 a, Vec3 b) { return a.squareDistanceTo(b); }
        @Override public BlockAt relative(BlockAt p, int side) { return p.relative(side); }
        @Override public BlockAt immutable(BlockAt p) { return p; }
        @Override public BlockHit hit(double x, double y, double z, int side, BlockAt p) { return hit(Vec3.createVectorHelper(x, y, z), side, p); }
        @Override public Vec3 makePoint(double x, double y, double z) { return Vec3.createVectorHelper(x, y, z); }
        @Override public BlockHit hit(Vec3 at, int side, BlockAt p) { return new BlockHit(at, side, p, false); }
        @Override public BlockHit miss(Vec3 to, double dx, double dy, double dz) { return BlockHit.miss(to, dx, dy, dz); }
        @Override public BlockHit walk(World level, Vec3 from, Vec3 to, Set<BlockAt> skip) { return PassableClip.walk(level, new Look(from, to, skip)); }
        @Override public Placed state(World level, BlockAt p) { return Placed.of(level, p.x(), p.y(), p.z()); }
        @Override public long[] shape(Placed at) { return PassableClip.shape(at); }
        @Override public long[] cells(World level, BlockAt pos, Placed at) { return Structures.cells(level, pos, at); }
        @Override public boolean present(long[] bits) { return ModelSurfaceBase.present(bits); }
        @Override public BlockHit model(long[] bits, BlockAt pos, Vec3 from, Vec3 to, boolean exit, boolean cells, int hidden) {
            return exit ? ModelSurface.hit(bits, pos, from, to, true, false, 0) : ModelSurface.hit(bits, pos, from, to, false, cells, cells ? 0 : hidden);
        }
        @Override public BlockHit solid(World level, BlockAt pos, Placed at, Vec3 from, Vec3 to) { return Structures.solid(level, pos, at, from, to); }
        @Override public long[][] mask(Placed at) { return null; }
        @Override public boolean fullCube(Placed at) { return BlockStates.factsOf(at.number()).fullCollision(); }
        @Override public boolean shown(Placed at, Placed neighbour, int side) { return PassableClip.shown(at.block(), neighbour.block()); }
        @Override public Object[] faces() { return SIDES; }
        @Override public int ordinal(Object side) { return (Integer) side; }
        @Override public void step(World level, int i, BlockHit hit, Placed at) {
            if (debug) GunFeel.LOGGER.info("[holedebug]   {} step {}: {} {} shape={} cells={}", side(level), i, hit, at.key(), shape(at) != null,
                    Structures.cells(level, hit.pos, at) != null);
        }
        @Override public void modelStep(World level, BlockHit in, BlockHit solid) {
            if (debug) GunFeel.LOGGER.info("[holedebug]     {} model cells: {}, solid part: {}", side(level), in == null ? "none" : in.hitVec,
                    solid == null ? "none" : solid.hitVec);
        }
        @Override public void gap(World level, Placed at, BlockHit hit, long[] cells, long[] vox) {
            if (WorldLog.on(level) && TestLog.shot() >= 0)
                WorldLog.at(level, "gap", "block", BlockStates.state(at.number()), "pos", hit.pos, "at", hit.hitVec,
                        "how", cells != null ? "cells" : vox != null ? ShapeCells.shell(vox) ? "shell" : "model" : "open");
        }
        @Override public boolean anyThrough() { return BulletRules.anyThrough(); }
        @Override public BlockAt cursor() { return null; }
        @Override public BlockAt set(BlockAt pos, int x, int y, int z) { return new BlockAt(x, y, z); }
        @Override public boolean air(Placed at) { return at.air(); }
        @Override public ThroughWalk.Visit<BlockAt> throughVisit(World level, Vec3 from, Vec3 end, Consumer<BlockHit> passed) {
            return (pos, x, y, z) -> CLIP.throughAt(level, from, end, passed, pos, x, y, z);
        }
        @Override public List<AxisAlignedBB> collision(World level, BlockAt p, Placed at) { return PassableClip.collision(level, p, at.block()); }
        @Override public List<AxisAlignedBB> outline(World level, BlockAt p, Placed at) { return PassableClip.outline(level, p, at.block()); }
        @Override public boolean empty(List<AxisAlignedBB> shape) { return shape.isEmpty(); }
        // in the level's coordinates as the others are: the one shape that has no place (exit's last resort)
        @Override public List<AxisAlignedBB> blockShape() { return WHOLE; }
        @Override public BlockHit shapeClip(List<AxisAlignedBB> shape, Vec3 from, Vec3 to, BlockAt p) {
            return BlockHit.clip(shape == WHOLE ? whole(p) : shape, from, to, p);
        }
        @Override public boolean passable(Placed at) { return false; }
        @Override public boolean through(Placed at) { return BulletRules.through(at.number()); }
        @Override public boolean isLevel(World level) { return true; }
        @Override public double glassPath() { return MachineGlass.PATH; }
        @Override public BlockHit interaction(World level, Object context, Placed at, BlockAt pos, Vec3 from, Vec3 to) {
            // as NTM asks the game's ray: not what cannot be hit (liquids, fire)
            if (!at.block().canCollideCheck(at.meta(), false)) return null;
            int shape = CLIP.blockShape(at, level, pos, ((Look) context).skip);
            return shape < 0 ? null : BlockHit.clip(shape > 0 ? whole(pos) : PassableClip.collision(level, pos, at.block()), from, to, pos);
        }
        @Override public Vec3 contextFrom(Object context) { return ((Look) context).from; }
        @Override public Vec3 contextTo(Object context) { return ((Look) context).to; }
    });

    private static final List<AxisAlignedBB> WHOLE = List.of(AxisAlignedBB.getBoundingBox(0, 0, 0, 1, 1, 1));

    private static String side(World level) {
        return level.isRemote ? "client" : "server";
    }

    // ---- the way

    /** the first block that stops a bullet going from {@code from} to {@code to}, else a miss */
    public static BlockHit clip(World level, Vec3 from, Vec3 to) {
        BlockHit r = CLIP.clip0(level, from, to);
        if (debug && (!r.miss() || !level.isRemote)) GunFeel.LOGGER.info("[holedebug] {} clip {} -> {}: {}", side(level), from, to, r);
        return r;
    }

    /**
     * as {@link #clip(World, Vec3, Vec3)}, and every block the bullet always flies through (bullet rules "through") that
     * it crossed before it stopped, entered from outside: one hit each
     */
    public static BlockHit clip(World level, Vec3 from, Vec3 to, Consumer<BlockHit> passed) {
        return CLIP.passed(level, from, to, clip(level, from, to), passed);
    }

    /**
     * a bullet that pierces the block it hit: where it comes out of the block's shape, going along {@code dir} (unit), as
     * a hit on that far face from outside; null when its shape gives no way out
     */
    public static @Nullable BlockHit exit(World level, BlockHit in, Vec3 dir) {
        return CLIP.exit(level, in, dir);
    }

    /** a hit paid for once per block: not a machine's window, behind which the rest of the machine stands in the same block */
    public static boolean paidOnce(BlockHit hit) {
        return !(hit instanceof ModelSurface.GlassHit);
    }

    /**
     * a bullet with this much damage goes into the block at {@code in} and would come out at {@code out}: the damage left,
     * else -1 (it stops in it). The sum is core's (Pierce.left)
     */
    public static float pierced(World level, BlockHit in, BlockHit out, float damage, @Nullable BulletConfig round, Materials.Penetration penetration) {
        BlockAt p = in.pos;
        return Pierce.left(Worlds.of(level), p.x(), p.y(), p.z(), damage, RoundSpecs.fill(round), in instanceof ModelSurface.GlassHit,
                in.hitVec.distanceTo(out.hitVec), penetration, RULES);
    }

    // 1.7.10's machines are blocks of their own: the rules of the block are the machine's (Cells)
    private static final Pierce.Block RULES = new Pierce.Block() {
        @Override public Materials.Verdict material(int state) { return BulletRules.material(state); }
        @Override public boolean machine(int state) { return Cells.machine(state); }
        @Override public BulletRuleText.@Nullable Break breakRule(int state) { return BulletRules.breakRule(state); }
    };

    private static BlockHit walk(World level, Look look) {
        Vec3 from = look.from, to = look.to;
        return BulletClip.walk(from.xCoord, from.yCoord, from.zCoord, to.xCoord, to.yCoord, to.zCoord, look, (l, x, y, z) -> {
            // most of a way: no block to ask anything of
            if (y < 0 || y > 255 || level.getBlock(x, y, z) == net.minecraft.init.Blocks.air) return null;
            return CLIP.blockHit(level, l, new BlockAt(x, y, z));
        }, l -> BlockHit.miss(l.to, l.from.xCoord - l.to.xCoord, l.from.yCoord - l.to.yCoord, l.from.zCoord - l.to.zCoord));
    }

    // ---- shapes in the level

    private static List<AxisAlignedBB> whole(BlockAt p) {
        return List.of(AxisAlignedBB.getBoundingBox(p.x(), p.y(), p.z(), p.x() + 1, p.y() + 1, p.z() + 1));
    }

    static List<AxisAlignedBB> collision(World level, BlockAt p, Block b) {
        List<AxisAlignedBB> out = new ArrayList<>(4);
        try {
            b.addCollisionBoxesToList(level, p.x(), p.y(), p.z(),
                    AxisAlignedBB.getBoundingBox(p.x() - 1, p.y() - 1, p.z() - 1, p.x() + 2, p.y() + 2, p.z() + 2), out, null);
        } catch (RuntimeException e) {
            // a block that asks who runs into it: whole
            return whole(p);
        }
        return out;
    }

    private static List<AxisAlignedBB> outline(World level, BlockAt p, Block b) {
        try {
            b.setBlockBoundsBasedOnState(level, p.x(), p.y(), p.z());
        } catch (RuntimeException e) {
            return whole(p);
        }
        if (!(b.getBlockBoundsMaxX() > b.getBlockBoundsMinX() && b.getBlockBoundsMaxY() > b.getBlockBoundsMinY()
                && b.getBlockBoundsMaxZ() > b.getBlockBoundsMinZ())) return List.of();
        return List.of(AxisAlignedBB.getBoundingBox(p.x() + b.getBlockBoundsMinX(), p.y() + b.getBlockBoundsMinY(), p.z() + b.getBlockBoundsMinZ(),
                p.x() + b.getBlockBoundsMaxX(), p.y() + b.getBlockBoundsMaxY(), p.z() + b.getBlockBoundsMaxZ()));
    }

    // 26.2's Block.shouldRenderFace, of the blocks alone: 1.7.10 asks a client-only method with the neighbour's place
    private static boolean shown(Block b, Block neighbour) {
        if (neighbour.isOpaqueCube()) return false;
        return neighbour != b || !(b instanceof BlockBreakable || b instanceof BlockPane);
    }

    // ---- shapes by state (the table)

    private static final BulletShapes<Placed, Block, String> SHAPES = new BulletShapes<>(new BulletShapes.Access<>() {
        @Override public int generation() { return BulletRules.generation(); }
        @Override public String path(Placed at) { return BulletRules.path(at.number()); }
        @Override public String key(Placed at) { return at.key(); }
        @Override public Block block(Placed at) { return at.block(); }
        @Override public String classFamily(Block b) { return PassableClip.classFamily(b); }
        @Override public Map<String, String> properties(Placed at) { return at.properties(); }
        @Override public InputStream masksFile() { return null; }
        @Override public String identifier(String id) { return null; }
        @Override public Block resolve(String id) { return null; }
        @Override public Map<Block, long[][]> masks() { return Map.of(); }
        @Override public void masksFailed(Exception failure) { }
        @Override public void clearStructures() { Structures.clear(); }
    });

    /** the cells of the block's model, or null: met by its collision boxes (or as a multiblock's) */
    static long @Nullable [] shape(Placed at) {
        return SHAPES.shape(at);
    }

    // not NTM's chain-link fence: seen through pixel by pixel, not between rails
    private static @Nullable String classFamily(Block b) {
        if (b instanceof BlockMetalFence) return null;
        if (b instanceof BlockFence) return "fence";
        if (b instanceof BlockFenceGate) return "fence_gate";
        if (b instanceof BlockWall) return "wall";
        return null;
    }

    /** shapes made by this client (MeshShapes), by key */
    public static synchronized void putShapes(Map<String, long[]> shapes) {
        SHAPES.putShapes(shapes);
    }

    /** the server's shapes beyond the jar's (packed, by key), or null: back to this game's own */
    public static synchronized void useRemoteShapes(@Nullable Map<String, String> packed) {
        SHAPES.useRemoteShapes(packed);
    }

    /** this game's shapes beyond the jar's, for the players of its server */
    static final ServerSettingsPayload.Shapes SENT = new ServerSettingsPayload.Shapes() {
        @Override public Map<String, String> extra() { return ShapeTable.extra(); }
        @Override public long version() { return ShapeTable.localVersion(); }
    };
}
