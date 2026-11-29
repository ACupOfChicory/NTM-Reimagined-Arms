package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ModelSurfaceSameTest {
    final BooleanSupplier savedSetting = MachineGlass.setting;

    @AfterEach
    void restore() {
        MachineGlass.setting = savedSetting;
    }

    enum Rotation { NONE, CLOCKWISE_90, CLOCKWISE_180, COUNTERCLOCKWISE_90 }

    record BlockPos(int x, int y, int z) {
        static final BlockPos ZERO = new BlockPos(0, 0, 0);
        int getX() { return x; }
        int getY() { return y; }
        int getZ() { return z; }
    }

    record Vec3(double x, double y, double z) {
        static double lastScale;
        Vec3 subtract(Vec3 vec) { return this.subtract(vec.x, vec.y, vec.z); }
        Vec3 subtract(double x, double y, double z) { return this.add(-x, -y, -z); }
        Vec3 add(Vec3 vec) { return this.add(vec.x, vec.y, vec.z); }
        Vec3 add(double x, double y, double z) { return new Vec3(this.x + x, this.y + y, this.z + z); }
        Vec3 scale(double scale) {
            lastScale = scale;
            return this.multiply(scale, scale, scale);
        }
        Vec3 multiply(double xScale, double yScale, double zScale) {
            return new Vec3(this.x * xScale, this.y * yScale, this.z * zScale);
        }
    }

    enum Direction {
        DOWN(0, -1, 0), UP(0, 1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);
        enum Axis { X, Y, Z }
        enum AxisDirection { POSITIVE, NEGATIVE }
        final BlockPos normal;
        static final Direction[] VALUES = values();
        static double lastX, lastY, lastZ;
        Direction(int x, int y, int z) { normal = new BlockPos(x, y, z); }
        static Direction fromAxisAndDirection(Axis axis, AxisDirection sign) {
            return switch (axis) {
                case X -> sign == AxisDirection.POSITIVE ? EAST : WEST;
                case Y -> sign == AxisDirection.POSITIVE ? UP : DOWN;
                case Z -> sign == AxisDirection.POSITIVE ? SOUTH : NORTH;
            };
        }
        public static Direction getApproximateNearest(double dx, double dy, double dz) {
            lastX = dx; lastY = dy; lastZ = dz;
            return getApproximateNearest((float)dx, (float)dy, (float)dz);
        }
        public static Direction getApproximateNearest(float dx, float dy, float dz) {
            Direction result = NORTH;
            float highestDot = Float.MIN_VALUE;

            for (Direction direction : VALUES) {
                float dot = dx * direction.normal.getX() + dy * direction.normal.getY() + dz * direction.normal.getZ();
                if (dot > highestDot) {
                    highestDot = dot;
                    result = direction;
                }
            }

            return result;
        }
    }

    static class BlockHitResult {
        final Vec3 location;
        final Direction direction;
        final BlockPos pos;
        final boolean inside;
        BlockHitResult(Vec3 at, Direction face, BlockPos pos, boolean inside) {
            location = at; direction = face; this.pos = pos; this.inside = inside;
        }
        Vec3 getLocation() { return location; }
        Direction getDirection() { return direction; }
        BlockPos getBlockPos() { return pos; }
        boolean isInside() { return inside; }
    }

    static final class Structures {
        public static int[] turn(int x, int z, Rotation r) {
            return switch (r) {
                case CLOCKWISE_90 -> new int[] {15 - z, x};
                case CLOCKWISE_180 -> new int[] {15 - x, 15 - z};
                case COUNTERCLOCKWISE_90 -> new int[] {z, 15 - x};
                default -> new int[] {x, z};
            };
        }
    }

    static final class Old extends ModelSurfaceBase {
        private Old() {
        }

        // a bullet met a machine's window: it pierces it as glass (PassableClip)
        static final class GlassHit extends BlockHitResult {
            GlassHit(Vec3 at, Direction face, BlockPos pos) {
                super(at, face, pos, false);
            }
        }

        static Face local(Face face, BlockPos pos, Rotation rotation) {
            double[] p = face.p().clone();
            for (int i = 0; i < 9; i += 3) {
                double x = p[i] - pos.getX(), z = p[i + 2] - pos.getZ();
                p[i] = switch (rotation) {
                    case CLOCKWISE_90 -> 1 - z;
                    case CLOCKWISE_180 -> 1 - x;
                    case COUNTERCLOCKWISE_90 -> z;
                    default -> x;
                };
                p[i + 1] -= pos.getY();
                p[i + 2] = switch (rotation) {
                    case CLOCKWISE_90 -> x;
                    case CLOCKWISE_180 -> 1 - z;
                    case COUNTERCLOCKWISE_90 -> 1 - x;
                    default -> z;
                };
            }
            return new Face(p, face.uv(), face.width(), face.height(), face.alpha(), face.glass());
        }

        static long[] rotate(long[] shape, Rotation rotation) {
            long[] out = new long[65];
            out[64] = shape[64];
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int[] n = Structures.turn(x, z, rotation);
                for (int y = 0; y < 16; y++) if (ShapeCells.cell(shape, x, y, z)) {
                    int k = n[0] + 16 * (y + 16 * n[1]);
                    out[k >> 6] |= 1L << (k & 63);
                }
            }
            return present(shape) ? attach(out, faces(shape).stream().map(f -> local(f, BlockPos.ZERO, rotation)).toList()) : out;
        }

        static boolean overlaps(Face f, BlockPos pos) {
            for (int axis = 0; axis < 3; axis++) {
                double min = Math.min(f.p()[axis], Math.min(f.p()[axis + 3], f.p()[axis + 6]));
                double max = Math.max(f.p()[axis], Math.max(f.p()[axis + 3], f.p()[axis + 6]));
                double lo = axis == 0 ? pos.getX() : axis == 1 ? pos.getY() : pos.getZ();
                if (max < lo - 1e-7 || min > lo + 1 + 1e-7) return false;
            }
            return true;
        }

        // Снаружи луч встречает лицевую грань. Выход через обратную грань задаёт толщину закрытой детали.
        // Для открытых двусторонних плоскостей остаётся толщина клетки.
        static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving) {
            return hit(shape, pos, from, to, leaving, false);
        }

        static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving, boolean withinCell) {
            return hit(shape, pos, from, to, leaving, withinCell, 0);
        }

        // hidden: the block's sides (bit Direction.ordinal) its neighbours hide, as the game leaves them undrawn
        // (Block.shouldRenderFace: the end of a bar against the next bar). A face lying in such a side meets nothing:
        // there is no pixel there, the bullet goes on into the neighbour's part, as holes are not put on it (Tracers)
        static @Nullable BlockHitResult hit(long[] shape, BlockPos pos, Vec3 from, Vec3 to, boolean leaving, boolean withinCell, int hidden) {
            Vec3 o = from.subtract(pos.getX(), pos.getY(), pos.getZ()), d = to.subtract(from);
            double best = Double.POSITIVE_INFINITY;
            Direction face = null;
            boolean metGlass = false;
            int windows = -1; // asked of the server's settings only when a window is there
            int at = 66;
            for (int i = 0; i < shape[65]; i++) {
                double ax = number(shape, at), ay = number(shape, at + 1), az = number(shape, at + 2);
                double ex = number(shape, at + 3) - ax, ey = number(shape, at + 4) - ay, ez = number(shape, at + 5) - az;
                double fx = number(shape, at + 6) - ax, fy = number(shape, at + 7) - ay, fz = number(shape, at + 8) - az;
                double nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
                double facing = nx * d.x + ny * d.y + nz * d.z;
                int w = width(shape[at + 15]), h = (int) shape[at + 15];
                boolean glass = (shape[at + 15] & GLASS) != 0;
                if (glass && !leaving && windows < 0) windows = MachineGlass.on() ? 1 : 0;
                if ((!glass || !leaving && windows == 1) && (leaving ? facing > 1e-12 : facing < -1e-12) && !(hidden != 0 && inSide(shape, at, hidden))) {
                    double px = d.y * fz - d.z * fy, py = d.z * fx - d.x * fz, pz = d.x * fy - d.y * fx;
                    double det = ex * px + ey * py + ez * pz;
                    double sx = o.x - ax, sy = o.y - ay, sz = o.z - az;
                    double b = (sx * px + sy * py + sz * pz) / det;
                    double qx = sy * ez - sz * ey, qy = sz * ex - sx * ez, qz = sx * ey - sy * ex;
                    double c = (d.x * qx + d.y * qy + d.z * qz) / det;
                    double t = (fx * qx + fy * qy + fz * qz) / det;
                    if (b >= -1e-8 && c >= -1e-8 && b + c <= 1 + 1e-8 && t > 1e-8 && t <= 1 && t < best) {
                        double a = 1 - b - c;
                        int u = Math.clamp((int) Math.floor(a * number(shape, at + 9) + b * number(shape, at + 11) + c * number(shape, at + 13)), 0, w - 1);
                        int v = Math.clamp((int) Math.floor(a * number(shape, at + 10) + b * number(shape, at + 12) + c * number(shape, at + 14)), 0, h - 1);
                        int pixel = u + w * v;
                        Vec3 point = o.add(d.scale(t));
                        boolean inside = !withinCell || point.x >= -1e-7 && point.x <= 1 + 1e-7
                                && point.y >= -1e-7 && point.y <= 1 + 1e-7 && point.z >= -1e-7 && point.z <= 1 + 1e-7;
                        if (inside && (shape[at + 16 + (pixel >> 6)] >>> (pixel & 63) & 1L) != 0) {
                            best = t;
                            face = Direction.getApproximateNearest(nx, ny, nz);
                            metGlass = glass;
                        }
                    }
                }
                at += 16 + (w * h + 63) / 64;
            }
            if (face == null) return null;
            return metGlass ? new GlassHit(from.add(d.scale(best)), face, pos) : new BlockHitResult(from.add(d.scale(best)), face, pos, false);
        }

        // the face at `at` lies in one of the block's sides in `sides` (bit Direction.ordinal)
        static boolean inSide(long[] shape, int at, int sides) {
            for (int axis = 0; axis < 3; axis++) {
                double a = number(shape, at + axis), b = number(shape, at + 3 + axis), c = number(shape, at + 6 + axis);
                if (Math.max(a, Math.max(b, c)) - Math.min(a, Math.min(b, c)) > 1e-6) continue;
                Direction.Axis ax = Direction.Axis.values()[axis];
                if (Math.abs(a - 1) < 1e-6 && (sides >> Direction.fromAxisAndDirection(ax, Direction.AxisDirection.POSITIVE).ordinal() & 1) != 0) return true;
                if (Math.abs(a) < 1e-6 && (sides >> Direction.fromAxisAndDirection(ax, Direction.AxisDirection.NEGATIVE).ordinal() & 1) != 0) return true;
            }
            return false;
        }
    }

    static void same(double a, double b) {
        assertEquals(Double.doubleToRawLongBits(a), Double.doubleToRawLongBits(b), () -> a + " != " + b);
    }

    static void same(double[] a, double[] b) {
        assertEquals(a.length, b.length);
        for (int i = 0; i < a.length; i++) same(a[i], b[i]);
    }

    static void same(ModelSurfaceBase.Face a, ModelSurfaceBase.Face b) {
        same(a.p(), b.p());
        same(a.uv(), b.uv());
        assertEquals(a.width(), b.width());
        assertEquals(a.height(), b.height());
        assertArrayEquals(a.alpha(), b.alpha());
        assertEquals(a.glass(), b.glass());
    }

    static final double[] EDGE = {-1e-6, -1e-7, -1e-8, -0.0, 0.0, 1e-8, 1e-7, 1e-6,
            1 - 1e-6, 1 - 1e-7, 1, 1 + 1e-7, 1 + 1e-6};
    static double coordinate(Random r) {
        return r.nextInt(3) == 0 ? EDGE[r.nextInt(EDGE.length)] : r.nextDouble(-1, 2);
    }

    static long[] shape(Random r) {
        List<ModelSurfaceBase.Face> faces = new ArrayList<>();
        int count = r.nextInt(1, 13);
        for (int i = 0; i < count; i++) {
            double[] p = new double[9], uv = new double[6];
            for (int j = 0; j < p.length; j++) p[j] = coordinate(r);
            for (int j = 0; j < uv.length; j++) uv[j] = r.nextDouble(-8, 16);
            int axis = r.nextInt(3);
            if (r.nextBoolean()) {
                double plane = coordinate(r);
                for (int j = 0; j < 9; j += 3) p[j + axis] = plane;
            }
            if (r.nextInt(8) == 0) System.arraycopy(p, 0, p, 3, 3);
            int w = r.nextInt(1, 9), h = r.nextInt(1, 9);
            long[] alpha = {r.nextInt(4) == 0 ? -1L : r.nextLong()};
            faces.add(new ModelSurfaceBase.Face(p, uv, w, h, alpha, r.nextBoolean()));
        }
        long[] cells = new long[65];
        for (int i = 0; i < cells.length; i++) cells[i] = r.nextLong();
        return ModelSurfaceBase.attach(cells, faces);
    }

    static Vec3[] ray(Random r, long[] shape, BlockPos pos, int sample) {
        Vec3 from, to;
        if (sample % 3 != 0) {
            double[] p = ModelSurfaceBase.faces(shape).get(0).p();
            double b = r.nextDouble(), c = r.nextDouble() * (1 - b), a = 1 - b - c;
            double x = a * p[0] + b * p[3] + c * p[6];
            double y = a * p[1] + b * p[4] + c * p[7];
            double z = a * p[2] + b * p[5] + c * p[8];
            double dx = r.nextDouble(-2, 2), dy = r.nextDouble(-2, 2), dz = r.nextDouble(-2, 2);
            double t = switch (sample % 11) { case 0 -> 0; case 1 -> 1; case 2 -> 1e-8; default -> .5; };
            from = new Vec3(pos.getX() + x - dx * t, pos.getY() + y - dy * t, pos.getZ() + z - dz * t);
            to = new Vec3(from.x + dx, from.y + dy, from.z + dz);
        } else {
            from = new Vec3(pos.getX() + coordinate(r), pos.getY() + coordinate(r), pos.getZ() + coordinate(r));
            to = new Vec3(pos.getX() + coordinate(r), pos.getY() + coordinate(r), pos.getZ() + coordinate(r));
        }
        return new Vec3[] {from, to};
    }

    static ModelSurfaceBase.Hit checkRay(long[] shape, BlockPos pos, Vec3 from, Vec3 to,
            boolean leaving, boolean withinCell, int hidden, boolean windows) {
        int[] reads = {0};
        MachineGlass.setting = () -> { reads[0]++; return windows; };
        BlockHitResult old = Old.hit(shape, pos, from, to, leaving, withinCell, hidden);
        int oldReads = reads[0];
        double best = Vec3.lastScale, nx = Direction.lastX, ny = Direction.lastY, nz = Direction.lastZ;
        reads[0] = 0;
        double ox = from.x - pos.getX(), oy = from.y - pos.getY(), oz = from.z - pos.getZ();
        Vec3 d = to.subtract(from);
        var now = ModelSurfaceBase.hit(shape, ox, oy, oz, d.x, d.y, d.z, leaving, withinCell, hidden);
        assertEquals(oldReads, reads[0]);
        assertTrue(reads[0] <= 1);
        if (leaving) assertEquals(0, reads[0]);
        if (old == null) {
            assertNull(now);
        } else {
            assertNotNull(now);
            same(best, now.best());
            same(nx, now.nx()); same(ny, now.ny()); same(nz, now.nz());
            assertEquals(old instanceof Old.GlassHit, now.metGlass());
            assertEquals(old.getDirection(), Direction.getApproximateNearest(now.nx(), now.ny(), now.nz()));
            Vec3 point = from.add(d.scale(now.best()));
            same(old.getLocation().x, point.x); same(old.getLocation().y, point.y); same(old.getLocation().z, point.z);
        }
        return now;
    }

    @Test
    void boundariesAndLazyWindows() {
        double[] planes = {-1e-6, Math.nextDown(-1e-6), Math.nextUp(-1e-6),
                -1e-7, Math.nextDown(-1e-7), Math.nextUp(-1e-7), -0.0, 0.0,
                1e-7, 1e-6, 1 - 1e-6, Math.nextDown(1 - 1e-6), Math.nextUp(1 - 1e-6),
                1, 1 + 1e-7, Math.nextDown(1 + 1e-7), Math.nextUp(1 + 1e-7),
                1 + 1e-6, Math.nextDown(1 + 1e-6), Math.nextUp(1 + 1e-6)};
        for (int axis = 0; axis < 3; axis++) for (double plane : planes) for (int variant = 0; variant < 4; variant++) {
            double[] p = {plane, -.5, -.5, plane, -.5, 1.5, plane, 1.5, -.5};
            double[] rotated = new double[9];
            for (int i = 0; i < 9; i += 3) for (int j = 0; j < 3; j++) rotated[i + (j + axis) % 3] = p[i + j];
            if ((variant & 2) != 0) System.arraycopy(rotated, 0, rotated, 3, 3);
            var f = new ModelSurfaceBase.Face(rotated, new double[] {-1, 8, 8, -1, 4, 4}, 8, 8, new long[] {-1L}, (variant & 1) != 0);
            long[] shape = ModelSurfaceBase.attach(new long[65], List.of(f, f));
            same(Old.local(f, BlockPos.ZERO, Rotation.NONE), ModelSurfaceBase.local(f, 0, 0, 0, 0));
            assertEquals(Old.overlaps(f, BlockPos.ZERO), ModelSurfaceBase.overlaps(f, 0, 0, 0));
            double[] start = {.25, .25, .25}, end = {.25, .25, .25};
            start[axis] = plane - .5; end[axis] = plane + .5;
            Vec3 from = new Vec3(start[0], start[1], start[2]), to = new Vec3(end[0], end[1], end[2]);
            for (int sides = 0; sides < 64; sides++) {
                assertEquals(Old.inSide(shape, 66, sides), ModelSurfaceBase.inSide(shape, 66, sides));
                for (int flags = 0; flags < 8; flags++) {
                    boolean leaving = (flags & 1) != 0, withinCell = (flags & 2) != 0, windows = (flags & 4) != 0;
                    checkRay(shape, BlockPos.ZERO, from, to, leaving, withinCell, sides, windows);
                    checkRay(shape, BlockPos.ZERO, to, from, leaving, withinCell, sides, windows);
                }
            }
        }
        double[] times = {-1e-8, -0.0, 0, Math.nextDown(1e-8), 1e-8, Math.nextUp(1e-8),
                1 - 1e-7, Math.nextDown(1.0), 1, Math.nextUp(1.0), 1 + 1e-7};
        for (double t : times) for (double y : planes) for (int flags = 0; flags < 16; flags++) {
            var f = new ModelSurfaceBase.Face(new double[] {0, 0, 0, 0, 0, 1, 0, 1, 0},
                    new double[] {0, 0, 8, 0, 0, 8}, 8, 8, new long[] {(flags & 8) != 0 ? 0 : -1L}, (flags & 4) != 0);
            long[] shape = ModelSurfaceBase.attach(new long[65], List.of(f));
            checkRay(shape, BlockPos.ZERO, new Vec3(-t, y, .125), new Vec3(1 - t, y, .125),
                    (flags & 1) != 0, (flags & 2) != 0, 0, true);
        }
        // Glass is queried even behind the ray or hidden, but never while leaving or for opaque faces.
        var glass = new ModelSurfaceBase.Face(new double[] {0, 0, 0, 0, 0, 1, 0, 1, 0},
                new double[6], 1, 1, new long[] {1}, true);
        long[] windows = ModelSurfaceBase.attach(new long[65], List.of(glass, glass, glass));
        int[] calls = {0};
        MachineGlass.setting = () -> { calls[0]++; return true; };
        ModelSurfaceBase.hit(windows, 1, .2, .2, 1, 0, 0, false, true, 63);
        assertEquals(1, calls[0]);
        calls[0] = 0;
        ModelSurfaceBase.hit(windows, 1, .2, .2, 1, 0, 0, true, true, 63);
        assertEquals(0, calls[0]);
        long[] empty = ModelSurfaceBase.attach(new long[65], List.of());
        assertNull(ModelSurfaceBase.hit(empty, 1, .2, .2, 1, 0, 0, false, true, 63));
        assertEquals(0, calls[0]);
    }

    @Test
    void sideThicknessAndLocalEdges() {
        double[] delta = {0, Math.nextDown(1e-6), 1e-6, Math.nextUp(1e-6),
                Math.nextDown(-1e-6), -1e-6, Math.nextUp(-1e-6)};
        Rotation[] rotations = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
        for (int axis = 0; axis < 3; axis++) for (double side : new double[] {0, 1})
            for (double drift : delta) {
                double[] p = {.2, .3, .4, .6, .7, .8, .9, .1, .5};
                p[axis] = side; p[axis + 3] = side + drift; p[axis + 6] = side;
                var f = new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1});
                long[] shape = ModelSurfaceBase.attach(new long[65], List.of(f));
                for (int sides = 0; sides < 64; sides++)
                    assertEquals(Old.inSide(shape, 66, sides), ModelSurfaceBase.inSide(shape, 66, sides));
                for (int q = 0; q < 4; q++) for (BlockPos pos : new BlockPos[] {BlockPos.ZERO,
                        new BlockPos(Integer.MIN_VALUE, -1, Integer.MAX_VALUE)}) {
                    same(Old.local(f, pos, rotations[q]), ModelSurfaceBase.local(f, pos.getX(), pos.getY(), pos.getZ(), q));
                    assertEquals(Old.overlaps(f, pos), ModelSurfaceBase.overlaps(f, pos.getX(), pos.getY(), pos.getZ()));
                }
            }
    }

    static BlockPos position(Random r) {
        return new BlockPos(r.nextInt(-16, 17), r.nextInt(-16, 17), r.nextInt(-16, 17));
    }

    @Test
    void turnsAndGeometry() {
        Rotation[] rotations = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
        for (int q = 0; q < 4; q++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            assertArrayEquals(Structures.turn(x, z, rotations[q]), ModelSurfaceBase.turn(x, z, q));
        Random r = new Random(0x485562);
        for (int k = 0; k < 2048; k++) {
            long[] shape = shape(r);
            BlockPos pos = position(r);
            int q = k & 3;
            assertArrayEquals(Old.rotate(shape, rotations[q]), ModelSurfaceBase.rotate(shape, q));
            long[] bare = java.util.Arrays.copyOf(shape, 65);
            assertArrayEquals(Old.rotate(bare, rotations[q]), ModelSurfaceBase.rotate(bare, q));
            for (var f : ModelSurfaceBase.faces(shape)) {
                same(Old.local(f, pos, rotations[q]), ModelSurfaceBase.local(f, pos.getX(), pos.getY(), pos.getZ(), q));
                assertEquals(Old.overlaps(f, pos), ModelSurfaceBase.overlaps(f, pos.getX(), pos.getY(), pos.getZ()));
            }
            int at = 66;
            for (var f : ModelSurfaceBase.faces(shape)) {
                for (int sides = 0; sides < 64; sides++)
                    assertEquals(Old.inSide(shape, at, sides), ModelSurfaceBase.inSide(shape, at, sides));
                at += 16 + f.alpha().length;
            }
        }
    }

    @Test
    void rays() {
        Random r = new Random(0x485563);
        int[] reads = {0};
        int hits = 0, glassHits = 0, misses = 0, asked = 0, unasked = 0;
        long[] shape = shape(r);
        for (int i = 0; i < 120000; i++) {
            if (i % 37 == 0) shape = shape(r);
            BlockPos pos = position(r);
            Vec3[] ray = ray(r, shape, pos, i);
            Vec3 from = ray[0], to = ray[1], d = to.subtract(from);
            boolean leaving = (i & 1) != 0, withinCell = (i & 2) != 0, windows = (i & 256) != 0;
            int hidden = (i >>> 2) & 63;
            MachineGlass.setting = () -> { reads[0]++; return windows; };
            reads[0] = 0;
            BlockHitResult old = Old.hit(shape, pos, from, to, leaving, withinCell, hidden);
            int oldReads = reads[0];
            double best = Vec3.lastScale, nx = Direction.lastX, ny = Direction.lastY, nz = Direction.lastZ;
            reads[0] = 0;
            var now = ModelSurfaceBase.hit(shape, from.x - pos.getX(), from.y - pos.getY(), from.z - pos.getZ(),
                    d.x, d.y, d.z, leaving, withinCell, hidden);
            assertEquals(oldReads, reads[0]);
            assertTrue(reads[0] <= 1);
            if (leaving) assertEquals(0, reads[0]);
            if (oldReads == 0) unasked++; else asked++;
            if (old == null) {
                assertNull(now);
                misses++;
            } else {
                assertNotNull(now);
                same(best, now.best());
                same(nx, now.nx()); same(ny, now.ny()); same(nz, now.nz());
                assertEquals(old instanceof Old.GlassHit, now.metGlass());
                assertEquals(old.getDirection(), Direction.getApproximateNearest(now.nx(), now.ny(), now.nz()));
                Vec3 point = from.add(d.scale(now.best()));
                same(old.getLocation().x, point.x); same(old.getLocation().y, point.y); same(old.getLocation().z, point.z);
                hits++;
                if (now.metGlass()) glassHits++;
            }
        }
        System.out.println("ModelSurfaceSameTest: hits=" + hits + " glass=" + glassHits + " misses=" + misses
                + " settings read=" + asked + " unread=" + unasked);
        assertTrue(hits >= 100 && glassHits >= 100 && misses >= 100 && asked >= 100 && unasked >= 100);
    }
}
