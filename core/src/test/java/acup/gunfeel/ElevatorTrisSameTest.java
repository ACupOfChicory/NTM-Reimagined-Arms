package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ElevatorTrisSameTest {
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

    static final class Old {
        private Old() {
        }

        // per triangle: corner a, edges e1 e2, uv of a, b, c, outward normal
        private record Tri(double[] a, double[] e1, double[] e2, double[] uv, double[] n) {
        }

        private static Tri[] platform, piston;
        private static boolean[] shown;
        private static int texW, texH;
        private static boolean loaded;

        private static synchronized boolean load() {
            if (loaded) return platform != null;
            loaded = true;
            try (var in = Old.class.getResourceAsStream("/ntmgunfeel-elevator.properties")) {
                if (in == null) return false;
                Properties p = new Properties();
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                String[] t = p.getProperty("texture").trim().split(",");
                texW = Integer.parseInt(t[0]);
                texH = Integer.parseInt(t[1]);
                boolean[] s = new boolean[texW * texH];
                for (int i = 0; i < s.length; i++) s[i] = (Character.digit(t[2].charAt(i >> 2), 16) >> (3 - (i & 3)) & 1) != 0;
                Tri[] pl = tris(p.getProperty("platform")), pi = tris(p.getProperty("piston"));
                shown = s;
                piston = pi;
                platform = pl;
                return true;
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").warn("Could not read the cargo elevator mesh: its platform stops bullets whole", e);
                platform = null;
                return false;
            }
        }

        private static Tri[] tris(String src) {
            String[] quads = src.trim().split(";");
            Tri[] out = new Tri[quads.length * 2];
            for (int q = 0; q < quads.length; q++) {
                String[] v = quads[q].split(",");
                double[][] c = new double[4][5];
                for (int k = 0; k < 20; k++) c[k / 5][k % 5] = Double.parseDouble(v[k]);
                out[q * 2] = tri(c[0], c[1], c[2]);
                out[q * 2 + 1] = tri(c[0], c[2], c[3]);
            }
            return out;
        }

        private static Tri tri(double[] a, double[] b, double[] c) {
            double[] e1 = {b[0] - a[0], b[1] - a[1], b[2] - a[2]}, e2 = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
            double[] n = {e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]};
            return new Tri(new double[] {a[0], a[1], a[2]}, e1, e2, new double[] {a[3], a[4], b[3], b[4], c[3], c[4]}, n);
        }

        public static boolean available() {
            return load();
        }

        // The first shown pixel the bullet from `from` to `to` meets on the platform or the piston, inside block `pos`;
        // null = none there. `core` is the elevator's core block, `extension` its platform's height above the bottom.
        public static @Nullable BlockHitResult hit(BlockPos core, double extension, BlockPos pos, Vec3 from, Vec3 to) {
            if (!load()) return null;
            double ox = core.getX() + 0.5, oy = core.getY() + extension, oz = core.getZ() + 0.5;
            double[] o = {from.x - ox, from.y - oy, from.z - oz}, d = {to.x - from.x, to.y - from.y, to.z - from.z};
            double best = Double.POSITIVE_INFINITY;
            Tri bestTri = null;
            double lo = pos.getX() - ox, loY = pos.getY() - oy, loZ = pos.getZ() - oz;
            // the platform, and the piston drawn once per block from the platform down (RenderCargoElevator)
            int pistons = (int) Math.ceil(extension + 1.0);
            for (int copy = -1; copy < pistons; copy++) {
                Tri[] tris = copy < 0 ? platform : piston;
                double dy = copy < 0 ? 0 : -copy;
                for (Tri t : tris) {
                    double k = cross(t, o[0], o[1] - dy, o[2], d);
                    if (!(k >= 0 && k <= 1 && k < best)) continue;
                    double x = o[0] + d[0] * k, y = o[1] + d[1] * k, z = o[2] + d[2] * k;
                    double e = 1e-7;
                    if (x < lo - e || x > lo + 1 + e || y < loY - e || y > loY + 1 + e || z < loZ - e || z > loZ + 1 + e) continue;
                    if (!shownAt(t, o[0], o[1] - dy, o[2], d, k)) continue;
                    best = k;
                    bestTri = t;
                }
            }
            if (bestTri == null) return null;
            Vec3 at = from.add((to.x - from.x) * best, (to.y - from.y) * best, (to.z - from.z) * best);
            double[] n = bestTri.n();
            return new BlockHitResult(at, Direction.getApproximateNearest(n[0], n[1], n[2]), pos, false);
        }

        // along d from o, where it meets the triangle's front (as a share of d), or NaN
        private static double cross(Tri t, double ox, double oy, double oz, double[] d) {
            double[] n = t.n();
            if (n[0] * d[0] + n[1] * d[1] + n[2] * d[2] >= 0) return Double.NaN; // its back: not drawn (cull)
            double[] e1 = t.e1(), e2 = t.e2(), a = t.a();
            double hx = d[1] * e2[2] - d[2] * e2[1], hy = d[2] * e2[0] - d[0] * e2[2], hz = d[0] * e2[1] - d[1] * e2[0];
            double det = e1[0] * hx + e1[1] * hy + e1[2] * hz;
            if (Math.abs(det) < 1e-12) return Double.NaN;
            double f = 1 / det, sx = ox - a[0], sy = oy - a[1], sz = oz - a[2];
            double u = f * (sx * hx + sy * hy + sz * hz);
            if (u < -1e-6 || u > 1 + 1e-6) return Double.NaN;
            double qx = sy * e1[2] - sz * e1[1], qy = sz * e1[0] - sx * e1[2], qz = sx * e1[1] - sy * e1[0];
            double v = f * (d[0] * qx + d[1] * qy + d[2] * qz);
            if (v < -1e-6 || u + v > 1 + 1e-6) return Double.NaN;
            return f * (e2[0] * qx + e2[1] * qy + e2[2] * qz);
        }

        private static boolean shownAt(Tri t, double ox, double oy, double oz, double[] d, double k) {
            double[] a = t.a(), e1 = t.e1(), e2 = t.e2();
            // barycentric of the point: solve p - a = u e1 + v e2 in the plane
            double px = ox + d[0] * k - a[0], py = oy + d[1] * k - a[1], pz = oz + d[2] * k - a[2];
            double d00 = dot(e1, e1), d01 = dot(e1, e2), d11 = dot(e2, e2);
            double d20 = px * e1[0] + py * e1[1] + pz * e1[2], d21 = px * e2[0] + py * e2[1] + pz * e2[2];
            double den = d00 * d11 - d01 * d01;
            if (Math.abs(den) < 1e-18) return true;
            double v = (d11 * d20 - d01 * d21) / den, w = (d00 * d21 - d01 * d20) / den, u = 1 - v - w;
            double[] uv = t.uv();
            double tu = u * uv[0] + v * uv[2] + w * uv[4], tv = u * uv[1] + v * uv[3] + w * uv[5];
            int x = Math.floorMod((int) Math.floor(tu * texW), texW), y = Math.floorMod((int) Math.floor(tv * texH), texH);
            return shown[y * texW + x];
        }

        private static double dot(double[] a, double[] b) {
            return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        }
        record Probe(Tri tri, double best) {}
        static Probe probe(BlockPos core, double extension, BlockPos pos, Vec3 from, Vec3 to) {
            if (!load()) return null;
            double ox = core.getX() + 0.5, oy = core.getY() + extension, oz = core.getZ() + 0.5;
            double[] o = {from.x - ox, from.y - oy, from.z - oz}, d = {to.x - from.x, to.y - from.y, to.z - from.z};
            double best = Double.POSITIVE_INFINITY;
            Tri bestTri = null;
            double lo = pos.getX() - ox, loY = pos.getY() - oy, loZ = pos.getZ() - oz;
            // the platform, and the piston drawn once per block from the platform down (RenderCargoElevator)
            int pistons = (int) Math.ceil(extension + 1.0);
            for (int copy = -1; copy < pistons; copy++) {
                Tri[] tris = copy < 0 ? platform : piston;
                double dy = copy < 0 ? 0 : -copy;
                for (Tri t : tris) {
                    double k = cross(t, o[0], o[1] - dy, o[2], d);
                    if (!(k >= 0 && k <= 1 && k < best)) continue;
                    double x = o[0] + d[0] * k, y = o[1] + d[1] * k, z = o[2] + d[2] * k;
                    double e = 1e-7;
                    if (x < lo - e || x > lo + 1 + e || y < loY - e || y > loY + 1 + e || z < loZ - e || z > loZ + 1 + e) continue;
                    if (!shownAt(t, o[0], o[1] - dy, o[2], d, k)) continue;
                    best = k;
                    bestTri = t;
                }
            }
            return new Probe(bestTri, best);
        }

    }

    static Properties resource() throws Exception {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path file = dir.resolve("src/main/resources/ntmgunfeel-elevator.properties");
            if (!Files.isRegularFile(file)) continue;
            Properties p = new Properties();
            try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(in);
            }
            return p;
        }
        throw new AssertionError("Elevator resource not found above working directory");
    }

    static ElevatorTris load(Properties p) {
        Old.loaded = true;
        oldLoad(p);
        return new ElevatorTris(p.getProperty("texture"), p.getProperty("platform"), p.getProperty("piston"));
    }

    static void oldLoad(Properties p) {
            String[] t = p.getProperty("texture").trim().split(",");
            Old.texW = Integer.parseInt(t[0]);
            Old.texH = Integer.parseInt(t[1]);
            boolean[] s = new boolean[Old.texW * Old.texH];
            for (int i = 0; i < s.length; i++) s[i] = (Character.digit(t[2].charAt(i >> 2), 16) >> (3 - (i & 3)) & 1) != 0;
            Old.Tri[] pl = Old.tris(p.getProperty("platform")), pi = Old.tris(p.getProperty("piston"));
            Old.shown = s;
            Old.piston = pi;
            Old.platform = pl;

    }

    static void same(double a, double b) {
        assertEquals(Double.doubleToRawLongBits(a), Double.doubleToRawLongBits(b), () -> a + " != " + b);
    }

    static void same(double[] a, double[] b) {
        assertEquals(a.length, b.length);
        for (int i = 0; i < a.length; i++) same(a[i], b[i]);
    }

    static void same(Old.Tri old, ElevatorTris.Tri now) {
        if (old == null) { assertNull(now); return; }
        assertNotNull(now);
        same(old.a(), now.a()); same(old.e1(), now.e1()); same(old.e2(), now.e2());
        same(old.uv(), now.uv()); same(old.n(), now.n());
    }

    @Test
    void parsing() throws Exception {
        ElevatorTris mesh = load(resource());
        assertEquals(Old.texW, mesh.texW);
        assertEquals(Old.texH, mesh.texH);
        assertArrayEquals(Old.shown, mesh.shown);
        assertEquals(Old.platform.length, mesh.platform.length);
        assertEquals(Old.piston.length, mesh.piston.length);
        for (int i = 0; i < Old.platform.length; i++) same(Old.platform[i], mesh.platform[i]);
        for (int i = 0; i < Old.piston.length; i++) same(Old.piston[i], mesh.piston[i]);
    }

    @Test
    void parsingFailuresKeepTheirOrder() throws Exception {
        Properties p = resource();
        String texture = p.getProperty("texture"), platform = p.getProperty("platform"), piston = p.getProperty("piston");
        String[][] cases = {
                {null, null, null}, {"bad", null, null}, {"2,2,x", null, null}, {"8,8,0", "bad", "bad"},
                {texture, "bad", null}, {texture, platform, "bad"}, {texture, null, piston},
                {"-1,2,0", platform, piston}, {"1,1,0", platform, null}
        };
        for (String[] input : cases) {
            Properties bad = new Properties();
            if (input[0] != null) bad.setProperty("texture", input[0]);
            if (input[1] != null) bad.setProperty("platform", input[1]);
            if (input[2] != null) bad.setProperty("piston", input[2]);
            Throwable before = assertThrows(Exception.class, () -> oldLoad(bad));
            Throwable after = assertThrows(Exception.class, () -> new ElevatorTris(input[0], input[1], input[2]));
            assertEquals(before.getClass(), after.getClass());
        }
    }

    static double[] extensions() {
        List<Double> values = new ArrayList<>();
        for (int i = 0; i <= 48; i++) values.add(i / 8.0);
        for (int i = 0; i <= 6; i++) {
            if (i != 0) values.add(i - 1e-9);
            values.add(i + 1e-9);
        }
        return values.stream().mapToDouble(Double::doubleValue).toArray();
    }

    static final class Counts {
        int platform, piston, transparent, clearMiss, rays;
        final boolean[] opaque;

        Counts(int pixels) {
            opaque = new boolean[pixels];
            Arrays.fill(opaque, true);
        }
    }

    static void check(ElevatorTris mesh, BlockPos core, double extension, BlockPos pos, Vec3 from, Vec3 to, Counts counts) {
        Old.Probe old = Old.probe(core, extension, pos, from, to);
        double ox = core.getX() + 0.5, oy = core.getY() + extension, oz = core.getZ() + 0.5;
        double[] o = {from.x - ox, from.y - oy, from.z - oz}, d = {to.x - from.x, to.y - from.y, to.z - from.z};
        double[] savedO = o.clone(), savedD = d.clone();
        ElevatorTris.Tri now = mesh.hit(o, d, extension, pos.getX() - ox, pos.getY() - oy, pos.getZ() - oz);
        same(old.tri(), now);
        same(old.best(), o[0]);
        same(savedO[1], o[1]); same(savedO[2], o[2]); same(savedD, d);
        // o is consumed: use only its output k after traversal.
        if (now != null) {
            Vec3 point = from.add((to.x - from.x) * o[0], (to.y - from.y) * o[0], (to.z - from.z) * o[0]);
            BlockHitResult previous = Old.hit(core, extension, pos, from, to);
            assertNotNull(previous);
            same(previous.getLocation().x, point.x);
            same(previous.getLocation().y, point.y);
            same(previous.getLocation().z, point.z);
            double[] n = now.n();
            assertEquals(previous.getDirection(), Direction.getApproximateNearest(n[0], n[1], n[2]));
            if (Arrays.asList(mesh.platform).contains(now)) counts.platform++; else counts.piston++;
        } else {
            assertNull(Old.hit(core, extension, pos, from, to));
        }
        boolean[] shown = Old.shown;
        Old.Probe whole;
        Old.shown = counts.opaque;
        try {
            whole = Old.probe(core, extension, pos, from, to);
        } finally {
            Old.shown = shown;
        }
        if (whole.tri() != null && (old.tri() == null || whole.best() < old.best())) {
            counts.transparent++;
            if (old.tri() == null) counts.clearMiss++;
        }
        counts.rays++;
    }

    @Test
    void raysOnTheRealMesh() throws Exception {
        ElevatorTris mesh = load(resource());
        Random r = new Random(0x485561);
        Counts counts = new Counts(mesh.shown.length);
        double[] extensions = extensions();
        // Every surrounding cell, including extension and cell boundaries.
        BlockPos core = new BlockPos(3, -4, 7);
        for (double extension : extensions) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            for (int y = -1; y <= (int)Math.ceil(extension) + 2; y++) {
                BlockPos pos = new BlockPos(core.getX() + x, core.getY() + y, core.getZ() + z);
                Vec3 from = new Vec3(pos.getX() + .5, pos.getY() + 2, pos.getZ() + .5);
                Vec3 to = new Vec3(pos.getX() + .5, pos.getY() - 1, pos.getZ() + .5);
                check(mesh, core, extension, pos, from, to, counts);
            }
        for (int i = 0; i < 120000; i++) {
            double extension = extensions[i % extensions.length];
            core = new BlockPos(r.nextInt(-16, 17), r.nextInt(-16, 17), r.nextInt(-16, 17));
            Vec3 from, to;
            BlockPos pos;
            if (i % 3 == 0) {
                from = new Vec3(core.getX() + r.nextDouble(-2, 3), core.getY() + r.nextDouble(-1, extension + 3), core.getZ() + r.nextDouble(-2, 3));
                to = new Vec3(core.getX() + r.nextDouble(-2, 3), core.getY() + r.nextDouble(-1, extension + 3), core.getZ() + r.nextDouble(-2, 3));
                pos = new BlockPos(core.getX() + r.nextInt(-2, 3), core.getY() + r.nextInt(-1, (int)Math.ceil(extension) + 3), core.getZ() + r.nextInt(-2, 3));
            } else {
                boolean platform = (i & 1) == 0;
                ElevatorTris.Tri[] tris = platform ? mesh.platform : mesh.piston;
                ElevatorTris.Tri t = tris[r.nextInt(tris.length)];
                double[] n = t.n();
                double len = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
                if (len == 0) { i--; continue; }
                double b = r.nextDouble(), c = r.nextDouble() * (1 - b);
                double dy = platform ? 0 : -r.nextInt((int)Math.ceil(extension + 1.0));
                double x = core.getX() + .5 + t.a()[0] + b * t.e1()[0] + c * t.e2()[0];
                double y = core.getY() + extension + t.a()[1] + b * t.e1()[1] + c * t.e2()[1] + dy;
                double z = core.getZ() + .5 + t.a()[2] + b * t.e1()[2] + c * t.e2()[2];
                pos = new BlockPos((int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z));
                double near = switch (i % 13) { case 0 -> 0; case 1 -> 1e-9; default -> .03; };
                from = new Vec3(x + n[0] / len * near, y + n[1] / len * near, z + n[2] / len * near);
                to = new Vec3(x - n[0] / len * .03, y - n[1] / len * .03, z - n[2] / len * .03);
            }
            check(mesh, core, extension, pos, from, to, counts);
        }
        System.out.println("ElevatorTrisSameTest: rays=" + counts.rays + " platform=" + counts.platform + " piston=" + counts.piston
                + " transparent=" + counts.transparent + " clear misses=" + counts.clearMiss);
        assertTrue(counts.rays >= 100000);
        assertTrue(counts.platform >= 100, "platform=" + counts.platform);
        assertTrue(counts.piston >= 100, "piston=" + counts.piston);
        assertTrue(counts.transparent >= 100, "transparent=" + counts.transparent);
        assertTrue(counts.clearMiss >= 100, "clear misses=" + counts.clearMiss);
    }
}
