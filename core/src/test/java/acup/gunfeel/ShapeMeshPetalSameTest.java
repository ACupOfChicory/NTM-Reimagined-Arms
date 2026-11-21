package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

class ShapeMeshPetalSameTest {
    private static final float TAU = (float) (Math.PI * 2);
    private static final float[] START_ANGLES = {-1, 0, TAU, -TAU};
    private static final float[] SPANS = {0, 1e-7F, .01F, 1, TAU - .0002F, TAU - .0001F, TAU, TAU + .001F};
    private final ShapeMesh actual = new ShapeMesh();
    private final ShapeMeshPetalOld old = new ShapeMeshPetalOld();
    private int calls;
    private int minK = Integer.MAX_VALUE, maxK;
    private long nanCoordinates;

    private void reset() {
        actual.reset();
        old.reset();
    }

    private void petal(float ox, float oy, float r0, float r1, float a0, float a1, float gap, float rad, int ci, int co, float feather) {
        int k = petalK(r1, a1 - a0);
        minK = Math.min(minK, k);
        maxK = Math.max(maxK, k);
        int firstCoordinate = old.n * 2;
        actual.feather = old.feather = feather;
        old.petal(ox, oy, r0, r1, a0, a1, gap, rad, ci, co);
        actual.petal(ox, oy, r0, r1, a0, a1, gap, rad, ci, co);
        calls++;
        boolean zeroRadius = r0 == 0 || r1 == 0;
        same(old, actual, calls, zeroRadius);
        if (zeroRadius) {
            for (int i = firstCoordinate; i < old.n * 2; i++) {
                if (Float.isNaN(old.xy[i])) nanCoordinates++;
            }
        }
    }

    private static int petalK(float r1, float span) {
        return Math.max(2, (int) Math.ceil(Math.abs(span) * Math.max(r1, 4) / 2.5F)) + 8;
    }

    private static void bits(float expected, float actual, String label, int call, int at) {
        bits(expected, actual, label, call, at, false);
    }

    private static void bits(float expected, float actual, String label, int call, int at, boolean nanEqualsNaN) {
        if (nanEqualsNaN && Float.isNaN(expected) && Float.isNaN(actual)) return;
        int a = Float.floatToRawIntBits(expected), b = Float.floatToRawIntBits(actual);
        if (a != b) fail(label + "[" + at + "] call=" + call + " expected=0x" + Integer.toHexString(a)
                + " actual=0x" + Integer.toHexString(b));
    }

    private static void same(ShapeMesh expected, ShapeMesh actual, int call, boolean nanEqualsNaN) {
        assertEquals(expected.n, actual.n, "vertex count at call " + call);
        for (int i = 0; i < expected.n * 2; i++) bits(expected.xy[i], actual.xy[i], "xy", call, i, nanEqualsNaN);
        for (int i = 0; i < expected.n; i++) {
            if (expected.col[i] != actual.col[i]) fail("col[" + i + "] call=" + call
                    + " expected=" + expected.col[i] + " actual=" + actual.col[i]);
        }
        bits(expected.minX, actual.minX, "minX", call, 0, nanEqualsNaN);
        bits(expected.minY, actual.minY, "minY", call, 0, nanEqualsNaN);
        bits(expected.maxX, actual.maxX, "maxX", call, 0, nanEqualsNaN);
        bits(expected.maxY, actual.maxY, "maxY", call, 0, nanEqualsNaN);
    }

    @Test
    void twoHundredThousandSeededPetalsReuseTheSameMeshes() {
        Random random = new Random(0x5233623250455441L);
        for (int i = 0; i < 200_000; i++) {
            // Mix short and long edges in each accumulated batch, then reuse all storage after reset.
            if (i % 4 == 0) reset();
            float scale = i % 11 == 0 ? 1e-6F : i % 17 == 0 ? 1000 : 100;
            float r0 = (.01F + random.nextFloat()) * scale, r1 = (.01F + random.nextFloat()) * scale;
            float a0 = (random.nextFloat() - .5F) * 80;
            float span = .00001F + random.nextFloat() * 6.4F;
            float gap = i % 5 == 0 ? 0 : random.nextFloat() * scale * 2;
            float rad = i % 7 == 0 ? 0 : random.nextFloat() * scale * 2;
            petal((random.nextFloat() - .5F) * scale, (random.nextFloat() - .5F) * scale,
                    r0, r1, a0, a0 + span, gap, rad, random.nextInt(), random.nextInt(), switch (i % 3) {
                        case 0 -> 0;
                        case 1 -> .5F;
                        default -> 4;
                    });
        }
        assertEquals(200_000, calls);
    }

    @Test
    void boundaryPetalsWithAndWithoutReset() {
        float[][] radii = {{.01F, .01F}, {.01F, 1}, {1, .01F}, {1, 1}, {20, 10}, {1e-8F, 2e-8F},
                {0.000099F, .0001F}, {.0001F, .000101F}, {1, 1000}, {999, 1000}};
        boundaryPetals(radii);
        assertEquals(17_280, calls);
        assertEquals(8 + 2, minK, "minimum segs is 2");
        System.out.println("boundary k min=" + minK + " max=" + maxK);
    }

    @Test
    void zeroRadiusPetalsWithAndWithoutReset() {
        // rad/r can be NaN when r is zero; its sign depends on JIT, so accept any NaN sign/payload.
        // RadialLooks cannot reach this geometry: its radii are always positive.
        boundaryPetals(new float[][] {{0, 1}, {1, 0}, {0, 0}});
        assertEquals(5184, calls);
        assertTrue(nanCoordinates > 0, "zero-radius cases must exercise NaN coordinates");
        assertEquals(8 + 2, minK, "minimum segs is 2");
        System.out.println("zero-radius NaN coordinates=" + nanCoordinates);
        System.out.println("zero-radius k min=" + minK + " max=" + maxK);
    }

    private void boundaryPetals(float[][] radii) {
        for (boolean clear : new boolean[] {false, true}) {
            for (float[] rr : radii) for (float a0 : START_ANGLES) for (float span : SPANS) for (float gap : new float[] {0, 3, 100}) {
                for (float rad : new float[] {0, 4, 1000}) for (float feather : new float[] {0, .5F, 4}) {
                    if (clear || calls % 3 == 0) reset();
                    petal(-7.5F, 13.25F, rr[0], rr[1], a0, a0 + span, gap, rad, 0x803377EE, 0xFFAA5511, feather);
                }
            }
        }
    }

    @Test
    void everyPetalsAndGlassCallFromRadialLooks() throws Exception {
        ShapeMesh probe = new ShapeMesh() {
            @Override
            public void petal(float ox, float oy, float r0, float r1, float a0, float a1, float gap, float rad, int ci, int co) {
                ShapeMeshPetalSameTest.this.petal(ox, oy, r0, r1, a0, a1, gap, rad, ci, co, feather);
            }
        };
        for (String style : new String[] {"petals", "glass"}) {
            Method draw = RadialLooks.class.getDeclaredMethod(style, RadialLooks.Frame.class, ShapeMesh.class, boolean.class);
            draw.setAccessible(true);
            for (int n = 1; n <= 16; n++) for (float h : new float[] {0, .5F, 1}) {
                for (float any : new float[] {0, .5F, 1}) {
                    reset();
                    RadialLooks.Frame f = new RadialLooks.Frame();
                    f.n = n;
                    f.step = RadialDial.TAU / n;
                    f.open = 1;
                    f.any = any;
                    f.acc = 0xFF8C1A;
                    f.h = new float[n];
                    Arrays.fill(f.h, h);
                    Arrays.fill(f.in, 1);
                    draw.invoke(null, f, probe, true);
                }
            }
        }
        assertEquals(5712, calls);
        // Count the requested k for every call, including full spans that delegate to sector().
        float maxPetalsRadius = RadialDial.R_OUT - 5 + 9;
        float maxGlassRadius = RadialDial.R_OUT + 2;
        assertEquals(petalK(Math.max(maxPetalsRadius, maxGlassRadius), RadialDial.TAU), maxK,
                "maximum k from RadialLooks petals/glass at n=1, h=1");
        System.out.println("RadialLooks petals/glass k min=" + minK + " max=" + maxK);
    }

    @Test
    void resampleAtExactlyOneMicropixel() throws Exception {
        // Exactly 1e-6F survives sqrt(x*x) as the same float, so < and <= must differ here.
        List<Vector2f> edge = List.of(new Vector2f(0, 0), new Vector2f(1e-6F, 0));
        Method before = ShapeMeshPetalOld.class.getDeclaredMethod("resample", List.class, int.class);
        before.setAccessible(true);
        Vector2f[] expected = (Vector2f[]) before.invoke(null, edge, 3);
        Field points = ShapeMesh.class.getDeclaredField("petalEdge");
        Field size = ShapeMesh.class.getDeclaredField("edgeSize");
        points.setAccessible(true);
        size.setAccessible(true);
        actual.petal(0, 0, 10, 20, 0, 1, 0, 0, -1, -1);
        float[] scratch = (float[]) points.get(actual);
        scratch[0] = scratch[1] = scratch[3] = 0;
        scratch[2] = 1e-6F;
        size.setInt(actual, 2);
        float[] result = new float[6];
        Method after = ShapeMesh.class.getDeclaredMethod("resample", float[].class, int.class);
        after.setAccessible(true);
        after.invoke(actual, result, 3);
        assertEquals(Float.floatToRawIntBits(.5e-6F), Float.floatToRawIntBits(expected[1].x));
        for (int i = 0; i < 3; i++) {
            bits(expected[i].x, result[i * 2], "resample.x", 0, i);
            bits(expected[i].y, result[i * 2 + 1], "resample.y", 0, i);
        }
    }
}
