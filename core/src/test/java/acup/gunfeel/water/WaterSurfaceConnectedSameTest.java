package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// WaterSurfaceBase.connected against the 26.2 code it came from: the same reads of the world (every top call with its
// arguments, in order), the same count and the same allow, bit for bit.
class WaterSurfaceConnectedSameTest {
    private static final double T = 0.12;
    // shared-corner offsets around the 0.12 tolerance, exact where the corner below them is 0
    private static final double[] STEPS = {0, 0.05, T, -T, Math.nextUp(T), Math.nextDown(T), -Math.nextUp(T),
            -Math.nextDown(T), 0.3, -0.3};

    // A made-up world: two surfaces per column (an upper one, and a lower one top finds when asked under the upper),
    // some columns with none. Pure in its arguments, so both versions see the same world for the same reads.
    private static final class World implements WaterSurfaceBase.Top {
        final int x0, z0, size;
        final double[][] upper, lower; // [cell] -> NW, SW, SE, NE; null: no surface
        final double[] upperY;
        final List<long[]> calls = new ArrayList<>();

        World(SplittableRandom r, int cx, int cz, int span) {
            x0 = cx - span - 1;
            z0 = cz - span - 1;
            size = 2 * span + 3;
            upper = new double[size * size][];
            lower = new double[size * size][];
            upperY = new double[size * size];
            boolean exact = r.nextBoolean(); // corners at 0 make the steps exact
            int style = r.nextInt(4);
            // heights at the grid's vertices, shared by the four cells round each
            double[] v = new double[(size + 1) * (size + 1)];
            for (int i = 0; i < v.length; i++) v[i] = exact ? 0 : 64 + r.nextDouble() * (style == 0 ? 0.1 : 1);
            double holes = style == 1 ? 0.3 : style == 2 ? 0 : 0.08;
            for (int z = 0; z < size; z++)
                for (int x = 0; x < size; x++) {
                    int k = z * size + x;
                    if (r.nextDouble() < holes) continue;
                    double[] c = new double[5];
                    // NW, SW, SE, NE: vertices (x, z), (x, z+1), (x+1, z+1), (x+1, z)
                    int[] vx = {x, x, x + 1, x + 1}, vz = {z, z + 1, z + 1, z};
                    for (int i = 0; i < 4; i++) {
                        double step = style == 3 || r.nextDouble() < 0.4 ? STEPS[r.nextInt(STEPS.length)] : 0;
                        c[i] = v[vz[i] * (size + 1) + vx[i]] + step;
                    }
                    c[4] = exact ? 0 : 64;
                    upper[k] = c;
                    upperY[k] = (exact ? 0 : 64) - 0.5 + r.nextDouble();
                    if (r.nextDouble() < 0.5) {
                        double[] l = c.clone();
                        for (int i = 0; i < 5; i++) l[i] -= 3;
                        lower[k] = l;
                    }
                }
        }

        @Override
        public double[] top(int x, int z, double y, int below) {
            calls.add(new long[] {x, z, Double.doubleToRawLongBits(y), below});
            int i = x - x0, j = z - z0;
            if (i < 0 || j < 0 || i >= size || j >= size) return null;
            int k = j * size + i;
            double[] found = y >= upperY[k] ? upper[k] : lower[k];
            return found == null ? null : found.clone();
        }
    }

    private static void same(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        int span = r.nextInt(WaterSurfaceBase.MAX_SPAN + 1);
        int cx = r.nextInt(-30_000_000, 30_000_000), cz = r.nextInt(-30_000_000, 30_000_000);
        World old = new World(new SplittableRandom(seed ^ 0x5EED), cx, cz, span);
        World now = new World(new SplittableRandom(seed ^ 0x5EED), cx, cz, span);
        int side = 2 * span + 1, extra = r.nextInt(4);
        double[] sentinel = {-1};
        double[][] allowOld = new double[side * side + extra][], allowNow = new double[side * side + extra][];
        java.util.Arrays.fill(allowOld, sentinel);
        java.util.Arrays.fill(allowNow, sentinel);
        // twice on the same arrays: what a call leaves must not change the next one
        for (int call = 0; call < 2; call++) {
            double y = (r.nextBoolean() ? 0 : 64) - 1 + 2 * r.nextDouble();
            String at = "seed " + seed + " call " + call + " span " + span;
            int a = WaterSurfaceConnectedOld.connected(old, cx, cz, y, allowOld, span);
            int b = WaterSurfaceBase.connected(now, cx, cz, y, allowNow, span);
            assertEquals(a, b, at + ": count");
            assertEquals(old.calls.size(), now.calls.size(), at + ": top calls");
            for (int i = 0; i < old.calls.size(); i++) assertArrayEquals(old.calls.get(i), now.calls.get(i), at + ": top call " + i);
            for (int i = 0; i < allowOld.length; i++) {
                if (allowOld[i] == sentinel) { assertSame(sentinel, allowNow[i], at + ": untouched " + i); continue; }
                if (allowOld[i] == null) { assertNull(allowNow[i], at + ": allow " + i); continue; }
                assertNotNull(allowNow[i], at + ": allow " + i);
                assertEquals(5, allowNow[i].length);
                for (int c = 0; c < 5; c++)
                    assertEquals(Double.doubleToRawLongBits(allowOld[i][c]), Double.doubleToRawLongBits(allowNow[i][c]), at + ": allow " + i + "/" + c);
            }
            old.calls.clear();
            now.calls.clear();
        }
    }

    @Test void sixtyThousandSeededSurfaces() {
        for (long seed = 0; seed < 60_000; seed++) same(seed);
    }

    // The whole 25 x 25 square, flat and connected: the queue's full length, the edges of the square.
    @Test void fullSquareAtMaxSpan() {
        int span = WaterSurfaceBase.MAX_SPAN, side = 2 * span + 1;
        WaterSurfaceBase.Top flat = (x, z, y, below) -> new double[] {0, 0, 0, 0, 0};
        double[][] allow = new double[side * side][];
        assertEquals(side * side, WaterSurfaceBase.connected(flat, 5, -7, 0.5, allow, span));
        assertEquals(side * side, WaterSurfaceConnectedOld.connected(flat, 5, -7, 0.5, allow, span));
    }

    // Exactly 0.12 apart is still one surface, one ulp more is not.
    @Test void toleranceIsInclusive() {
        double[][] allow = new double[9][];
        WaterSurfaceBase.Top step = (x, z, y, below) -> x == 0 ? new double[] {0, 0, 0, 0, 0}
                : new double[] {T, T, T, T, 0};
        // the middle column is flat at 0, the columns either side 0.12 up: all nine cells are one surface
        assertEquals(9, WaterSurfaceBase.connected(step, 0, 0, 0, allow, 1));
        assertEquals(9, WaterSurfaceConnectedOld.connected(step, 0, 0, 0, allow, 1));
        WaterSurfaceBase.Top over = (x, z, y, below) -> x == 0 ? new double[] {0, 0, 0, 0, 0}
                : new double[] {Math.nextUp(T), Math.nextUp(T), Math.nextUp(T), Math.nextUp(T), 0};
        // one ulp past 0.12 only the middle column stays
        assertEquals(3, WaterSurfaceBase.connected(over, 0, 0, 0, allow, 1));
        assertEquals(3, WaterSurfaceConnectedOld.connected(over, 0, 0, 0, allow, 1));
    }
}
