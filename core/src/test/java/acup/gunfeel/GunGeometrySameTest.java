package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Supplier;

import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * GunGeometryBase through its Model port against main's GunGeometry (GunGeometryOld) on NTM's model: random models of
 * up to 12 groups, the parts drawn, the body's turn; every field and every answer bit for bit, the calls to the model
 * in the same order and number, the model's arrays left as they were, and the exceptions of a part past the groups.
 */
class GunGeometrySameTest {
    /** NTM's GroupObject as GunGeometry reads it: the name, bounds() and quads(smoothing), the calls logged. */
    static final class Group {
        static final int STRIDE = 8;
        final String name;
        final float[] bounds, smooth, flat;
        final List<String> log;

        Group(String name, float[] bounds, float[] smooth, float[] flat, List<String> log) {
            this.name = name;
            this.bounds = bounds;
            this.smooth = smooth;
            this.flat = flat;
            this.log = log;
        }

        float[] bounds() {
            log.add("bounds " + name);
            return bounds;
        }

        float[] quads(boolean smoothing) {
            log.add("quads " + name + " " + smoothing);
            return smoothing ? smooth : flat;
        }
    }

    /** NTM's HFRWavefrontObject as GunGeometry reads it: the groups and smoothing(), logged. */
    static final class Obj {
        final Group[] groups;
        final boolean smoothing;
        final List<String> log;

        Obj(Group[] groups, boolean smoothing, List<String> log) {
            this.groups = groups;
            this.smoothing = smoothing;
            this.log = log;
        }

        boolean smoothing() {
            log.add("smoothing");
            return smoothing;
        }
    }

    /** 26.2's GunGeometry.Obj word for word on the stand-in. */
    record Port(Obj model) implements GunGeometryBase.Model {
        @Override
        public int groups() {
            return model.groups.length;
        }

        @Override
        public String name(int p) {
            return model.groups[p].name;
        }

        @Override
        public float[] bounds(int p) {
            return model.groups[p].bounds();
        }

        @Override
        public float[] quads(int p) {
            return model.groups[p].quads(model.smoothing());
        }
    }

    private static float coord(SplittableRandom r, float scale) {
        return switch (r.nextInt(40)) {
            case 0 -> 0F;
            case 1 -> -0F;
            case 2 -> scale;
            default -> (float) r.nextDouble(-scale, scale);
        };
    }

    // quads of a group: whole quads mostly, sometimes a vertex or two short; flat, a point, long faces along z
    private static float[] quads(SplittableRandom r, float scale) {
        int kind = r.nextInt(12);
        int verts = kind == 0 ? 0 : r.nextInt(5) == 0 ? r.nextInt(1, 7) : 4 * r.nextInt(1, 30);
        float[] q = new float[verts * Group.STRIDE + (r.nextInt(15) == 0 ? r.nextInt(1, 8) : 0)];
        float px = coord(r, scale), py = coord(r, scale), pz = coord(r, scale);
        for (int i = 0; i < q.length; i++) q[i] = (float) r.nextDouble(-1, 1);
        for (int v = 0; v < verts; v++) {
            int o = v * Group.STRIDE;
            switch (kind) {
                case 1 -> { q[o] = px; q[o + 1] = py; q[o + 2] = pz; }
                case 2 -> { q[o] = coord(r, scale); q[o + 1] = py; q[o + 2] = coord(r, scale); }
                case 3 -> { q[o] = px + (float) r.nextDouble(-0.1, 0.1); q[o + 1] = py; q[o + 2] = v % 2 == 0 ? -scale : scale; }
                default -> { q[o] = coord(r, scale); q[o + 1] = coord(r, scale); q[o + 2] = coord(r, scale); }
            }
        }
        if (r.nextInt(300) == 0 && q.length > 2) q[r.nextInt(3)] = Float.NaN; // a vertex not a number, x, y or z
        return q;
    }

    private static float[] bounds(SplittableRandom r, float[] q) {
        float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i + 2 < q.length; i += Group.STRIDE)
            for (int k = 0; k < 3; k++) {
                b[k] = Math.min(b[k], q[i + k]);
                b[k + 3] = Math.max(b[k + 3], q[i + k]);
            }
        if (r.nextInt(30) == 0) b[r.nextInt(6)] = Float.NaN;
        if (r.nextInt(30) == 0) for (int k = 0; k < 6; k++) b[k] = (float) r.nextDouble(-2, 2);
        return b;
    }

    private static Matrix3f turn(SplittableRandom r) {
        Matrix3f m = new Matrix3f();
        switch (r.nextInt(10)) {
            case 8, 9 -> { // ties of the snap: entries of equal size, columns of zeros
                float[] e = {0F, -0F, 0.5F, -0.5F, 1F, -1F, 0.25F};
                for (int c = 0; c < 3; c++) for (int k = 0; k < 3; k++) m.set(c, k, e[r.nextInt(e.length)]);
                if (r.nextBoolean()) for (int k = 0; k < 3; k++) m.set(r.nextInt(3), k, 0F);
            }
            case 0 -> m.identity();
            case 1 -> m.rotationXYZ((float) r.nextDouble(-7, 7), (float) r.nextDouble(-7, 7), (float) r.nextDouble(-7, 7));
            case 2 -> m.set(1, 0, 0, 1, 0, 0, 0, 0, 1);
            case 3 -> m.zero();
            case 4 -> {
                for (int c = 0; c < 3; c++) for (int k = 0; k < 3; k++) m.set(c, k, (float) r.nextDouble(-1, 1));
            }
            case 5 -> m.set(0, 0, Float.NaN);
            default -> {
                int q = r.nextInt(4);
                m.rotationXYZ(q * (float) Math.PI / 2, r.nextInt(4) * (float) Math.PI / 2, r.nextInt(4) * (float) Math.PI / 2);
                for (int c = 0; c < 3; c++) for (int k = 0; k < 3; k++) m.set(c, k, m.get(c, k) + (float) r.nextDouble(-0.3, 0.3));
            }
        }
        return m;
    }

    private static final class Model {
        final Obj old, now;
        final List<String> oldLog = new ArrayList<>(), newLog = new ArrayList<>();
        final List<float[]> arrays = new ArrayList<>(), copies = new ArrayList<>();

        Model(SplittableRandom r, int groups) {
            boolean smoothing = r.nextBoolean();
            float scale = (float) Math.exp(r.nextDouble(-4, 4));
            Group[] a = new Group[groups], b = new Group[groups];
            for (int p = 0; p < groups; p++) {
                float[] smooth = quads(r, scale), flat = r.nextInt(4) == 0 ? smooth : quads(r, scale);
                float[] bd = bounds(r, smoothing ? smooth : flat);
                String name = r.nextInt(20) == 0 ? "" : "G" + p;
                a[p] = new Group(name, bd.clone(), smooth.clone(), flat == smooth ? null : flat.clone(), oldLog);
                if (flat == smooth) a[p] = new Group(name, a[p].bounds, a[p].smooth, a[p].smooth, oldLog);
                b[p] = new Group(name, bd, smooth, flat, newLog);
                for (float[] f : new float[][] {bd, smooth, flat}) {
                    arrays.add(f);
                    copies.add(f.clone());
                }
            }
            old = new Obj(a, smoothing, oldLog);
            now = new Obj(b, smoothing, newLog);
        }
    }

    private static void same(float[] a, float[] b, String where) {
        if (a == null || b == null) {
            assertEquals(a == null, b == null, where);
            return;
        }
        assertEquals(a.length, b.length, where);
        for (int i = 0; i < a.length; i++) assertEquals(Float.floatToRawIntBits(a[i]), Float.floatToRawIntBits(b[i]), where + " [" + i + "]");
    }

    private static void same(float a, float b, String where) {
        assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b), where);
    }

    private static void same(Vector3f[] a, Vector3f[] b, String where) {
        assertEquals(a.length, b.length, where);
        for (int i = 0; i < a.length; i++) same(new float[] {a[i].x, a[i].y, a[i].z}, new float[] {b[i].x, b[i].y, b[i].z}, where + " " + i);
    }

    /** An exception thrown: its type and message (null when the JIT threw a hot one without its stack and message). */
    record Thrown(String type, String message) {
    }

    // the answer or what was thrown
    private static <T> Object call(Supplier<T> f) {
        try {
            return f.get();
        } catch (RuntimeException e) {
            return new Thrown(e.getClass().getName(), e.getMessage());
        }
    }

    // the same exception: the type, and the message where both have one; where it was thrown is the reads before it
    private static void sameThrown(Object a, Object b, String w) {
        assertTrue(a instanceof Thrown && b instanceof Thrown, w + ": " + a + " / " + b);
        Thrown x = (Thrown) a, y = (Thrown) b;
        assertEquals(x.type(), y.type(), w);
        if (x.message() != null && y.message() != null) assertEquals(x.message(), y.message(), w);
    }

    private static void fields(GunGeometryOld o, GunGeometryBase n, String w) {
        assertEquals(o.parts, n.parts, w);
        assertEquals(o.variant, n.variant, w);
        assertEquals(o.missing, n.missing, w + " missing");
        assertEquals(o.bodyPart, n.bodyPart, w + " body");
        assertEquals(o.partRest.length, n.partRest.length, w);
        assertEquals(o.aligned(), n.aligned(), w + " aligned");
        same(new float[] {o.minX, o.minY, o.minZ, o.maxX, o.maxY, o.maxZ, o.meanX, o.meanY, o.length()},
                new float[] {n.minX, n.minY, n.minZ, n.maxX, n.maxY, n.maxZ, n.meanX, n.meanY, n.length()}, w + " bounds");
        same(o.toAligned.get(new float[9]), n.toAligned.get(new float[9]), w + " toAligned");
    }

    @Test
    void sameGeometry() {
        SplittableRandom r = new SplittableRandom(23L);
        int aligned = 0, notAligned = 0, sections = 0, none = 0, throwing = 0;
        for (int run = 0; run < 3_000; run++) {
            String w = "run " + run;
            int groups = run % 50 == 0 ? 0 : r.nextInt(1, 13);
            Model m = new Model(r, groups);
            BitSet parts = new BitSet();
            for (int p = 0; p < groups; p++) if (r.nextInt(5) != 0) parts.set(p);
            if (run % 50 == 1) parts.clear();
            if (run % 37 == 0) parts.set(groups + r.nextInt(3)); // a part past the groups
            int variant = r.nextInt(5);
            Object a = call(() -> new GunGeometryOld(m.old, (BitSet) parts.clone(), variant));
            Object b = call(() -> new GunGeometryBase(new Port(m.now), (BitSet) parts.clone(), variant));
            assertEquals(m.oldLog, m.newLog, w + " reads");
            if (a instanceof Thrown || b instanceof Thrown) {
                sameThrown(a, b, w + " exception");
                throwing++;
                continue;
            }
            GunGeometryOld o = (GunGeometryOld) a;
            GunGeometryBase n = (GunGeometryBase) b;
            fields(o, n, w + " made");
            same(o.extremes(), n.extremes(), w + " extremes before");
            for (int t = 0; t < 1 + r.nextInt(2); t++) {
                Matrix3f turn = turn(r);
                Object ea = call(() -> { o.align(new Matrix3f(turn)); return null; });
                Object eb = call(() -> { n.align(new Matrix3f(turn)); return null; });
                if (ea != null || eb != null) sameThrown(ea, eb, w + " align");
                assertEquals(m.oldLog, m.newLog, w + " reads");
                fields(o, n, w + " aligned " + t);
            }
            if (n.aligned()) aligned++;
            else notAligned++;
            same(o.extremes(), n.extremes(), w + " extremes");
            float len = Math.max(Math.abs(n.length()), 1e-3F);
            float z0 = Float.isFinite(n.minZ) && Math.abs(n.minZ) < 1e30F ? n.minZ : 0F;
            for (int k = 0; k < 40; k++) {
                float z = k < 2 ? (k == 0 ? n.minZ : n.maxZ) : z0 + len * (float) r.nextDouble(-0.2, 1.2);
                float[] f = {(float) r.nextDouble(-0.1, 1.1), (float) r.nextDouble(-0.1, 1.1), (float) r.nextDouble(-0.1, 1.1)};
                float band = r.nextInt(5) == 0 ? 0F : (float) r.nextDouble(0, 0.2);
                String at = w + " z " + z;
                same(o.fraction(z), n.fraction(z), at + " fraction");
                float[] so = o.sectionAt(z), sn = n.sectionAt(z);
                same(so, sn, at + " section");
                if (sn != null) sections++;
                else none++;
                same(o.grip(f), n.grip(f), at + " grip");
                same(o.grip(f, band), n.grip(f, band), at + " grip band");
                float[] p = {f[0] * len, f[1] * len, z};
                same(o.fractions(p), n.fractions(p), at + " fractions");
                same(o.holdCenter(p), n.holdCenter(p), at + " hold");
            }
            int steps = 1 + r.nextInt(24);
            float xf = (float) r.nextDouble(0, 1), yf = (float) r.nextDouble(0, 1);
            float[][] po = o.profile(xf, yf, steps), pn = n.profile(xf, yf, steps);
            assertEquals(po.length, pn.length, w);
            for (int k = 0; k < po.length; k++) same(po[k], pn[k], w + " profile " + k);
            for (int i = 0; i < m.arrays.size(); i++) assertArrayEquals(m.copies.get(i), m.arrays.get(i), w + " model's array " + i);
        }
        System.out.println("GunGeometrySameTest: " + aligned + " aligned, " + notAligned + " not, " + sections + " sections, " + none
                + " none, " + throwing + " thrown");
        assertTrue(aligned > 1_500 && notAligned > 50 && sections > 20_000 && none > 5_000 && throwing > 50,
                aligned + " aligned, " + notAligned + " not, " + sections + " sections, " + none + " none, " + throwing + " thrown");
    }

    @Test
    void sameExtremes() {
        SplittableRandom r = new SplittableRandom(29L);
        for (int run = 0; run < 400; run++) {
            float[] xyz = new float[3 * (run % 40 == 0 ? 0 : r.nextInt(1, 300))];
            for (int i = 0; i < xyz.length; i++) xyz[i] = (float) r.nextDouble(-5, 5);
            same(GunGeometryOld.extremes(xyz), GunGeometryBase.extremes(xyz), "run " + run);
        }
    }
}
