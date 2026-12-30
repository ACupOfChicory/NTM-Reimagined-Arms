package acup.gunfeel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// A bullet's path through blocks, the same on the server (hits) and the client (tracers, holes).
// See-through blocks (bars, chain-link fence, grates) have a mask of which texture pixels are solid
// (ntmgunfeel-bullet-masks.properties, made by tools/bullet_masks.py, since the server has no textures):
// a bullet meeting a clear pixel flies on, a solid pixel stops it. Blocks tagged ntmgunfeel:bullet_passable
// (empty in the jar; a datapack can fill it) are always flown through.
public final class PassableClip extends ClipContext {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("ntm-gunfeel");
    public static final TagKey<net.minecraft.world.level.block.Block> PASSABLE =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("ntmgunfeel", "bullet_passable"));
    private final Set<BlockPos> skip;
    private static final BulletClip<BlockGetter,BlockState,BlockPos,Vec3,BlockHitResult,VoxelShape> CLIP =
            new BulletClip<>(new BulletClip.Access<>() {
                public Vec3 location(BlockHitResult h) { return h.getLocation(); }
                public BlockPos pos(BlockHitResult h) { return h.getBlockPos(); }
                public int face(BlockHitResult h) { return h.getDirection().ordinal(); }
                public boolean inside(BlockHitResult h) { return h.isInside(); }
                public boolean miss(BlockHitResult h) { return h.getType() == HitResult.Type.MISS; }
                public boolean glass(BlockHitResult h) { return !paidOnce(h); }
                public int x(BlockPos p) { return p.getX(); }
                public int y(BlockPos p) { return p.getY(); }
                public int z(BlockPos p) { return p.getZ(); }
                public double vx(Vec3 v) { return v.x; }
                public double vy(Vec3 v) { return v.y; }
                public double vz(Vec3 v) { return v.z; }
                public Vec3 subtract(Vec3 a, Vec3 b) { return a.subtract(b); }
                public Vec3 addScaled(Vec3 at, Vec3 dir, double scale) { return at.add(dir.scale(scale)); }
                public double distanceSqr(Vec3 a, Vec3 b) { return a.distanceToSqr(b); }
                public BlockPos relative(BlockPos p, int f) { return p.relative(FACES[f]); }
                public BlockPos immutable(BlockPos p) { return p.immutable(); }
                public BlockHitResult hit(double x, double y, double z, int f, BlockPos p) { return hit(new Vec3(x,y,z), f, p); }
                public Vec3 makePoint(double x, double y, double z) { return new Vec3(x,y,z); }
                public BlockHitResult hit(Vec3 at, int f, BlockPos p) { return new BlockHitResult(at, FACES[f], p, false); }
                public BlockHitResult miss(Vec3 to, double dx, double dy, double dz) {
                    //? if >=26 {
                    return BlockHitResult.miss(to, Direction.getApproximateNearest(dx,dy,dz), BlockPos.containing(to));
                    //?} else {
                    /*return BlockHitResult.miss(to, Direction.getNearest(dx,dy,dz), BlockPos.containing(to));
                    *///?}
                }
                public BlockHitResult walk(BlockGetter level, Vec3 from, Vec3 to, Set<BlockPos> skip) {
                    return PassableClip.walk((Level) level, new PassableClip(from, to, skip));
                }
                //? if <26 {
                /*public @Nullable BlockHitResult moving(BlockGetter level, Vec3 from, Vec3 to) { return MovingBuilds.clip((Level) level, from, to); }
                *///?}
                public BlockState state(BlockGetter level, BlockPos pos) { return level.getBlockState(pos); }
                public long[] shape(BlockState state) { return PassableClip.shape(state); }
                public long[] shape(BlockGetter level, BlockPos pos, BlockState state) { return PassableClip.shape(level, pos, state); }
                public long[] cells(BlockGetter level, BlockPos pos, BlockState state) { return Structures.cells((Level) level, pos, state); }
                public boolean present(long[] bits) { return ModelSurface.present(bits); }
                public BlockHitResult model(long[] bits, BlockPos pos, Vec3 from, Vec3 to, boolean exit, boolean cells, int hidden) {
                    if (exit) return ModelSurface.hit(bits, pos, from, to, true);
                    return cells ? ModelSurface.hit(bits, pos, from, to, false, true)
                            : ModelSurface.hit(bits, pos, from, to, false, false, hidden);
                }
                public BlockHitResult solid(BlockGetter level, BlockPos pos, BlockState state, Vec3 from, Vec3 to) {
                    return Structures.solid((Level) level, pos, state, from, to);
                }
                public long[][] mask(BlockState state) { return maskOf(state); }
                public boolean fullCube(BlockState state) { return state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }
                public boolean shown(BlockState state, BlockState neighbour, int face) {
                    //? if >=26 {
                    return net.minecraft.world.level.block.Block.shouldRenderFace(state, neighbour, FACES[face]);
                    //?} else {
                    /*return shownBefore26(state, neighbour, FACES[face]);
                    *///?}
                }
                public Object[] faces() { return Direction.values(); }
                public int ordinal(Object face) { return ((Direction) face).ordinal(); }
                public void step(BlockGetter world, int i, BlockHitResult hit, BlockState state) {
                    Level level = (Level) world;
                    if (debug)
                        LOGGER.info("[holedebug]   {} step {}: {} {} face={} at={} inside={} shape={} cells={}{}", side(level), i, hit.getBlockPos(), key(state),
                                hit.getDirection(), hit.getLocation(), hit.isInside(), shape(state) != null, Structures.cells(level, hit.getBlockPos(), state) != null,
                                Structures.debug(level, hit.getBlockPos(), state));
                }
                public void modelStep(BlockGetter world, BlockHitResult in, BlockHitResult solid) {
                    Level level = (Level) world;
                    if (debug)
                        LOGGER.info("[holedebug]     {} model cells: {}, solid part: {}", side(level),
                                in == null ? "none" : in.getLocation(), solid == null ? "none" : solid.getLocation());
                }
                public void gap(BlockGetter world, BlockState state, BlockHitResult hit, long[] cells, long[] vox) {
                    Level level = (Level) world;
                    if (WorldLog.on(level) && TestLog.shot() >= 0)
                        WorldLog.at(level, "gap", "block", state, "pos", hit.getBlockPos(), "at", hit.getLocation(),
                                "how", cells != null ? "cells" : vox != null ? (ShapeCells.shell(vox) ? "shell" : "model") : maskOf(state) != null ? "mask" : "open");
                }
                public boolean anyThrough() { return BulletRules.anyThrough(); }
                public BlockPos cursor() { return new BlockPos.MutableBlockPos(); }
                public BlockPos set(BlockPos pos, int x, int y, int z) { return ((BlockPos.MutableBlockPos) pos).set(x,y,z); }
                public boolean air(BlockState state) { return state.isAir(); }
                public ThroughWalk.Visit<BlockPos> throughVisit(BlockGetter level, Vec3 from, Vec3 end, java.util.function.Consumer<BlockHitResult> passed) {
                    return (pos, x, y, z) -> CLIP.throughAt(level, from, end, passed, pos, x, y, z);
                }
                public VoxelShape collision(BlockGetter l, BlockPos p, BlockState s) { return s.getCollisionShape(l,p); }
                public VoxelShape outline(BlockGetter l, BlockPos p, BlockState s) { return s.getShape(l,p); }
                public boolean empty(VoxelShape s) { return s.isEmpty(); }
                public VoxelShape blockShape() { return Shapes.block(); }
                public BlockHitResult shapeClip(VoxelShape s, Vec3 from, Vec3 to, BlockPos p) { return s.clip(from,to,p); }
                public boolean passable(BlockState s) { return s.is(PASSABLE); }
                public boolean through(BlockState s) { return BulletRules.through(s); }
                public boolean isLevel(BlockGetter l) { return l instanceof Level; }
                public double glassPath() { return MachineGlass.PATH; }
                public BlockHitResult interaction(BlockGetter level, Object context, BlockState state, BlockPos pos, Vec3 from, Vec3 to) {
                    VoxelShape shape = ((PassableClip) context).getBlockShape(state, level, pos);
                    return level.clipWithInteractionOverride(from, to, pos, shape, state);
                }
                public Vec3 contextFrom(Object context) { return ((PassableClip) context).getFrom(); }
                public Vec3 contextTo(Object context) { return ((PassableClip) context).getTo(); }
            });


    private PassableClip(Vec3 from, Vec3 to, Set<BlockPos> skip) {
        super(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
        this.skip = skip;
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        int shape = CLIP.blockShape(state, level, pos, skip);
        return shape < 0 ? Shapes.empty() : shape > 0 ? Shapes.block() : super.getBlockShape(state, level, pos);
    }

    // /gunfeel holedebug: the client's steps through blocks, to the log
    public static volatile boolean debug;

    // the first block that stops a bullet going from `from` to `to`
    public static BlockHitResult clip(Level level, Vec3 from, Vec3 to) {
        BlockHitResult r = clip0(level, from, to);
        // the server's bullet too (every tick, misses included): where it really stops
        if (debug && (r.getType() != HitResult.Type.MISS || !level.isClientSide()))
            LOGGER.info("[holedebug] {} clip {} -> {} {}", side(level), from, to,
                    r.getType() == HitResult.Type.MISS ? "flies on" : "stops at " + r.getBlockPos() + " " + r.getDirection() + " " + r.getLocation());
        return r;
    }

    // as clip(), and every block the bullet always flies through (bullet rules "through") that it crossed before it
    // stopped, entered from outside: one hit each (a path starting inside such a block does not count it again)
    public static BlockHitResult clip(Level level, Vec3 from, Vec3 to, java.util.function.Consumer<BlockHitResult> passed) {
        return CLIP.passed(level, from, to, clip(level, from, to), passed);
    }

    // as clip(), of the world's own blocks alone: for a thread that is not the game's, where a moving build is not asked for
    public static BlockHitResult still(Level level, Vec3 from, Vec3 to) {
        return CLIP.still(level, from, to);
    }

    // the hit is on a block of a moving build (1.21.1: Sable's ships): the bullet stops there, its place is not in the world
    public static boolean moving(BlockHitResult hit) {
        // a turret's housing is of no block either: what hits it leaves no hole and does not bounce
        if (hit instanceof TurretHulls.TurretHit) return true;
        Vec3 at = hit.getLocation();
        BlockPos pos = hit.getBlockPos();
        return BulletClip.elsewhere(at.x, at.y, at.z, pos.getX(), pos.getY(), pos.getZ());
    }

    // the surface the hit is on where that is no side of a block: a model's sloping face (Ricochet.side); null: its side says it
    public static @Nullable Slope slope(BlockHitResult hit) {
        return hit instanceof ModelSurface.FaceHit f ? f.slope : null;
    }

    // a bullet that pierces the block it hit (bullet rules "pierce"): where it comes out of the block's shape, going
    // along `dir` (unit), as a hit on that far face from outside; null when its shape gives no way out
    public static @Nullable BlockHitResult exit(Level level, BlockHitResult in, Vec3 dir) {
        if (in instanceof TurretHulls.TurretHit) return null;
        return CLIP.exit(level, in, dir);
    }

    // a bullet with this much damage goes into the block at `in` and would come out at `out` (exit()): the damage
    // left, else -1 (it stops in it). A break rule with pierce= says it; else the block's material (Materials, as
    // NTM's armour: its threshold and resistance over the path's length), against the round's threshold negation
    // and armour piercing. Less than 1 left stops it.
    // a hit that is paid for once per block (a bullet that pierced it is not stopped by it again): not a machine's
    // window or a wire, behind which the rest of the block still stands
    public static boolean paidOnce(BlockHitResult hit) {
        return !(hit instanceof ModelSurface.GlassHit || hit instanceof ModelSurface.WireHit);
    }

    public static float pierced(Level level, BlockHitResult in, BlockHitResult out, float damage,
            @Nullable BulletConfig round) {
        return pierced(level, in, out, damage, round, new Materials.Penetration());
    }

    // the sum is core's (Pierce.left); here the round's numbers, the path's length and what the bullet rules and NTM's
    // machines say of the block, asked as core needs them
    public static float pierced(Level level, BlockHitResult in, BlockHitResult out, float damage,
            @Nullable BulletConfig round, Materials.Penetration penetration) {
        BlockPos pos = in.getBlockPos();
        // through a corner of the sealed brick it would never hit it
        if (NtmApi.opensSeal(round, level.getBlockState(pos))) return -1F;
        if (in instanceof ModelSurface.WireHit) return WireTextures.left(damage);
        return Pierce.left(Wiring.world(level), pos.getX(), pos.getY(), pos.getZ(), damage, RoundSpecs.fill(round),
                in instanceof ModelSurface.GlassHit, in.getLocation().distanceTo(out.getLocation()), penetration, new PierceBlock(level, in));
    }

    // what pierced asks of the block beyond the world: its rules' material (a machine's cell: its machine's), NTM's
    // machines, its break rule; the state the one core read (its number), the machine's rule state once
    private static final class PierceBlock implements Pierce.Block {
        private final Level level;
        private final BlockPos pos;
        private final BlockHitResult hit;
        private @Nullable BlockState ruleState;

        PierceBlock(Level level, BlockHitResult hit) {
            this.level = level;
            this.pos = hit.getBlockPos();
            this.hit = hit;
        }

        @Override
        public int met(int state) {
            BlockState block = BlockStates.state(state), clad = Cladding.of(level, pos, block, hit.getLocation(), hit.getDirection());
            return clad == block ? state : BlockStates.number(clad);
        }

        private BlockState ruleState(int state) {
            if (ruleState == null) ruleState = Cells.machineState(level, pos, BlockStates.state(state));
            return ruleState;
        }

        @Override
        public Materials.Verdict material(int state) {
            return BulletRules.material(ruleState(state));
        }

        @Override
        public boolean machine(int state) {
            return Cells.machine(BlockStates.state(state)) || Cells.machine(ruleState(state));
        }

        @Override
        public BulletRuleText.@Nullable Break breakRule(int state) {
            return BulletRules.breakRule(BlockStates.state(state));
        }
    }

    private static String side(Level level) {
        return level.isClientSide() ? "client" : "server";
    }

    // NTM's multiblock shapes name the block that holds the hit point (BlockPos.containing): a point on the top face
    // of a block (the elevator's platform on its base) is then put in the block above it. The block whose face it is.
    private static BlockHitResult owner(BlockHitResult hit) {
        return CLIP.owner(hit);
    }

    // level.clip (BlockGetter.clip) as 26.2 has it: its walk of the blocks in core (BlockWalk, the same blocks in the
    // same order), each block's hit as the game's: the context's shape and its interaction override, the fluid's
    // shape (none here: Fluid.NONE), the nearer of the two; past the end its miss
    private static BlockHitResult walk(Level level, PassableClip c) {
        Vec3 from = c.getFrom(), to = c.getTo();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return BulletClip.walk(from.x, from.y, from.z, to.x, to.y, to.z, c, (ctx, x, y, z) -> blockHit(level, ctx, pos.set(x, y, z)), PassableClip::miss);
    }

    private static @Nullable BlockHitResult blockHit(Level level, PassableClip c, BlockPos pos) {
        return CLIP.blockHit(level, c, pos);
    }

    //? if <26 {
    /*// 26.2's Block.shouldRenderFace(state, neighbour, face): 1.21.1's asks the level for the neighbour, the shapes here
    // need neither (a state's occlusion shapes are its own, cached by the state when it occludes)
    private static boolean shownBefore26(BlockState state, BlockState neighbour, Direction face) {
        if (state.skipRendering(neighbour, face)) return false;
        if (!neighbour.canOcclude()) return true;
        VoxelShape own = state.getFaceOcclusionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face);
        if (own.isEmpty()) return true;
        VoxelShape other = neighbour.getFaceOcclusionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face.getOpposite());
        return Shapes.joinIsNotEmpty(own, other, net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST);
    }
    *///?}

    private static BlockHitResult miss(PassableClip c) {
        Vec3 d = c.getFrom().subtract(c.getTo());
        //? if >=26 {
        return BlockHitResult.miss(c.getTo(), Direction.getApproximateNearest(d.x, d.y, d.z), BlockPos.containing(c.getTo()));
        //?} else {
        /*return BlockHitResult.miss(c.getTo(), Direction.getNearest(d.x, d.y, d.z), BlockPos.containing(c.getTo()));
        *///?}
    }

    private static BlockHitResult clip0(Level level, Vec3 from, Vec3 to) {
        return CLIP.clip0(level, from, to);
    }

    // Blocks with a 3D model inside their hitbox (NTM's steel scaffold, poles): 16 x 16 x 16 cells, set where the
    // model shows a pixel (the table: ShapeTable). Bit x + 16 * (y + 16 * z). Key: block id and its properties, see key().
    // A block state's cells as bullets meet them, till the table or the bullet rules change.
    private static final BulletShapes<BlockState, net.minecraft.world.level.block.Block, Identifier> SHAPES =
            new BulletShapes<>(new BulletShapes.Access<>() {
                public int generation() { return BulletRules.generation(); }
                public String path(BlockState state) { return BulletRules.path(state); }
                public String key(BlockState state) { return PassableClip.key(state); }
                public net.minecraft.world.level.block.Block block(BlockState state) { return state.getBlock(); }
                public String classFamily(net.minecraft.world.level.block.Block block) { return PassableClip.classFamily(block); }
                public Map<String,String> properties(BlockState state) {
                    Map<String,String> props = new HashMap<>();
                    for (var prop : state.getProperties()) props.put(prop.getName(), name(state, prop));
                    return props;
                }
                public java.io.InputStream masksFile() { return PassableClip.class.getResourceAsStream("/ntmgunfeel-bullet-masks.properties"); }
                public Identifier identifier(String id) { return Identifier.tryParse(id); }
                public net.minecraft.world.level.block.Block resolve(Identifier id) { return BuiltInRegistries.BLOCK.getOptional(id).orElse(null); }
                public Map<net.minecraft.world.level.block.Block,long[][]> masks() { return PassableClip.masks(); }
                public void masksFailed(Exception failure) { LOGGER.warn("Could not read the bullet masks", failure); }
                public void clearStructures() { Structures.clear(); }
                public long[] drawn(BlockState state) {
                    var models = drawn;
                    return models == null || !ShapeTable.byModels() ? null : models.apply(state);
                }
            });

    // the client's: a block's shape from its model (ModelShapes); a dedicated server has none
    private static volatile java.util.function.@Nullable Function<BlockState, long[]> drawn;

    static void drawnBy(java.util.function.Function<BlockState, long[]> models) {
        drawn = models;
        ShapeTable.models(models != null);
        SHAPES.forget();
    }

    /** a copycat's shape by the model of what it is clad in, or null: its state's (ModelShapes; a dedicated server has none) */
    interface Clad {
        long @Nullable [] shape(Level level, BlockPos pos, BlockState state);
    }

    private static volatile @Nullable Clad clad;

    static void cladBy(Clad models) {
        clad = models;
        ShapeTable.clad(true);
    }

    /** the shape of the block that stands at pos */
    public static long[] shape(BlockGetter world, BlockPos pos, BlockState state) {
        Clad by = clad;
        if (by != null && state.hasBlockEntity() && world instanceof Level level && ShapeTable.byCladding() && BulletRules.path(state) == null) {
            long[] own = by.shape(level, pos, state);
            if (own != null) return own;
        }
        return shape(state);
    }

    // the models were loaded anew: the shapes made from them go
    static void forgetDrawn() {
        SHAPES.forget();
    }

    public static String key(BlockState state) {
        StringBuilder b = new StringBuilder(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        var props = new java.util.ArrayList<>(state.getProperties());
        props.sort(java.util.Comparator.comparing(net.minecraft.world.level.block.state.properties.Property::getName));
        char sep = '[';
        for (var prop : props) {
            b.append(sep).append(prop.getName()).append('=').append(name(state, prop));
            sep = ',';
        }
        if (sep == ',') b.append(']');
        return b.toString();
    }

    private static <T extends Comparable<T>> String name(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> prop) {
        return prop.getName(state.getValue(prop));
    }

    public static long[] shape(BlockState state) {
        return SHAPES.shape(state);
    }

    // The cells a bullet meets in the block. A "path" bullet rule says how (model: its own cells; a family: that
    // family's; hitbox, pixels, through: none). Without one: its own cells when listed (doors, scaffold), else a
    // fence, gate or wall of any mod takes its family's, unless it has a mask (NTM's chain-link fence: by its pixels).
    // Fences, gates and walls have a collision box that is a solid wall up to 1.5 blocks: with the family's cells
    // (tools/fence_shapes.py) the bullet goes through the gaps (пролёт).
    private static long @Nullable [] cellsOf(BlockState state) {
        return SHAPES.cellsOf(state);
    }

    static @Nullable String familyKey(BlockState state, @Nullable String path) {
        return SHAPES.familyKey(state, path);
    }

    // the family a block takes: FenceFamilies.family
    static @Nullable String family(@Nullable String path, @Nullable String byClass, boolean masked) {
        return FenceFamilies.family(path, byClass, masked);
    }

    // the words of a "path" bullet rule: FenceFamilies.PATH_WORDS
    public static final Set<String> PATH_WORDS = FenceFamilies.PATH_WORDS;

    // the block's pixel mask, unless a path rule says other than pixels
    static long[] @Nullable [] maskOf(BlockState state) {
        return SHAPES.maskOf(state);
    }

    // У узкой модели UV разных граней и точка встречи с лучом не совпадают с её collision box.
    // Одна плоская маска пригодна для полного куба, но для прутьев нужны настоящие грани.
    static boolean needsModelMask(BlockState state) {
        return BulletRules.path(state)==null && masks().containsKey(state.getBlock())
                && !state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO);
    }

    private static @Nullable String classFamily(net.minecraft.world.level.block.Block b) {
        if (b == net.minecraft.world.level.block.Blocks.BAMBOO_FENCE) return "bamboo_fence";
        if (b == net.minecraft.world.level.block.Blocks.BAMBOO_FENCE_GATE) return "bamboo_fence_gate";
        if (b instanceof net.minecraft.world.level.block.FenceBlock) return "fence";
        if (b instanceof net.minecraft.world.level.block.FenceGateBlock) return "fence_gate";
        if (b instanceof net.minecraft.world.level.block.WallBlock) return "wall";
        return null;
    }

    // per family the properties that change its model: FenceFamilies.FAMILIES
    public static final Map<String, Map<String, List<String>>> FAMILIES = FenceFamilies.FAMILIES;

    // the key of the family's cells for a block with these properties: FenceFamilies.familyKey
    static String familyKey(String family, Map<String, String> props) {
        return FenceFamilies.familyKey(family, props);
    }

    public static boolean shell(BlockState state) {
        long[] v = shape(state);
        return v != null && ShapeCells.shell(v);
    }

    // shapes made by this client: ShapeTable.put; the cells by block state forgotten under the class's lock
    public static synchronized void putShapes(Map<String, long[]> shapes) {
        SHAPES.putShapes(shapes);
    }

    // the server's shapes beyond the jar's (packed, by key), or null: ShapeTable.useRemote; the cells by block state forgotten
    public static synchronized void useRemoteShapes(@Nullable Map<String, String> packed) {
        useRemoteShapes(packed, false, false);
    }

    // models, clad: that server goes by its block models where no shape is listed, and by its copycats' (ShapeTable.byModels)
    public static synchronized void useRemoteShapes(@Nullable Map<String, String> packed, boolean models, boolean clad) {
        SHAPES.useRemoteShapes(packed, models, clad);
    }

    private static void forget() {
        SHAPES.forget();
    }

    // ShapeTable.localVersion
    public static int localVersion() {
        return ShapeTable.localVersion();
    }

    // ShapeTable.extra
    public static Map<String, String> extraShapes() {
        return ShapeTable.extra();
    }

    // ShapeTable.byKey
    static long @org.jspecify.annotations.Nullable [] byKey(String key) {
        return ShapeTable.byKey(key);
    }

    // ShapeTable.localByKey
    static long @org.jspecify.annotations.Nullable [] localByKey(String key) {
        return ShapeTable.localByKey(key);
    }

    // ShapeTable.all
    public static Map<String, long[]> all() {
        return ShapeTable.all();
    }

    public static final String SHAPES_FILE = ShapeTable.FILE;

    // From where the bullet enters the block's hitbox, along its way, to the first set cell: the hit there, or null
    // when it leaves the block without meeting one (the walk: ShapeCells.march).
    static BlockHitResult march(long[] bits, BlockHitResult hit, Vec3 way, int cells) {
        return CLIP.march(bits, hit, way, cells);
    }

    // From where the bullet meets a set cell, along `dir` (unit), to the first empty cell or the block's side: the
    // hit there on that far face, as exit() gives it (the walk: ShapeCells.leave)
    static BlockHitResult leave(long[] bits, BlockHitResult in, Vec3 dir) {
        return CLIP.leave(bits, in, dir);
    }

    // the sides by ShapeCells' numbers (Direction's own order)
    private static final Direction[] FACES = Direction.values();

    // Masks per block: [axis 0 x, 1 y, 2 z, 3 any face] -> 256 bits, rows from the top
    private static synchronized Map<net.minecraft.world.level.block.Block, long[][]> masks() {
        return SHAPES.readMasks();
    }

    // the block's sides its neighbours hide (bit Direction.ordinal): the game does not draw its faces there
    static int hiddenSides(BlockGetter level, BlockPos pos, BlockState state) {
        return CLIP.hiddenSides(level, pos, state);
    }

    // the hit lies on the block's own face toward a neighbour that hides that face (it is not drawn)
    private static boolean hiddenFace(BlockGetter level, BlockHitResult hit, BlockState state) {
        return CLIP.hiddenFace(level, hit, state);
    }

    // true unless the block has a mask and the hit lands on one of its clear pixels (MaskPixels)
    private static boolean solid(BlockState state, BlockHitResult hit) {
        return CLIP.solid(state, hit);
    }
}
