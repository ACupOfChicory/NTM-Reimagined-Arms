package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** GroupTriangles and BoxEdgeOrder against what ModelMeshCapture and BoxEdges had, word for word */
class GroupTrianglesSameTest {
    private static float[] oldSurface(float[] quads, float us, float vs, float uo, float vo) {
        float[] triangles=new float[quads.length/32*30]; int at=0;
        for(int face=0;face<quads.length;face+=32) for(int v:new int[]{0,1,2,0,2,3}) {
            int p=face+v*8;
            for(int a=0;a<3;a++) triangles[at++]=quads[p+a];
            triangles[at++]=quads[p+3]*us+uo; triangles[at++]=quads[p+4]*vs+vo;
        }
        return triangles;
    }

    private static float[] oldNormalized(float[] q, float[] bounds) {
        ArrayList<Float> data = new ArrayList<>();
        for (int face = 0; face < q.length; face += 32) {
            triangle(data, q, face, 0, 8, 16, bounds);
            triangle(data, q, face, 0, 16, 24, bounds);
        }
        float[] triangles = new float[data.size()];
        for (int i = 0; i < triangles.length; i++) triangles[i] = data.get(i);
        return triangles;
    }

    private static void triangle(ArrayList<Float> out, float[] q, int base, int a, int b, int c, float[] bounds) {
        double ux = q[base + b] - q[base + a], uy = q[base + b + 1] - q[base + a + 1], uz = q[base + b + 2] - q[base + a + 2];
        double vx = q[base + c] - q[base + a], vy = q[base + c + 1] - q[base + a + 1], vz = q[base + c + 2] - q[base + a + 2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        if (nx * nx + ny * ny + nz * nz < 1e-18) return;
        for (int vertex : new int[] {a, b, c}) for (int axis = 0; axis < 3; axis++) {
            float span=bounds[axis+3]-bounds[axis];
            out.add(span==0?0:Math.clamp((q[base+vertex+axis]-bounds[axis])/span,0,1));
        }
    }

    private static void same(float[] old, float[] now, String what) {
        assertEquals(old.length, now.length, what);
        for (int i = 0; i < old.length; i++) assertEquals(Float.floatToRawIntBits(old[i]), Float.floatToRawIntBits(now[i]), what + " #" + i);
    }

    @Test
    void groups() {
        var random = new Random(0x6e0);
        int total = 0;
        for (int i = 0; i < 3000; i++) {
            int faces = random.nextInt(12);
            float[] q = new float[faces * 32];
            for (int k = 0; k < q.length; k++) q[k] = random.nextInt(4) == 0 ? random.nextInt(3) * .5F : random.nextFloat() * 4 - 2;
            // degenerate faces: all on a point or a line, or nearly so
            for (int f = 0; f < faces; f++) if (random.nextInt(5) == 0) for (int v = 1; v < 4; v++) for (int a = 0; a < 3; a++)
                q[f * 32 + v * 8 + a] = q[f * 32 + a] + (a == 0 ? v * (random.nextBoolean() ? 1e-10F : 0) : 0);
            float[] bounds = new float[6];
            for (int a = 0; a < 3; a++) {
                bounds[a] = -2 + random.nextFloat();
                bounds[a + 3] = random.nextInt(6) == 0 ? bounds[a] : bounds[a] + random.nextFloat() * 4;
            }
            same(oldNormalized(q, bounds), GroupTriangles.normalized(q, bounds), "normalized " + i);
            float us = random.nextFloat() * 2, vs = random.nextFloat() * 2, uo = random.nextFloat() - .5F, vo = random.nextFloat() - .5F;
            if (i % 9 == 0) us = Float.NaN;
            same(oldSurface(q, us, vs, uo, vo), GroupTriangles.surface(q, us, vs, uo, vo), "surface " + i);
            total += faces;
        }
        assertTrue(total > 10000);
    }

    /** BoxEdges.learn as it was: its order, or null where it was off */
    private static int[] oldLearn(double[] e, double x0, double x1, double y0, double y1, double z0, double z1) {
        int[] o = new int[72];
        for (int i = 0; i < 72; i++) {
            double lo = i % 3 == 0 ? x0 : i % 3 == 1 ? y0 : z0, hi = i % 3 == 0 ? x1 : i % 3 == 1 ? y1 : z1;
            if (Double.compare(e[i], lo) == 0) o[i] = 0;
            else if (Double.compare(e[i], hi) == 0) o[i] = 1;
            else {
                return null;
            }
        }
        return o;
    }

    @Test
    void boxEdges() {
        var random = new Random(0xed6e);
        double[] values = { 0, -0.0, .5, 1, -1, Double.NaN, Math.nextUp(1.0), 1e-300 };
        for (int i = 0; i < 20000; i++) {
            double[] c = new double[6];
            for (int a = 0; a < 6; a++) c[a] = random.nextInt(3) == 0 ? values[random.nextInt(values.length)] : random.nextDouble();
            double[] e = new double[72];
            for (int k = 0; k < 72; k++) e[k] = random.nextBoolean() ? c[(k % 3) * 2] : c[(k % 3) * 2 + 1];
            if (random.nextInt(3) == 0) e[random.nextInt(72)] = values[random.nextInt(values.length)];
            var old = oldLearn(e, c[0], c[1], c[2], c[3], c[4], c[5]);
            var now = BoxEdgeOrder.learn(e, c[0], c[1], c[2], c[3], c[4], c[5]);
            assertArrayEquals(old, now, "" + i);
        }
    }
}
