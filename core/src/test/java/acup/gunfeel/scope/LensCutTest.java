package acup.gunfeel.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LensCutTest {
    private static final float[] EYE = new float[3];

    private static float[][] rim(int points, float radius, float z, boolean back) {
        float[][] rim = new float[points][];
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * (back ? points - i : i) / points;
            rim[i] = new float[] {(float) Math.cos(a) * radius, (float) Math.sin(a) * radius, -z};
        }
        return rim;
    }

    // of a flat polygon that faces the eye
    private static double area(float[][] p) {
        double sum = 0;
        for (int i = 0; i < p.length; i++) {
            float[] a = p[i], b = p[(i + 1) % p.length];
            sum += a[0] * b[1] - b[0] * a[1];
        }
        return Math.abs(sum) / 2;
    }

    private static List<float[][]> cut(LensCut lens, float[][] polygon) {
        List<float[][]> out = new ArrayList<>();
        lens.cut(polygon, out::add);
        return out;
    }

    private static float[][] square(float x, float y, float half, float z) {
        return new float[][] {{x - half, y - half, -z, 0, 0}, {x + half, y - half, -z, 1, 0}, {x + half, y + half, -z, 1, 1}, {x - half, y + half, -z, 0, 1}};
    }

    @Test
    void theHoleIsTheLensSeenFromTheEye() {
        for (boolean back : new boolean[] {false, true}) {
            var lens = new LensCut(EYE, rim(32, 0.1F, 0.25F, back));
            // twice as far, the hole is twice as wide
            var left = cut(lens, square(0, 0, 1, 0.5F));
            double hole = area(rim(32, 0.2F, 0.5F, false));
            assertEquals(4 - hole, left.stream().mapToDouble(LensCutTest::area).sum(), 1e-4);
        }
    }

    @Test
    void whatIsBesideItIsLeftAsItIs() {
        var lens = new LensCut(EYE, rim(32, 0.1F, 0.25F, false));
        float[][] beside = square(2, 0, 0.5F, 0.5F);
        var left = cut(lens, beside);
        assertEquals(1, left.size());
        assertSame(beside, left.getFirst());
    }

    @Test
    void whatIsBehindTheLensIsGone() {
        assertTrue(cut(new LensCut(EYE, rim(32, 0.1F, 0.25F, false)), square(0.05F, 0, 0.05F, 0.5F)).isEmpty());
    }

    @Test
    void whatIsBehindTheEyeStays() {
        float[][] behind = square(0, 0, 0.1F, -0.5F);
        assertEquals(area(behind), cut(new LensCut(EYE, rim(32, 0.1F, 0.25F, false)), behind).stream().mapToDouble(LensCutTest::area).sum(), 1e-6);
    }

    // the eye need not be the origin
    @Test
    void theEyeMayBeElsewhere() {
        float[] eye = {3, -2, 5};
        float[][] rim = rim(32, 0.1F, 0.25F, false), square = square(0.1F, 0, 0.5F, 0.5F);
        double at = cut(new LensCut(EYE, rim), square).stream().mapToDouble(LensCutTest::area).sum();
        for (float[][] all : new float[][][] {rim, square}) for (float[] p : all) for (int i = 0; i < 3; i++) p[i] += eye[i];
        assertEquals(at, cut(new LensCut(eye, rim), square).stream().mapToDouble(LensCutTest::area).sum(), 1e-4);
        assertTrue(at < 1 - 0.05);
    }

    @Test
    void theTextureGoesAlong() {
        for (float[][] piece : cut(new LensCut(EYE, rim(24, 0.1F, 0.25F, false)), square(0.1F, -0.05F, 0.5F, 0.6F))) for (float[] v : piece) {
            assertEquals((v[0] + 0.4F) / 1F, v[3], 1e-4);
            assertEquals((v[1] + 0.55F) / 1F, v[4], 1e-4);
        }
    }

    // a tilted lens and any triangles: no point of what is left is in the hole, and none outside it is lost
    @Test
    void noPointIsLostOrLeft() {
        Random random = new Random(7);
        float[][] rim = rim(16, 0.1F, 0.25F, false);
        for (float[] p : rim) p[2] += p[0] * 0.3F;
        var lens = new LensCut(EYE, rim);
        for (int n = 0; n < 200; n++) {
            float[][] t = new float[3][];
            for (int i = 0; i < 3; i++) t[i] = new float[] {random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, -0.3F - random.nextFloat()};
            var left = cut(lens, t);
            for (int k = 0; k < 20; k++) {
                float a = random.nextFloat(), b = random.nextFloat() * (1 - a), c = 1 - a - b;
                float x = t[0][0] * a + t[1][0] * b + t[2][0] * c, y = t[0][1] * a + t[1][1] * b + t[2][1] * c, z = t[0][2] * a + t[1][2] * b + t[2][2] * c;
                float sx = x / -z, sy = y / -z;
                Boolean seen = in(project(rim), sx, sy);
                if (seen == null) continue;
                boolean covered = false, edge = false;
                for (float[][] piece : left) {
                    Boolean at = in(project(piece), sx, sy);
                    if (at == null) edge = true;
                    else covered |= at;
                }
                if (!edge) assertEquals(!seen, covered, "triangle " + n + " point " + k);
            }
        }
    }

    private static float[][] project(float[][] p) {
        float[][] out = new float[p.length][];
        for (int i = 0; i < p.length; i++) out[i] = new float[] {p[i][0] / -p[i][2], p[i][1] / -p[i][2]};
        return out;
    }

    // null: too near the edge to tell
    private static Boolean in(float[][] p, float x, float y) {
        int plus = 0, minus = 0;
        for (int i = 0; i < p.length; i++) {
            float[] a = p[i], b = p[(i + 1) % p.length];
            double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
            if (l < 1e-6) continue;
            double d = ((b[0] - a[0]) * (y - a[1]) - (b[1] - a[1]) * (x - a[0])) / l;
            if (Math.abs(d) < 1e-4) return null;
            if (d > 0) plus++;
            else minus++;
        }
        return plus == 0 || minus == 0;
    }
}
