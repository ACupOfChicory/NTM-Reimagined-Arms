package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelBox;
import acup.gunfeel.ModelMesh;
import net.minecraft.world.phys.Vec3;

/**
 * FireBody in core reads a body's parts for the fire on it as it did on 26.2 (FireBodyOld): bodies of one part and of
 * many, turned every way, parts within and over each other, flat ones, meshes in their boxes, none at all; points on
 * them by area, their outer skin made again as poses move (one a frame), let go when no longer used, a point's nearest
 * place on them (from outside and inside), parts by name; every number the same.
 */
class FireBodyCoreTest {
    private static final String[] NAMES = {"head", "body", "left_arm", "right_arm", "left_leg", "right_leg", "tail"};

    // a part: at a place near the body's, its three edges turned (a box) or now and then not square, flat or a point
    private static ModelBox box(Random r, double ox, double oy, double oz, long mesh) {
        double a = r.nextDouble() * 6.3, b = (r.nextDouble() - 0.5) * 3, sx = 0.05 + r.nextDouble() * 0.8, sy = 0.05 + r.nextDouble() * 1.2, sz = 0.05 + r.nextDouble() * 0.8;
        double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
        double[] u = {ca * sx, 0, sa * sx}, v = {-sa * sb * sy, cb * sy, ca * sb * sy}, w = {-sa * cb * sz, -sb * sz, ca * cb * sz};
        int odd = r.nextInt(12);
        if (odd == 0) v = new double[] {0, 0, 0};
        else if (odd == 1) w = new double[] {u[0] * 0.5, u[1] * 0.5, u[2] * 0.5};
        else if (odd == 2) for (int k = 0; k < 3; k++) w[k] += r.nextGaussian() * 0.2;
        else if (odd == 3) w = new double[] {-w[0], -w[1], -w[2]};
        String part = NAMES[r.nextInt(NAMES.length)];
        var m = new ModelBox(part, ox + r.nextGaussian() * 0.5, oy + r.nextDouble() * 1.8, oz + r.nextGaussian() * 0.5, u[0], u[1], u[2], v[0], v[1], v[2], w[0], w[1], w[2]);
        return mesh == 0 ? m : m.withMesh(mesh);
    }

    private static long mesh(Random r) {
        float[] t = new float[9 * (1 + r.nextInt(6))];
        float lo = r.nextFloat() * 0.4F, span = 0.1F + r.nextFloat() * (1 - lo - 0.1F);
        for (int i = 0; i < t.length; i++) t[i] = lo + r.nextFloat() * span;
        return ModelMesh.register(new ModelMesh(t)).id();
    }

    @Test
    void bodiesAsOn262() {
        Random r = new Random(47);
        long[] meshes = new long[8];
        for (int i = 0; i < meshes.length; i++) meshes[i] = mesh(r);
        FireBodyOld.clearSkins();
        FireBody.clearSkins();
        long now = 5000;
        int evens = 0, insides = 0, nulls = 0, unknownMesh = 0;
        double[] oa = new double[6], ob = new double[6];
        for (int body = 0; body < 400; body++) {
            String at = "body " + body;
            double ox = r.nextGaussian() * 300, oy = 60 + r.nextDouble() * 40, oz = r.nextGaussian() * 300;
            List<ModelBox> boxes = new ArrayList<>();
            int parts = r.nextInt(10) == 0 ? 0 : r.nextInt(4) == 0 ? 1 : 2 + r.nextInt(r.nextBoolean() ? 8 : 40);
            for (int i = 0; i < parts; i++) {
                long m = r.nextInt(5) == 0 ? meshes[r.nextInt(meshes.length)] : r.nextInt(40) == 0 ? 12345 + r.nextInt(9) : 0;
                if (m != 0 && ModelMesh.get(m) == null) unknownMesh++;
                boxes.add(box(r, ox, oy, oz, m));
            }
            var a = FireBodyOld.of(boxes);
            var b = FireBody.of(boxes);
            if (a == null) {
                assertNull(b, at);
                nulls++;
                continue;
            }
            assertEquals(a.n, b.n, at);
            assertArrayEquals(a.box, b.box, at + " box");
            assertArrayEquals(a.part, b.part, at + " part");
            assertEquals(a.total(), b.total(), 0, at + " total");
            for (int k = 0; k < 40; k++) {
                float r0 = r.nextInt(30) == 0 ? 1F : r.nextFloat(), r1 = r.nextFloat(), r2 = r.nextFloat();
                a.sample(r0, r1, r2, oa);
                b.sample(r0, r1, r2, ob);
                assertArrayEquals(oa, ob, at + " sample");
                int i = r.nextInt(a.n);
                double x = r.nextDouble() * 1.4 - 0.2, y = r.nextDouble(), z = r.nextDouble();
                a.at(i, x, y, z, oa);
                b.at(i, x, y, z, ob);
                assertArrayEquals(oa, ob, at + " at");
                a.centre(i, oa);
                b.centre(i, ob);
                assertArrayEquals(oa, ob, at + " centre");
                String name = NAMES[r.nextInt(NAMES.length)];
                int nth = r.nextInt(4);
                assertEquals(a.find(name, nth), b.find(name, nth), at + " find");
                // a point near the body: now and then inside a part (its centre, a bit off)
                double px, py, pz;
                if (r.nextInt(3) == 0) {
                    a.at(i, 0.2 + r.nextDouble() * 0.6, 0.2 + r.nextDouble() * 0.6, 0.2 + r.nextDouble() * 0.6, oa);
                    px = oa[0];
                    py = oa[1];
                    pz = oa[2];
                    insides++;
                } else {
                    px = ox + r.nextGaussian();
                    py = oy + r.nextDouble() * 2.5 - 0.3;
                    pz = oz + r.nextGaussian();
                }
                assertArrayEquals(a.nearest(new Vec3(px, py, pz)), b.nearest(px, py, pz), at + " nearest");
            }
            // the skin: some frames of this body (and of an earlier id), poses held, time on now and then by a lot
            int id = r.nextInt(6) == 0 ? body - 1 : body;
            long seed = r.nextLong();
            var ra = new FireRng(seed);
            var rb = new FireRng(seed);
            for (int f = 0; f < 12; f++) {
                now += r.nextInt(8) == 0 ? 150 : r.nextInt(3);
                if (r.nextInt(20) == 0) now -= 300;
                FireBodyOld.frame(now);
                FireBody.frame(now);
                for (int k = 0; k < 6; k++) {
                    boolean ea = a.even(id, now, ra, oa), eb = b.even(id, now, rb, ob);
                    assertEquals(ea, eb, at + " frame " + f + " even");
                    assertArrayEquals(oa, ob, at + " frame " + f + " even");
                    if (ea) evens++;
                }
            }
        }
        assertTrue(evens > 5000 && insides > 2000 && nulls > 20 && unknownMesh > 0, evens + " " + insides + " " + nulls + " " + unknownMesh);
        FireBodyOld.clearSkins();
        FireBody.clearSkins();
    }
}
