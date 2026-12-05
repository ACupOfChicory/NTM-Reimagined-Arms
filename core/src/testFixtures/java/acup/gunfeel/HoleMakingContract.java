package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

/** K5 differential contract. Game objects are fakes; both paths observe the same complete journal. */
public abstract class HoleMakingContract {
    protected abstract Object oldRun(int operation, Scene scene);
    protected abstract Object oldGeometry(int operation, BakedQuad quad, Vector3d point, int[] axes, double u, double v);
    public static Scene scene;
    public static final Mask NO_PIXELS = new Mask(0, 0, 0, 0, new boolean[0], Double.NaN);
    public static final Staff STAFF = new Staff();
    public static final HoleFaces<BakedQuad> FACES = new HoleFaces<>(STAFF);
    public static final HoleMaker<ClientLevel, BlockPos, BlockState, BakedQuad, RenderedMesh.Tri> MAKER = new HoleMaker<>(STAFF, FACES);

    public static String value(Object v) {
        if (v == null) return "null";
        if (v instanceof Double d) return Long.toHexString(Double.doubleToRawLongBits(d));
        if (v instanceof Float f) return Integer.toHexString(Float.floatToRawIntBits(f));
        if (v instanceof Vector3d p) return "v[" + value(p.x) + ',' + value(p.y) + ',' + value(p.z) + ']';
        if (v.getClass().isArray()) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < java.lang.reflect.Array.getLength(v); i++) b.append(value(java.lang.reflect.Array.get(v, i))).append(',');
            return b.append(']').toString();
        }
        if (v instanceof Collection<?> list) { StringBuilder b = new StringBuilder("["); for (Object o : list) b.append(value(o)).append(','); return b.append(']').toString(); }
        if (v.getClass().isRecord()) {
            StringBuilder b = new StringBuilder(v.getClass().getSimpleName()).append('[');
            try { for (var c : v.getClass().getRecordComponents()) b.append(value(c.getAccessor().invoke(v))).append(','); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            return b.append(']').toString();
        }
        return v.toString();
    }
    public static void log(String name, Object... args) { scene.log.add(name + value(args)); }
    public static void dbg(String fmt, Object... args) { log("dbg:" + fmt, args); }
    public static final class Clock { public static long nanoTime() { return scene.clock += scene.clockStep; } }

    public static final class Scene {
        public final List<String> log = new ArrayList<>();
        public final List<Hole> holes = new ArrayList<>();
        public final ClientLevel level = new ClientLevel();
        public final BlockPos pos = new BlockPos(0, 0, 0);
        public final BlockHitResult hit;
        public final Vec3 dir, scratch;
        public final BulletConfig config;
        public final BlockState state, neighbour, glass;
        public final List<BakedQuad> quads = new ArrayList<>();
        public final List<RenderedMesh.Tri> renderer = new ArrayList<>(), models = new ArrayList<>();
        public final boolean debug, windows, reaches, hidden;
        public final int shot, index;
        public final float water, frag, size, scorch;
        public final long seed, clockStep;
        public boolean metWindow;
        long clock;
        Scene(int index, long seed) {
            this.index = index; this.seed = seed;
            Random r = new Random(seed);
            shot = index % 19 - 1; debug = index % 3 == 0; windows = index % 7 != 0; reaches = index % 17 == 0; hidden = index % 11 == 0;
            clockStep = index % 13 == 0 ? 1_000_000 : 1;
            water = r.nextFloat() * .8F + .2F; frag = r.nextFloat() * .8F + .2F;
            size = .1F + r.nextFloat() * .35F; scorch = .2F + r.nextFloat() * .4F;
            config = new BulletConfig(index % 4 == 0 ? new Object() : null, .5F + r.nextFloat());
            scratch = index % 5 == 0 ? new Vec3(r.nextDouble(), r.nextDouble(), r.nextDouble()) : null;
            double z = index % 4 == 0 ? .5 : 1;
            hit = new BlockHitResult(orient(new Vec3(index % 10 == 0 ? .99 : .25 + r.nextDouble() * .5, .25 + r.nextDouble() * .5, z), index % 6, true),
                    new Direction[]{Direction.SOUTH, Direction.NORTH, Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST}[index % 6], pos, index % 2 == 0);
            dir = orient(index % 47 == 0 ? Vec3.ZERO : index % 43 == 0 ? new Vec3(0, 0, -3E-6) : index % 29 == 0 ? new Vec3(.1, 0, -1E-7) : new Vec3((r.nextDouble() - .5) * .2, (r.nextDouble() - .5) * .2, -1), index % 6, false);
            long[] shape = index % 3 == 0 ? new long[65] : null;
            if (shape != null) shape[64] = index % 2;
            state = new BlockState("machine", index % 7 == 0, index % 11 == 0, index % 13 == 0, index % 9 == 0, index % 37 == 0, shape,
                    index % 7 == 0 ? new AABB(.25, 0, .125, .75, .5, 1) : new AABB(0, 0, 0, 1, 1, 1));
            neighbour = new BlockState(index % 3 == 0 ? "other" : "machine", index % 11 == 0, index % 13 == 0, index % 17 == 0, index % 7 == 0, index % 2 == 0, null, new AABB(0, 0, 0, 1, 1, 1));
            glass = new BlockState("glass", true, true, true, true, false, null, new AABB(0, 0, 0, 1, 1, 1));
            TextureAtlasSprite sprite = new TextureAtlasSprite(index % 4, index % 13 == 0 ? 2048 : 16, index % 23 == 0);
            quads.add(quad((float) z, sprite));
            if (index % 10 == 0) quads.add(quad((float) z - .15F, sprite));
            if (index % 19 == 0) quads.clear();
            for (BakedQuad q : quads) for (int c = 0; c < 4; c++) {
                Vec3 p = orient(new Vec3(q.points[c].x(), q.points[c].y(), q.points[c].z()), index % 6, true);
                q.points[c] = new Vector3f((float) p.x, (float) p.y, (float) p.z);
            }
            if (index % 5 > 1) {
                for (int i = 0; i < (index % 23 == 0 ? 3 : 2 + index % 4); i++) {
                    RenderedMesh.Tex tex = i == 0 && index % 8 == 0 ? new RenderedMesh.Window(sprite) : new RenderedMesh.Sprite(sprite);
                    RenderedMesh.Anchor anchor = index % 6 == 0 ? new RenderedMesh.Anchor(pos, new RenderedMesh.PartKey("type", Scene.class, List.of("mesh"), i % 2)) : null;
                    BlockPos block = index % 2 == 0 ? null : i > 1 ? new BlockPos(1, 0, 0) : pos;
                    double dz = i > 1 ? (i % 2 == 0 ? -.04 : .04) : 0;
                    double[] points = i % 2 == 0 ? new double[]{0, 0, z + dz, 1, 0, z + dz, 1, 1, z + dz} : new double[]{0, 0, z + dz, 1, 1, z + dz, 0, 1, z + dz};
                    // A narrow hit surface beside another block: visible pieces can still be in its blast shadow.
                    if (index % 23 == 0) for (int c = 0; c < 3; c++) points[c * 3] = i < 2 ? points[c * 3] * .6 : .4 + points[c * 3] * .6;
                    // Back-to-back one-sided triangles exercise backed(), including different masks on the two sides.
                    if (index % 17 == 0 && i == 1) for (int axis = 0; axis < 3; axis++) {
                        double swap = points[3 + axis]; points[3 + axis] = points[6 + axis]; points[6 + axis] = swap;
                    }
                    for (int c = 0; c < 3; c++) {
                        Vec3 p = orient(new Vec3(points[c * 3], points[c * 3 + 1], points[c * 3 + 2]), index % 6, true);
                        points[c * 3] = p.x; points[c * 3 + 1] = p.y; points[c * 3 + 2] = p.z;
                    }
                    RenderedMesh.Tri tri = new RenderedMesh.Tri(points, new float[]{0, 0, 1, 0, 1, 1}, tex, index % 7 != 0, block == null, anchor, block);
                    (block == null ? renderer : models).add(tri);
                }
            }
        }
        void reset() { log.clear(); holes.clear(); clock = 0; metWindow = false; Rng.seed(seed); }
    }

    private static Vec3 orient(Vec3 p, int side, boolean point) {
        double one = point ? 1 : 0;
        return switch (side) {
            case 1 -> new Vec3(one - p.x, p.y, one - p.z);
            case 2 -> new Vec3(p.x, p.z, one - p.y);
            case 3 -> new Vec3(p.x, one - p.z, p.y);
            case 4 -> new Vec3(p.z, p.y, one - p.x);
            case 5 -> new Vec3(one - p.z, p.y, p.x);
            default -> p;
        };
    }

    public static final class Vec3 {
        public final double x, y, z;
        public static final Vec3 ZERO = new Vec3(0, 0, 0);
        public Vec3(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        public Vec3 add(Vec3 b) { return new Vec3(x + b.x, y + b.y, z + b.z); }
        public Vec3 scale(double k) { return new Vec3(x * k, y * k, z * k); }
        public Vec3 normalize() { double l = Math.sqrt(x * x + y * y + z * z); return l < 1.0E-5F ? ZERO : new Vec3(x / l, y / l, z / l); }
        public String toString() { return "p[" + value(x) + ',' + value(y) + ',' + value(z) + ']'; }
    }
    public enum Direction {
        DOWN(Axis.Y, -1), UP(Axis.Y, 1), NORTH(Axis.Z, -1), SOUTH(Axis.Z, 1), WEST(Axis.X, -1), EAST(Axis.X, 1);
        final Axis axis; final int step;
        Direction(Axis axis, int step) { this.axis = axis; this.step = step; }
        public Axis getAxis() { return axis; }
        public AxisDirection getAxisDirection() { return step > 0 ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE; }
        public enum Axis { X, Y, Z }
        public enum AxisDirection { NEGATIVE(-1), POSITIVE(1); final int step; AxisDirection(int step) { this.step = step; } public int getStep() { return step; } }
    }
    public static class BlockPos {
        int x, y, z;
        public BlockPos(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        public int getX() { return x; } public int getY() { return y; } public int getZ() { return z; }
        public BlockPos relative(Direction d) { return offset(d.axis == Direction.Axis.X ? d.step : 0, d.axis == Direction.Axis.Y ? d.step : 0, d.axis == Direction.Axis.Z ? d.step : 0); }
        public BlockPos offset(int dx, int dy, int dz) { return new BlockPos(x + dx, y + dy, z + dz); }
        public BlockPos immutable() { return this instanceof MutableBlockPos ? new BlockPos(x, y, z) : this; }
        public static BlockPos containing(double x, double y, double z) { return new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z)); }
        public boolean equals(Object o) { return o instanceof BlockPos p && x == p.x && y == p.y && z == p.z; }
        public int hashCode() { return (y + z * 31) * 31 + x; }
        public String toString() { return x + "," + y + "," + z; }
        public static final class MutableBlockPos extends BlockPos { public MutableBlockPos() { super(0, 0, 0); } public void set(int x, int y, int z) { this.x = x; this.y = y; this.z = z; } }
    }
    public static final class Mth { public static int floor(double x) { int i = (int) x; return x < i ? i - 1 : i; } }
    public record BlockHitResult(Vec3 getLocation, Direction getDirection, BlockPos getBlockPos, boolean isInside) {}
    public static final class BulletConfig {
        public final Object onImpact;
        public final float scale;
        BulletConfig(Object impact, float scale) { onImpact = impact; this.scale = scale; }
    }
    public static final class Config { public static float holeSize() { return scene.size; } public static float holeSize, scorchSize; }
    public static final class ExplosiveAmmo { public static float holeScale(BulletConfig c) { log("holeScale", c.scale); return c.scale; } }
    public static final class Decals { public static int scratch(Object s) { log("scratchKind", s); return 6; } }
    public static final class BulletRules { public static Decal decal(BlockState s) { log("decal", s); return new Decal(); } public static final class Decal { public Object scratch() { return "scratch"; } } }
    public enum RenderShape { MODEL, OTHER }
    public static final class BlockState {
        final String name; final boolean hitbox, glass, translucent, full, air; final long[] shape; final AABB box;
        BlockState(String n, boolean h, boolean g, boolean t, boolean f, boolean a, long[] s, AABB b) { name = n; hitbox = h; glass = g; translucent = t; full = f; air = a; shape = s; box = b; }
        public boolean isAir() { log("air", name); return air; }
        public BlockState getBlock() { return this; }
        public RenderShape getRenderShape() { log("renderShape", name); return air ? RenderShape.OTHER : RenderShape.MODEL; }
        public VoxelShape getCollisionShape(ClientLevel l, BlockPos p) { log("collision", p, name); return new VoxelShape(air, box); }
        public boolean isCollisionShapeFullBlock(ClientLevel l, BlockPos p) { log("full", p, name); return full; }
        public String toString() { return name; }
    }
    public record VoxelShape(boolean isEmpty, AABB bounds) {}
    public static final class ClientLevel { public BlockState getBlockState(BlockPos p) { log("state", p); return p.equals(scene.pos) ? scene.state : scene.neighbour; } }
    public static final class PassableClip {
        public static long[] shape(BlockState s) { log("shape", s); return s.shape; }
        public static boolean shell(BlockState s) { log("shell", s); return s.shape != null && ShapeCells.shell(s.shape); }
        public static String key(BlockState s) { return s.name; }
    }
    public static final class Cells { public static BlockState ruleState(ClientLevel l, BlockPos p, BlockState s) { log("rule", p, s); return s; } }
    public static final class Structures { public static Object cells(ClientLevel l, BlockPos p, BlockState s) { log("structureCells", p, s); return null; } }
    public static final class LightCoordsUtil { public static int getLightCoords(ClientLevel l, BlockPos p) { log("light", p); return p.hashCode(); } }
    public static final class Blocks { public static final Blocks GLASS = new Blocks(); public BlockState defaultBlockState() { log("glass"); return scene.glass; } }
    public static final class BuiltInRegistries {
        public static final BuiltInRegistries BLOCK = new BuiltInRegistries();
        public Key getKey(BlockState state) { log("key", state); return new Key(state.name); }
        public record Key(String getNamespace) {}
    }
    public static final class GunFeel { public static final GunFeel LOGGER = new GunFeel(); public void info(String fmt, Object... args) { log("LOGGER:" + fmt, args); } }
    public static final class MachineGlass { public static boolean on() { log("windows"); return scene.windows; } }
    public static final class TextureAtlasSprite {
        final int pattern, dimension; final boolean zero;
        TextureAtlasSprite(int pattern, int size, boolean zero) { this.pattern = pattern; dimension = size; this.zero = zero; }
        public float getU0() { return zero ? .5F : 0; } public float getU1() { return zero ? .5F : 1; }
        public float getV0() { return 0; } public float getV1() { return 1; }
        public TextureAtlasSprite contents() { return this; }
        public int width() { return dimension; } public int height() { return dimension; }
        public boolean isTransparent(int frame, int x, int y) { log("transparent", x, y); return clear(x, y); }
        boolean clear(int x, int y) { return pattern == 1 || pattern == 2 && (x + y) % 3 == 0 || pattern == 3 && x < dimension / 2; }
    }
    public record Material(TextureAtlasSprite sprite) {}
    public record BakedQuad(Vector3fc[] points, long[] uv, Material materialInfo) {
        public Vector3fc position(int i) { return points[i]; }
        public Vector3fc position0() { return points[0]; } public Vector3fc position1() { return points[1]; } public Vector3fc position2() { return points[2]; } public Vector3fc position3() { return points[3]; }
        public long packedUV(int i) { return uv[i]; }
        public long packedUV0() { return uv[0]; } public long packedUV1() { return uv[1]; } public long packedUV3() { return uv[3]; }
    }
    public static final class UVPair {
        public static float unpackU(long uv) { return Float.intBitsToFloat((int) uv); }
        public static float unpackV(long uv) { return Float.intBitsToFloat((int) (uv >>> 32)); }
        public static long pack(float u, float v) { return (long) Float.floatToRawIntBits(v) << 32 | Integer.toUnsignedLong(Float.floatToRawIntBits(u)); }
    }
    public static BakedQuad quad(float z, TextureAtlasSprite sprite) {
        return new BakedQuad(new Vector3fc[]{new Vector3f(0, 0, z), new Vector3f(1, 0, z), new Vector3f(1, 1, z), new Vector3f(0, 1, z)}, new long[]{UVPair.pack(0, 0), UVPair.pack(1, 0), UVPair.pack(1, 1), UVPair.pack(0, 1)}, new Material(sprite));
    }
    public static final class MeshShapes {
        public static boolean opaque(TextureAtlasSprite s, float u, float v) { log("opaque", u, v); return !s.clear(Math.clamp((int) (u * s.dimension), 0, s.dimension - 1), Math.clamp((int) (v * s.dimension), 0, s.dimension - 1)); }
    }
    public static final class RenderedMesh {
        public interface Tex extends MeshTex {}
        public static class Sprite implements Tex {
            final TextureAtlasSprite sprite; Sprite(TextureAtlasSprite sp) { sprite = sp; }
            public boolean opaque(float u, float v) { return MeshShapes.opaque(sprite, u, v); }
            public boolean seeThrough() { return sprite.pattern != 0; }
            public double[] grid() { return new double[]{0, 1. / sprite.dimension, 0, 1. / sprite.dimension}; }
        }
        public static final class Window extends Sprite { Window(TextureAtlasSprite sp) { super(sp); } public boolean glass() { return true; } }
        public static final Tex GLASS_TEX = new Tex() { public boolean opaque(float u, float v) { return true; } public boolean seeThrough() { return false; } public boolean glass() { return true; } };
        public static Tex atlasSprite(TextureAtlasSprite sprite) { log("atlasSprite"); return new Sprite(sprite); }
        public static String texName(Tex t) { return t instanceof Window ? "window" : t instanceof Sprite ? "sprite" : "glass"; }
        public record PartKey(Object type, Class<?> code, List<Object> from, int n) {}
        public record Anchor(BlockPos be, PartKey key) {}
        public record Tri(double[] p, float[] uv, Tex tex, boolean oneSided, boolean moving, Anchor anchor, BlockPos block) implements MeshTri {
            public boolean meets(AABB b) {
                double x0 = Math.min(p[0], Math.min(p[3], p[6])), x1 = Math.max(p[0], Math.max(p[3], p[6]));
                double y0 = Math.min(p[1], Math.min(p[4], p[7])), y1 = Math.max(p[1], Math.max(p[4], p[7]));
                double z0 = Math.min(p[2], Math.min(p[5], p[8])), z1 = Math.max(p[2], Math.max(p[5], p[8]));
                return x1 >= b.minX && x0 <= b.maxX && y1 >= b.minY && y0 <= b.maxY && z1 >= b.minZ && z0 <= b.maxZ;
            }
        }
        public static List<Tri> within(ClientLevel l, AABB box) { log("within", box); return scene.renderer; }
        public static List<Tri> models(ClientLevel l, AABB around, BlockPos p, AABB cell, boolean[] reaches, Set<Tri> plain) { log("models", around, p, cell); reaches[0] = scene.reaches; plain.addAll(scene.models); return scene.models; }
    }
    public static final class AABB {
        public final double minX, minY, minZ, maxX, maxY, maxZ;
        public AABB(double x0, double y0, double z0, double x1, double y1, double z1) { minX = Math.min(x0, x1); minY = Math.min(y0, y1); minZ = Math.min(z0, z1); maxX = Math.max(x0, x1); maxY = Math.max(y0, y1); maxZ = Math.max(z0, z1); }
        public AABB(Vec3 a, Vec3 b) { this(a.x, a.y, a.z, b.x, b.y, b.z); }
        public AABB(BlockPos p) { this(p.x, p.y, p.z, p.x + 1, p.y + 1, p.z + 1); }
        public Vec3 getMinPosition() { return new Vec3(minX, minY, minZ); } public Vec3 getMaxPosition() { return new Vec3(maxX, maxY, maxZ); }
        public AABB inflate(double d) { return new AABB(minX - d, minY - d, minZ - d, maxX + d, maxY + d, maxZ + d); }
        public AABB move(BlockPos p) { return new AABB(minX + p.x, minY + p.y, minZ + p.z, maxX + p.x, maxY + p.y, maxZ + p.z); }
        public AABB minmax(AABB b) { return new AABB(Math.min(minX, b.minX), Math.min(minY, b.minY), Math.min(minZ, b.minZ), Math.max(maxX, b.maxX), Math.max(maxY, b.maxY), Math.max(maxZ, b.maxZ)); }
        public String toString() { return value(new double[]{minX, minY, minZ, maxX, maxY, maxZ}); }
    }
    public record Mask(int i, int j, int width, int height, boolean[] solid, double plane) {}
    public record Follow(RenderedMesh.Anchor anchor, Vector3d at, float[] mesh, int light) {}
    public record Hole(Vec3 at, Direction face, int turn, long born, int light, int kind, float size, double[] rect, Mask mask, double plane, boolean late, boolean cull, float[] mesh, boolean front, BlockPos block, BlockState state, boolean drawn, Follow follow, Vec3 hitAt, boolean machine, int shot) {}
    public static int kind(BlockState s, BulletConfig c) { log("kind", s, c.onImpact != null); return s.glass ? 1 : 2; }
    public static int variant(int turn) { log("variant", turn); return turn | Rng.shot(scene.shot).nextInt(4) << HoleDecals.VARIANT_SHIFT; }
    public static long born() { log("born"); return 123456; }
    public static boolean hitboxOnly(BlockState s) { log("hitboxOnly", s); return s.hitbox; }
    public static boolean glassLike(BlockState s) { log("glassLike", s); return s.glass; }
    public static boolean translucent(BlockState s) { log("translucent", s); return s.translucent; }
    public static boolean seeThrough(TextureAtlasSprite sp) { log("seeThrough"); return sp.pattern != 0; }
    public static Map<BakedQuad, Boolean> drawnQuads(ClientLevel l, BlockPos p, BlockState st) { log("drawnQuads", p, st); Map<BakedQuad, Boolean> out = new LinkedHashMap<>(); if (p.equals(scene.pos) || scene.index % 10 == 0) for (BakedQuad q : scene.quads) out.put(q, !p.equals(scene.pos) || !scene.hidden); return out; }
    public static List<BakedQuad> quadsOf(ClientLevel l, BlockPos p, Map<BlockPos, List<BakedQuad>> cache, Direction.Axis axis) { return cache.computeIfAbsent(p.immutable(), at -> { log("quadsOf", at, axis); l.getBlockState(at); return at.equals(scene.pos) || scene.index % 10 == 0 ? scene.quads : List.of(); }); }
    public static void addMade(Hole h) { scene.holes.add(h); log("addMade", h); }
    public static void trimHoles() { log("trim"); }

    // The 26.2 staff is copied into this fixture by the test maintenance script. It uses only the fake API above.
    public static final class Staff implements HoleMaker.Staff<ClientLevel, BlockPos, BlockState, BakedQuad, RenderedMesh.Tri> {
        public float coordinate(BakedQuad q, int corner, int axis) { return q.position(corner).get(axis); }
        public float u(BakedQuad q, int corner) { return UVPair.unpackU(q.packedUV(corner)); }
        public float v(BakedQuad q, int corner) { return UVPair.unpackV(q.packedUV(corner)); }
        public float u0(BakedQuad q) { return q.materialInfo().sprite().getU0(); }
        public float u1(BakedQuad q) { return q.materialInfo().sprite().getU1(); }
        public float v0(BakedQuad q) { return q.materialInfo().sprite().getV0(); }
        public float v1(BakedQuad q) { return q.materialInfo().sprite().getV1(); }
        public int width(BakedQuad q) { return q.materialInfo().sprite().contents().width(); }
        public int height(BakedQuad q) { return q.materialInfo().sprite().contents().height(); }
        public boolean transparent(BakedQuad q, int x, int y) { return q.materialInfo().sprite().contents().isTransparent(0, x, y); }
        public boolean opaque(BakedQuad q, float u, float v) { return MeshShapes.opaque(q.materialInfo().sprite(), u, v); }
        public boolean seeThrough(BakedQuad q) { return HoleMakingContract.seeThrough(q.materialInfo().sprite()); }
        public int axis(Object face) { return ((Direction) face).getAxis().ordinal(); }
        public int step(Object face) { return ((Direction) face).getAxisDirection().getStep(); }
        public Object[] directions() { return Direction.values(); }
        public Object face(Object hit) { return ((BlockHitResult) hit).getDirection(); }
        public BlockPos block(Object hit) { return ((BlockHitResult) hit).getBlockPos(); }
        public Object location(Object hit) { return ((BlockHitResult) hit).getLocation(); }
        public Object hit(Object point, Object face, BlockPos block, boolean inside) { return new BlockHitResult((Vec3) point, (Direction) face, block, inside); }
        public double coordinate(Object p, int axis) { return comp((Vec3) p, axis); }
        public Object point(double x, double y, double z) { return new Vec3(x, y, z); }
        public Object zero() { return Vec3.ZERO; }
        public int blockCoordinate(BlockPos p, int axis) { return axis == 0 ? p.getX() : axis == 1 ? p.getY() : p.getZ(); }
        public BlockPos block(int x, int y, int z) { return new BlockPos(x, y, z); }
        public BlockPos relative(BlockPos p, Object face) { return p.relative((Direction) face); }
        public BlockState state(ClientLevel l, BlockPos p) { return l.getBlockState(p); }
        public boolean hitboxOnly(BlockState st) { return HoleMakingContract.hitboxOnly(st); }
        public List<BakedQuad> quads(ClientLevel l, BlockPos p, Map<BlockPos, List<BakedQuad>> cache, int axis) { return quadsOf(l, p, cache, axis == 0 ? Direction.Axis.X : axis == 1 ? Direction.Axis.Y : Direction.Axis.Z); }
        public Object noPixels() { return NO_PIXELS; }
        public Object mask(int i, int j, int w, int h, boolean[] solid, double plane) { return new Mask(i, j, w, h, solid, plane); }
        public Object bounds(ClientLevel l, BlockPos p) { return HoleMakingContract.bounds(l, p); }
        public double bound(Object box, boolean max, int axis) { return comp(max ? ((AABB) box).getMaxPosition() : ((AABB) box).getMinPosition(), axis); }
        public boolean empty(ClientLevel l, BlockPos p) { return l.getBlockState(p).getCollisionShape(l, p).isEmpty(); }
        public boolean full(BlockState st, ClientLevel l, BlockPos p) { return st.isCollisionShapeFullBlock(l, p); }
        public boolean debug() { return scene.debug; }
        public void debugHit(ClientLevel level, Object object, Object direction) {
            BlockHitResult hit = (BlockHitResult) object;
            Vec3 dir = (Vec3) direction;
            BlockState hs = level.getBlockState(hit.getBlockPos());
            HoleMakingContract.dbg("HIT {} {} face={} at={} inside={} dir={} shape={} structureCells={} hitboxOnly={}", hit.getBlockPos(), PassableClip.key(hs), hit.getDirection(),
                    HoleMakingContract.v(hit.getLocation()), hit.isInside(), HoleMakingContract.v(dir), PassableClip.shape(hs) != null, Structures.cells(level, hit.getBlockPos(), hs) != null, hitboxOnly(hs));
        }
        public void dbg(String format, Object... args) { if (scene.debug) HoleMakingContract.dbg(format, args); }
        public long nanoTime() { return Clock.nanoTime(); }
        public long born() { return HoleMakingContract.born(); }
        public long[] shape(BlockState st) { return PassableClip.shape(st); }
        public boolean shell(BlockState st) { return PassableClip.shell(st); }
        public BlockState ruleState(ClientLevel l, BlockPos p, BlockState st) { return Cells.ruleState(l, p, st); }
        public boolean scorch(Object config) { return ((BulletConfig) config).onImpact != null; }
        public float holeScale(Object config) { return ExplosiveAmmo.holeScale((BulletConfig) config); }
        public int kind(BlockState st, Object config) { return HoleMakingContract.kind(st, (BulletConfig) config); }
        public float holeSize() { return Config.holeSize; }
        public float scorchSize() { return Config.scorchSize; }
        public float fragScale() { return scene.frag; }
        public float waterHole() { return scene.water; }
        public int shot() { return scene.shot; }
        public Object scratch() { return scene.scratch; }
        public int scratchKind(BlockState st) { return Decals.scratch(BulletRules.decal(st).scratch()); }
        public int variant(int turn) { return HoleMakingContract.variant(turn); }
        public int light(ClientLevel l, BlockPos p) { return LightCoordsUtil.getLightCoords(l, p); }
        public boolean glassLike(BlockState st) { return HoleMakingContract.glassLike(st); }
        public boolean translucent(BlockState st) { return HoleMakingContract.translucent(st); }
        public BlockPos immutable(BlockPos p) { return p.immutable(); }
        public BlockPos offset(BlockPos p, int x, int y, int z) { return p.offset(x, y, z); }
        public BlockPos containing(double x, double y, double z) { return BlockPos.containing(x, y, z); }
        public boolean model(BlockState st) { return st.getRenderShape() == RenderShape.MODEL; }
        public Map<BakedQuad, Boolean> drawnQuads(ClientLevel l, BlockPos p, BlockState st) { return HoleMakingContract.drawnQuads(l, p, st); }
        public MeshTex texture(BakedQuad q) { return RenderedMesh.atlasSprite(q.materialInfo().sprite()); }
        public RenderedMesh.Tri triangle(double[] points, float[] uv, MeshTex tex) { return new RenderedMesh.Tri(points, uv, (RenderedMesh.Tex) tex, true, false, null, null); }
        public Object cell(BlockPos p) { return new AABB(p); }
        public Object box(Object a, Object b) { return new AABB((Vec3) a, (Vec3) b); }
        public Object box(double x0, double y0, double z0, double x1, double y1, double z1) { return new AABB(x0, y0, z0, x1, y1, z1); }
        public Object inflate(Object b, double by) { return ((AABB) b).inflate(by); }
        public Object union(Object a, Object b) { return ((AABB) a).minmax((AABB) b); }
        public boolean meets(RenderedMesh.Tri t, Object box) { return t.meets((AABB) box); }
        public List<RenderedMesh.Tri> within(ClientLevel l, Object box) { return RenderedMesh.within(l, (AABB) box); }
        public List<RenderedMesh.Tri> models(ClientLevel l, Object around, BlockPos p, Object cell, boolean[] reaches, java.util.Set<RenderedMesh.Tri> plain) { return RenderedMesh.models(l, (AABB) around, p, (AABB) cell, reaches, plain); }
        public BlockPos triBlock(RenderedMesh.Tri t) { return t.block(); }
        public boolean anchored(RenderedMesh.Tri t) { return t.anchor() != null; }
        public Object owner(RenderedMesh.Tri t) { return t.anchor() != null ? List.of(t.anchor().be(), t.anchor().key()) : t.block() != null ? t.block() : ""; }
        public boolean moving(RenderedMesh.Tri t) { return t.moving(); }
        public boolean window(MeshTex tex) { return tex instanceof RenderedMesh.Window; }
        public boolean windows() { return MachineGlass.on(); }
        public RenderedMesh.Tri whole(RenderedMesh.Tri t) { return new RenderedMesh.Tri(t.p(), t.uv(), RenderedMesh.GLASS_TEX, t.oneSided(), t.moving(), t.anchor(), t.block()); }
        public void metWindow(boolean value) { scene.metWindow = value; }
        public boolean metWindow() { return scene.metWindow; }
        public BlockState glass() { return Blocks.GLASS.defaultBlockState(); }
        public Object follow(RenderedMesh.Tri t, Vector3d at, float[] mesh, int light) { return new Follow(t.anchor(), at, mesh, light); }
        public String texName(MeshTex tex) { if (!scene.debug) throw new AssertionError("eager debug string"); return RenderedMesh.texName((RenderedMesh.Tex) tex); }
        public String partName(RenderedMesh.Tri t) { return t.anchor() == null ? "-" : t.anchor().key().code().getSimpleName() + "#" + t.anchor().key().n(); }
        public double maskPlane(Object mask) { return ((Mask) mask).plane(); }
        public boolean[] maskSolid(Object mask) { return ((Mask) mask).solid(); }
        public void addMade(Object at, Object face, int turn, long born, int light, int kind, float size, double[] rect,
                Object mask, double plane, boolean late, boolean cull, float[] mesh, boolean front, BlockPos block, BlockState state,
                boolean drawn, Object follow, Object hitAt, boolean machine, int shot) {
            HoleMakingContract.addMade(new Hole((Vec3) at, (Direction) face, turn, born, light, kind, size, rect, (Mask) mask, plane,
                    late, cull, mesh, front, block, state, drawn, (Follow) follow, (Vec3) hitAt, machine, shot));
        }
        public void trim() { trimHoles(); }
        public String namespace(BlockState st) { return BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace(); }
        public boolean air(BlockState st) { return st.isAir(); }
        public BlockPos mutable() { return new BlockPos.MutableBlockPos(); }
        public void set(BlockPos p, int x, int y, int z) { ((BlockPos.MutableBlockPos) p).set(x, y, z); }
        public void slow(ClientLevel level, BlockPos pos, long took, long renderers, long models, long hit, long pieces, long hide,
                long shade, long cells, long meshesStarted, int tris, int near, int count, int polys) {
            GunFeel.LOGGER.info("Bullet hole on {} took {} ms: renderers {}, block models {}, hit point {}, pieces {}, hidden test {}, shadow {}, cells {}, meshes {} ({} triangles, {} near, {} pieces, {} polygons)",
                    level.getBlockState(pos), took / 1_000_000L, ms(renderers), ms(models), ms(hit), ms(pieces), ms(hide), ms(shade),
                    ms(cells), ms(Clock.nanoTime() - meshesStarted), tris, near, count, polys);
        }
    }

    public static double comp(Vec3 p, int axis) { return axis == 0 ? p.x : axis == 1 ? p.y : p.z; }
    public static String v(Vec3 p) { return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.x, p.y, p.z); }
    public static String ms(long ns) { return String.format(java.util.Locale.ROOT, "%.1f", ns / 1e6); }
    public static AABB bounds(ClientLevel level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
    }

    private Object run(int operation) {
        return switch (operation) {
            case 0 -> { MAKER.makeHole(scene.level, scene.hit, scene.config, scene.dir); yield null; }
            case 1 -> { MAKER.meshHole(scene.level, scene.hit, scene.config, scene.dir); yield null; }
            case 2 -> MAKER.drawnHole(scene.level, scene.hit, scene.config, scene.dir);
            case 3 -> FACES.faceRect(scene.level, scene.pos, scene.hit.getDirection(), STAFF);
            case 4 -> FACES.mask(scene.level, scene.hit, .2F, new double[]{0, 1, 0, 1}, STAFF);
            case 5 -> FACES.alongRay(scene.level, scene.hit, scene.dir, new HashMap<>(), STAFF);
            case 6 -> MAKER.throughMachine(scene.level, scene.hit.getLocation(), scene.dir, scene.state);
            case 7 -> {
                List<RenderedMesh.Tri> tris = new ArrayList<>(scene.renderer); tris.addAll(scene.models);
                Set<RenderedMesh.Tri> plain = Collections.newSetFromMap(new IdentityHashMap<>()); plain.addAll(scene.models);
                Vector3d d = new Vector3d(scene.dir.x, scene.dir.y, scene.dir.z);
                Vector3d o = new Vector3d(scene.hit.getLocation().x, scene.hit.getLocation().y, scene.hit.getLocation().z).sub(d);
                MAKER.debugCandidates(tris, plain, o, d, 2, scene.state.shape, scene.pos, !scene.renderer.isEmpty(), scene.reaches,
                        tris.isEmpty() ? null : tris.get(0), 1);
                yield null;
            }
            default -> throw new AssertionError(operation);
        };
    }

    @Test public void randomScenesPreserveEveryCallAndBit() {
        Random seeds = new Random(0x4b35484f4c4553L);
        Set<String> covered = new HashSet<>();
        int made = 0;
        for (int i = 0; i < 1600; i++) {
            scene = new Scene(i, seeds.nextLong());
            Config.holeSize = scene.size; Config.scorchSize = scene.scorch;
            for (int op = 0; op < 8; op++) {
                scene.reset(); Object expected = oldRun(op, scene);
                double next = Rng.shot(scene.shot).nextDouble();
                List<String> calls = new ArrayList<>(scene.log);
                String holes = value(scene.holes), result = value(expected);
                boolean window = scene.metWindow;
                made += scene.holes.size();
                if (op == 5 && expected == null) covered.add("alongRay null");
                if (expected == NO_PIXELS) covered.add("NO_PIXELS");
                if (expected instanceof Mask m && m != NO_PIXELS) {
                    boolean all = true; for (boolean solid : m.solid) all &= solid;
                    covered.add(all ? "all pixels" : "partial pixels");
                }
                if (scene.holes.size() > 1) covered.add("several groups");
                for (Hole h : scene.holes) {
                    covered.add(h.mesh == null ? "ordinary" : "mesh");
                    if (h.follow != null) covered.add("anchor");
                    if (h.front) covered.add("front");
                    if (h.late) covered.add("late");
                    if (h.machine) covered.add("renderer");
                    if (!h.block.equals(scene.pos)) covered.add("elsewhere");
                }
                scene.reset(); Object actual = run(op);
                assertEquals(calls, scene.log, "journal scene=" + i + " operation=" + op);
                assertEquals(result, value(actual), "result scene=" + i + " operation=" + op);
                if (expected == NO_PIXELS) assertSame(NO_PIXELS, actual, "the sentinel must be shared");
                assertEquals(holes, value(scene.holes), "holes scene=" + i + " operation=" + op);
                assertEquals(window, scene.metWindow, "window scene=" + i);
                assertEquals(value(next), value(Rng.shot(scene.shot).nextDouble()), "Rng scene=" + i);
            }
        }
        assertTrue(made > 500, "the corpus must actually produce holes");
        Set<String> required = Set.of("alongRay null", "NO_PIXELS", "all pixels", "partial pixels", "several groups", "ordinary", "mesh", "anchor", "front", "late", "renderer", "elsewhere");
        Set<String> missing = new TreeSet<>(required); missing.removeAll(covered);
        assertTrue(missing.isEmpty(), "missing paths: " + missing);
    }

    @Test public void quadGeometryPreservesDegeneracyEdgesNaNAndFloatOffsets() {
        scene = new Scene(3, 5151);
        Random r = new Random(0x45);
        for (int i = 0; i < 1800; i++) {
            TextureAtlasSprite sprite = new TextureAtlasSprite(i % 4, 16, i % 29 == 0);
            float x = r.nextFloat() * 4 - 2, y = r.nextFloat() * 4 - 2, z = r.nextFloat() * 4 - 2;
            float a = i % 7 == 0 ? 0 : r.nextFloat(), b = i % 11 == 0 ? 0 : r.nextFloat();
            Vector3fc[] p = switch (i % 6) {
                case 0 -> new Vector3fc[]{new Vector3f(x, y, z), new Vector3f(x + a, y, z + a), new Vector3f(x + a, y + b, z + a), new Vector3f(x, y + b, z)};
                case 1 -> new Vector3fc[]{new Vector3f(x, y, z), new Vector3f(x, y, z), new Vector3f(x, y, z), new Vector3f(x, y, z)};
                case 2 -> new Vector3fc[]{new Vector3f(Float.NaN, y, z), new Vector3f(x, y, z), new Vector3f(x + a, y + b, z), new Vector3f(x, y + b, z)};
                case 3 -> new Vector3fc[]{new Vector3f(x, y, z), new Vector3f(x + a, y, z), new Vector3f(x + a, y, z), new Vector3f(x, y + b, z)};
                default -> new Vector3fc[]{new Vector3f(x, y, z), new Vector3f(x + a, y, z), new Vector3f(x + a, y + b, z), new Vector3f(x, y + b, z)};
            };
            float u0 = r.nextFloat(), v0 = r.nextFloat(), u1 = r.nextFloat(), v1 = r.nextFloat();
            BakedQuad q = new BakedQuad(p, new long[]{UVPair.pack(u0, v0), UVPair.pack(u1, v0), UVPair.pack(u1, v1), UVPair.pack(u0, v1)}, new Material(sprite));
            Vector3d point = i % 3 == 0 ? new Vector3d(p[0].x(), p[0].y(), p[0].z()) : new Vector3d(p[0]).add(new Vector3d(p[2])).mul(.5);
            if (i % 31 == 0) point.x = Double.NaN;
            for (int axis = 0; axis < 3; axis++) {
                int[] axes = HoleFaces.axes(axis);
                double lu = point.get(axes[0]), lv = point.get(axes[1]);
                for (int op = 0; op < 5; op++) {
                    scene.reset(); Object expected = oldGeometry(op, q, point, axes, lu, lv);
                    String expectedValue = value(expected); List<String> calls = new ArrayList<>(scene.log);
                    scene.reset();
                    Object actual = switch (op) {
                        case 0 -> FACES.normalOf(q);
                        case 1 -> FACES.onQuad(q, point, 0, 0, 0);
                        case 2 -> FACES.sample(q, axes, lu, lv);
                        case 3 -> FACES.outline(q, new int[]{1, -1, 0});
                        case 4 -> FACES.shows(List.of(q), axis, 1, axes, lu, lv);
                        default -> throw new AssertionError(op);
                    };
                    assertEquals(expectedValue, value(actual), "geometry=" + op + " scene=" + i + " axis=" + axis);
                    assertEquals(calls, scene.log, "geometry journal=" + op + " scene=" + i);
                }
            }
        }
    }
}
