package acup.gunfeel.hitmarker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * The damage indicator as it was (HitMarkerIndicatorOld, HitMarkerStateOld: the square's every pixel and its atan2
 * each frame, a map of pixels, a fill per pixel) and as it is (the ring's directions worked out once, an array, a
 * row's run of one colour filled at once): the same pixels put in the same order, and the same picture drawn of
 * several arcs at once, each pixel painted once.
 */
class HitMarkerIndicatorSameTest {
    private static final double[] DIRS = {0, -0.0, 1e-300, 42, -42, 42.000000001, 180, -180, 359.9999999, 360, 720.5, -1e9, 1e300,
            Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, 90 - 1e-13};
    private static final double[] TIMES = {-1, -0.0, 0, 0.3, 10.999, 11, 11.0000001, 20, 32.9999, 33, 40, Double.NaN};

    private static List<Integer> puts(boolean old, double dir, double t, boolean[] shown) {
        List<Integer> p = new ArrayList<>();
        HitMarkerLook.Pixel out = (x, y, c) -> {
            p.add(x);
            p.add(y);
            p.add(c);
        };
        shown[0] = old ? HitMarkerIndicatorOld.indicator(dir, t, out) : HitMarkerLook.indicator(dir, t, out);
        return p;
    }

    @Test
    void theSamePixelsPutInTheSameOrder() {
        Random r = new Random(1212);
        int cases = 0, pixels = 0;
        List<double[]> all = new ArrayList<>();
        for (double d : DIRS) for (double t : TIMES) all.add(new double[] {d, t});
        for (int i = 0; i < 4000; i++) all.add(new double[] {r.nextDouble() * 1440 - 720, r.nextDouble() * 36 - 1});
        // the ring's every pixel at an arc's edge: directions on the pixels' own
        for (int i = 0; i < 2000; i++) all.add(new double[] {r.nextInt(360) + (r.nextBoolean() ? 42 : -42) + r.nextGaussian() * 1e-9, r.nextInt(12)});
        for (double[] c : all) {
            boolean[] a = new boolean[1], b = new boolean[1];
            List<Integer> old = puts(true, c[0], c[1], a), neu = puts(false, c[0], c[1], b);
            assertEquals(a[0], b[0], "dir " + c[0] + " t " + c[1] + ": shown");
            assertEquals(old, neu, "dir " + c[0] + " t " + c[1]);
            cases++;
            pixels += old.size() / 3;
        }
        assertTrue(cases > 6000 && pixels > 400_000, cases + " cases, " + pixels + " pixels");
    }

    @Test
    void theSamePictureOfSeveralArcs() {
        Random r = new Random(77);
        long oldFills = 0, newFills = 0, painted = 0;
        for (int run = 0; run < 400; run++) {
            HitMarkerStateOld old = new HitMarkerStateOld();
            HitMarkerState state = new HitMarkerState();
            HitMarkerStateTest.Drawing a = new HitMarkerStateTest.Drawing(() -> old.lastDir), b = new HitMarkerStateTest.Drawing(() -> state.lastDir);
            double px = r.nextGaussian() * 20, pz = r.nextGaussian() * 20;
            int hurts = 1 + r.nextInt(8);
            for (int h = 0; h < hurts; h++) {
                old.tick = state.tick = r.nextInt(40);
                old.pt = r.nextDouble();
                // close together (the arcs overlapping) or anywhere round
                double ang = h > 0 && r.nextBoolean() ? r.nextGaussian() * 0.5 : r.nextDouble() * Math.PI * 2, d = 1 + r.nextDouble() * 30;
                double fx = px + Math.sin(ang) * d, fz = pz + Math.cos(ang) * d;
                float yaw = r.nextInt(720) - 360;
                old.damage(new Object(), true, true, new HitMarkerStateOld.Vec3(fx, fz), px, pz, yaw);
                state.damage(fx, fz, state.tick + old.pt);
            }
            for (int frame = 0; frame < 6; frame++) {
                double now = 30 + frame * 3 + r.nextDouble(), yaw = r.nextDouble() * 720 - 360;
                double x = px + r.nextGaussian(), z = pz + r.nextGaussian();
                int cx = r.nextInt(2000), cy = r.nextInt(1200);
                old.draw(now, cx, cy, yaw, x, z, a);
                b.yaw = yaw;
                b.x = x;
                b.z = z;
                if (state.hasHurts()) state.indicators(now, cx, cy, b, b);
                state.marker(now, cx, cy, b);
                String at = "run " + run + " frame " + frame;
                assertEquals(a.pixels, b.pixels, at);
                for (List<Integer> p : b.pixels.values()) assertEquals(2, p.size(), at + ": a pixel painted once");
                assertEquals(Float.floatToIntBits(old.lastDir), Float.floatToIntBits(state.lastDir), at + ": last direction");
                assertTrue(b.fills <= a.fills, at + ": fills");
                oldFills += a.fills;
                newFills += b.fills;
                painted += b.pixels.size();
                a.pixels.clear();
                b.pixels.clear();
                a.fills = b.fills = 0;
            }
        }
        assertTrue(painted > 200_000, "pixels " + painted);
        assertTrue(newFills < oldFills, "fills " + oldFills + " -> " + newFills);
        System.out.println("[indicator] pixels " + painted + ", fills " + oldFills + " -> " + newFills);
    }
}
