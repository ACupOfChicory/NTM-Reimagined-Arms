package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// B3's Follow: Tracers' hole on a moving part as it was (6756c7c, word for word) against core's PartHoleMesh, floats
// by bits (a NaN as NaN)
class PartHoleMeshSameTest {
    // 6756c7c's Tracers.Follow, its geometry: the constructor's taking into the part's space, place's putting back
    static final class Old {
        float[] model;
        Vector3f center;
        Matrix4f placed;
        float[][] cut;
        float[] mesh;
        // place's c and n
        Vector3f c, n;

        // Follow(a, world, mesh, light), c being (float) (world - be)
        Old(Matrix4fc pose, Vector3f c, float[] mesh) {
            org.joml.Matrix4f inv = new org.joml.Matrix4f(pose).invert();
            center = inv.transformPosition(c, new Vector3f());
            model = mesh.clone();
            Vector3f n = inv.transformDirection(new Vector3f(mesh[0], mesh[1], mesh[2]), new Vector3f()).normalize();
            model[0] = n.x;
            model[1] = n.y;
            model[2] = n.z;
            for (int k = 3; k < model.length; ) {
                int count = (int) model[k++];
                for (int i = 0; i < count; i++, k += 6) {
                    Vector3f v = inv.transformPosition(c.x + mesh[k], c.y + mesh[k + 1], c.z + mesh[k + 2], new Vector3f());
                    model[k] = v.x;
                    model[k + 1] = v.y;
                    model[k + 2] = v.z;
                }
            }
            placed = new org.joml.Matrix4f(pose);
            this.mesh = mesh;
        }

        // place after the pose was found changed, up to the mesh
        void place(Matrix4fc pose, float[][] planes) {
            placed = new org.joml.Matrix4f(pose);
            cut = planes == null ? null : copy(planes);
            Vector3f c = placed.transformPosition(center, new Vector3f());
            Vector3f n = placed.transformDirection(new Vector3f(model[0], model[1], model[2]), new Vector3f()).normalize();
            List<float[]> polys = new ArrayList<>();
            for (int k = 3; k < model.length; ) {
                int count = (int) model[k++];
                List<float[]> poly = new ArrayList<>(count);
                for (int i = 0; i < count; i++, k += 6) poly.add(new float[] {model[k], model[k + 1], model[k + 2], model[k + 3], model[k + 4], model[k + 5]});
                if (cut != null) for (float[] plane : cut) poly = keep(poly, plane);
                if (poly.size() < 3) continue;
                float[] out = new float[poly.size() * 6];
                for (int i = 0; i < poly.size(); i++) {
                    float[] v = poly.get(i);
                    Vector3f w = placed.transformPosition(v[0], v[1], v[2], new Vector3f());
                    out[i * 6] = w.x - c.x;
                    out[i * 6 + 1] = w.y - c.y;
                    out[i * 6 + 2] = w.z - c.z;
                    out[i * 6 + 3] = v[3];
                    out[i * 6 + 4] = v[4];
                    out[i * 6 + 5] = v[5];
                }
                polys.add(out);
            }
            if (polys.isEmpty()) {
                mesh = null;
            } else {
                int size = 3;
                for (float[] pl : polys) size += 1 + pl.length;
                float[] m = new float[size];
                m[0] = n.x;
                m[1] = n.y;
                m[2] = n.z;
                int k = 3;
                for (float[] pl : polys) {
                    m[k++] = pl.length / 6;
                    System.arraycopy(pl, 0, m, k, pl.length);
                    k += pl.length;
                }
                mesh = m;
            }
            this.c = c;
            this.n = n;
        }

        static float poseDiff(org.joml.Matrix4fc a, org.joml.Matrix4fc b) {
            if (b == null) return Float.NaN;
            float m = 0;
            for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) m = Math.max(m, Math.abs(a.get(c, r) - b.get(c, r)));
            return m;
        }

        static float cutDiff(float[][] a, float[][] b) {
            if (a == null || b == null || a.length != b.length) return Float.NaN;
            float m = 0;
            for (int i = 0; i < a.length; i++) {
                if (a[i].length != b[i].length) return Float.NaN;
                for (int j = 0; j < a[i].length; j++) m = Math.max(m, Math.abs(a[i][j] - b[i][j]));
            }
            return m;
        }

        static float[][] copy(float[][] a) {
            float[][] o = new float[a.length][];
            for (int i = 0; i < a.length; i++) o[i] = a[i].clone();
            return o;
        }

        static List<float[]> keep(List<float[]> poly, float[] plane) {
            List<float[]> out = new ArrayList<>(poly.size() + 2);
            for (int i = 0; i < poly.size(); i++) {
                float[] a = poly.get(i), b = poly.get((i + 1) % poly.size());
                float da = a[0] * plane[0] + a[1] * plane[1] + a[2] * plane[2] - plane[3];
                float db = b[0] * plane[0] + b[1] * plane[1] + b[2] * plane[2] - plane[3];
                if (da >= 0) out.add(a);
                if ((da >= 0) != (db >= 0)) {
                    float t = da / (da - db);
                    float[] m = new float[6];
                    for (int j = 0; j < 6; j++) m[j] = a[j] + (b[j] - a[j]) * t;
                    out.add(m);
                }
            }
            return out;
        }
    }

    final SplittableRandom r = new SplittableRandom(0x3B5F);
    int checks, singular, zeroNormal, cutWhole, cutSome, onPlane, nanPlane, smallPoly, moved;

    static void same(float a, float b, String what) {
        assertEquals(Float.floatToIntBits(a), Float.floatToIntBits(b), () -> what + ": " + a + " / " + b);
    }

    void same(float[] a, float[] b, String what) {
        if (a == null || b == null) {
            assertTrue(a == null && b == null, what + ": null on one side");
            return;
        }
        assertEquals(a.length, b.length, what + " length");
        for (int i = 0; i < a.length; i++) same(a[i], b[i], what + " [" + i + "]");
        checks++;
    }

    void same(Vector3f a, Vector3f b, String what) {
        same(a.x, b.x, what + " x");
        same(a.y, b.y, what + " y");
        same(a.z, b.z, what + " z");
        checks++;
    }

    float f(double lo, double hi) {
        return (float) (lo + r.nextDouble() * (hi - lo));
    }

    // a part's pose: a door leaf's (turned about y, slid), a turn about any axis, scaled (once in a while flat:
    // not invertible), or sixteen numbers
    Matrix4f pose() {
        int k = r.nextInt(10);
        Matrix4f m = new Matrix4f();
        if (k == 0) return m;
        if (k == 1) {
            for (int c = 0; c < 4; c++) for (int w = 0; w < 4; w++) m.setRowColumn(w, c, f(-2, 2));
            return m;
        }
        m.translate(f(-2, 2), f(-2, 2), f(-2, 2));
        if (k < 6) m.rotateY(f(-3.2, 3.2));
        else m.rotateXYZ(f(-3.2, 3.2), f(-3.2, 3.2), f(-3.2, 3.2));
        if (r.nextInt(5) == 0) m.scale(f(-2, 2), f(-2, 2), f(-2, 2));
        if (r.nextInt(40) == 0) {
            m.scale(1, 0, 1);
            singular++;
        }
        return m;
    }

    // a hole's mesh: the normal (once in a while zero), polygons of 0 to 6 vertices (x, y, z around the centre, u, v,
    // the sixth)
    float[] mesh() {
        List<Float> l = new ArrayList<>();
        boolean zero = r.nextInt(30) == 0;
        if (zero) zeroNormal++;
        for (int i = 0; i < 3; i++) l.add(zero ? 0F : f(-1, 1));
        int polys = r.nextInt(4);
        for (int p = 0; p < polys; p++) {
            int n = r.nextInt(8) == 0 ? r.nextInt(3) : 3 + r.nextInt(4);
            if (n < 3) smallPoly++;
            l.add((float) n);
            for (int i = 0; i < n; i++) {
                l.add(f(-0.3, 0.3));
                l.add(f(-0.3, 0.3));
                l.add(f(-0.3, 0.3));
                l.add(f(0, 1));
                l.add(f(0, 1));
                l.add(f(0, 1));
            }
        }
        float[] m = new float[l.size()];
        for (int i = 0; i < m.length; i++) m[i] = l.get(i);
        return m;
    }

    // the part's cut: none, or planes in its space (through the model's vertices exactly, about it, NaN once in a while)
    float[][] cut(float[] model) {
        if (r.nextInt(3) == 0) return null;
        float[][] p = new float[1 + r.nextInt(3)][];
        for (int i = 0; i < p.length; i++) {
            float nx = f(-1, 1), ny = f(-1, 1), nz = f(-1, 1), d = f(-1, 1);
            int k = r.nextInt(6);
            if (k == 0 && model.length > 4 && model[3] > 0) {
                // exactly through the first vertex: da = 0 there
                d = model[4] * nx + model[5] * ny + model[6] * nz;
                onPlane++;
            } else if (k == 1) {
                d = Float.NaN;
                nanPlane++;
            } else if (k == 2) {
                // above all: nothing kept
                d = 1e6F;
            }
            p[i] = new float[] {nx, ny, nz, d};
        }
        return p;
    }

    @Test
    void geometryAsBefore() {
        for (int run = 0; run < 20000; run++) {
            Matrix4f pose = pose();
            Vector3f c = new Vector3f(f(0, 3), f(0, 3), f(0, 3));
            float[] mesh = mesh();
            float[] keepMesh = mesh.clone();
            Old o = new Old(pose, new Vector3f(c), mesh);
            Vector3f center = new Vector3f();
            float[] model = PartHoleMesh.toPart(pose, new Vector3f(c), mesh, center);
            same(mesh, keepMesh, "the mesh untouched");
            same(o.model, model, "model");
            assertNotSame(mesh, model);
            same(o.center, center, "center");
            for (int f = 0; f < 3; f++) {
                Matrix4f now = r.nextInt(4) == 0 ? pose : pose();
                float[][] planes = cut(o.model);
                float[][] planesNew = planes == null ? null : Old.copy(planes);
                o.place(now, planes);
                Matrix4f placed = new Matrix4f(now);
                float[][] cut = planesNew == null ? null : PartHoleMesh.copy(planesNew);
                Vector3f cn = new Vector3f(), nn = new Vector3f();
                float[] m = PartHoleMesh.place(placed, cut, center, model, cn, nn);
                same(o.mesh, m, "placed mesh");
                same(o.c, cn, "c");
                same(o.n, nn, "n");
                if (m == null) cutWhole++;
                else if (planes != null) cutSome++;
                moved++;
                // Perf's numbers
                Matrix4f prev = r.nextInt(5) == 0 ? null : pose();
                same(Old.poseDiff(now, prev), PartHoleMesh.poseDiff(now, prev), "poseDiff");
                float[][] other = r.nextInt(3) == 0 ? planes : cut(o.model);
                if (other != null && planes != null && other.length == planes.length && r.nextBoolean())
                    other[r.nextInt(other.length)] = new float[] {1, 2, 3};
                same(Old.cutDiff(planes, other), PartHoleMesh.cutDiff(planes, other), "cutDiff");
                same(Old.cutDiff(other, planes), PartHoleMesh.cutDiff(other, planes), "cutDiff the other way");
                if (planes != null) {
                    float[][] a = Old.copy(planes), b = PartHoleMesh.copy(planes);
                    for (int i = 0; i < a.length; i++) {
                        same(a[i], b[i], "copy");
                        assertNotSame(planes[i], b[i]);
                    }
                }
                checks++;
            }
        }
        System.out.println("PartHoleMeshSameTest: " + checks + " checks; moved " + moved + ", cut away whole " + cutWhole + ", cut in part "
                + cutSome + "; planes through a vertex " + onPlane + ", NaN planes " + nanPlane + "; poses not invertible " + singular
                + ", zero normals " + zeroNormal + ", polygons under 3 vertices " + smallPoly);
        assertTrue(cutWhole > 1000 && cutSome > 1000 && onPlane > 1000 && nanPlane > 1000 && singular > 100 && zeroNormal > 100
                && smallPoly > 1000, "coverage");
    }

    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("PartHoleMeshSameTest: bytes for 1000 calls each interpreted (into the part, placed): old " + String.join(" ", old)
                + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            PartHoleMeshSameTest x = new PartHoleMeshSameTest();
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
        }
    }

    private static volatile Object sink;

    // Follow now as it holds its geometry (the same fields as Old: the object is Follow's on both sides)
    static final class Now {
        float[] model;
        Vector3f center;
        Matrix4f placed;
        float[][] cut;
        float[] mesh;
        Vector3f c, n;
    }

    // side 0: 6756c7c's Follow; 1: Follow now (its own c, center and n as it makes them, PartHoleMesh's work)
    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        int m = 1000;
        Matrix4f pose = new Matrix4f().translate(0.5F, 0, 0).rotateY(0.7F), now = new Matrix4f().translate(0.4F, 0, 0).rotateY(0.9F);
        float[] mesh = {0, 0, 1, 4, -0.1F, -0.1F, 0, 0, 0, 0, 0.1F, -0.1F, 0, 1, 0, 0, 0.1F, 0.1F, 0, 1, 1, 0, -0.1F, 0.1F, 0, 0, 1, 0};
        float[][] planes = {{1, 0, 0, -5}};
        Old[] olds = new Old[m];
        Now[] nows = new Now[m];
        StringBuilder out = new StringBuilder();
        for (int stage = 0; stage < 2; stage++) {
            long b0 = bean.getThreadAllocatedBytes(tid);
            for (int i = 0; i < m; i++) {
                if (stage == 0) {
                    Vector3f c = new Vector3f(0.5F, 1, 0.5F);
                    if (side == 0) olds[i] = new Old(pose, c, mesh);
                    else {
                        Now h = nows[i] = new Now();
                        h.center = new Vector3f();
                        h.model = PartHoleMesh.toPart(pose, c, mesh, h.center);
                        h.placed = new Matrix4f(pose);
                        h.mesh = mesh;
                    }
                } else if (side == 0) {
                    // Old.place keeps c and n in fields; its cut copy and placed as Follow.place makes them
                    olds[i].place(now, planes);
                    sink = olds[i].mesh;
                } else {
                    Now h = nows[i];
                    h.placed = new Matrix4f(now);
                    h.cut = PartHoleMesh.copy(planes);
                    Vector3f c = new Vector3f(), n = new Vector3f();
                    h.mesh = PartHoleMesh.place(h.placed, h.cut, h.center, h.model, c, n);
                    sink = h.mesh;
                }
            }
            long b1 = bean.getThreadAllocatedBytes(tid);
            out.append(stage == 0 ? "" : " ").append(b1 - b0);
        }
        return out.toString();
    }
}
