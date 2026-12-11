package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

/**
 * FireLight's lights stay put while the fires burn up and down (the owner 11-20: with many small fires on the screen the
 * light flickered): each light off its first place by less than FireLdl.MOVE, its level by less than FireLdl.BAND.
 */
class FireLightTest {
    private static final Vec3 CAM = new Vec3(0.5, 76, 6.5);

    // the fires' lights of a frame (a stream's flying over them, its own light last, left out)
    private static double[] frame(int fires, int cols, Random r, boolean stream, int f) {
        for (int k = 0; k < fires; k++) FireLight.candidate(-13.5 + 3 * (k % cols), 64.6, 14.5 + 3 * (k / cols), 0.5 + 0.3 * r.nextDouble(), 0);
        if (stream) FireLight.candidate(-15 + (f * 2.5) % 30, 65.5, 20 + 4 * Math.sin(f * 0.3), 1.5, 0, true);
        FireLight.pick(CAM.x, CAM.y, CAM.z, false);
        double[] l = FireLight.lights();
        if (stream) {
            assertEquals(1.5, l[l.length - 4 + 0] - (-15 + (f * 2.5) % 30) + 1.5, 1e-9, "the stream's light last, where it is");
            return java.util.Arrays.copyOf(l, l.length - FireLight.STRIDE);
        }
        return l;
    }

    private static void steady(int fires, int cols) {
        steady(fires, cols, false);
    }

    private static void steady(int fires, int cols, boolean stream) {
        FireLight.clear();
        Random r = new Random(fires);
        double[] first = null;
        for (int f = 0; f < 60; f++) {
            double[] l = frame(fires, cols, r, stream, f);
            assertTrue(l.length / FireLight.STRIDE <= FireLight.MAX);
            // the grid settles in a few frames (one step finer a frame at most)
            if (f < 5) continue;
            if (first == null) {
                first = l;
                continue;
            }
            assertEquals(first.length, l.length, fires + " fires: the lights' count changed in frame " + f);
            // each light to the first frame's nearest it, as FireLdl holds them (their order is the strongest first)
            for (int o = 0; o < l.length; o += FireLight.STRIDE) {
                int near = -1;
                double best = Double.MAX_VALUE;
                for (int p = 0; p < first.length; p += FireLight.STRIDE) {
                    double dx = l[o] - first[p], dy = l[o + 1] - first[p + 1], dz = l[o + 2] - first[p + 2], dd = dx * dx + dy * dy + dz * dz;
                    if (dd < best) {
                        best = dd;
                        near = p;
                    }
                }
                assertTrue(best < FireLdl.MOVE * FireLdl.MOVE, fires + " fires: light " + o / FireLight.STRIDE + " moved in frame " + f);
                assertTrue(Math.abs(l[o + 3] - first[near + 3]) < FireLdl.BAND, fires + " fires: light " + o / FireLight.STRIDE + "'s level in frame " + f);
            }
        }
        FireLight.clear();
    }

    @Test
    void manySmallFiresKeepTheirLights() {
        steady(30, 6);
        steady(60, 10);
        steady(100, 10);
    }

    @Test
    void aStreamFlyingOverManyFiresLeavesTheirLights() {
        // the owner on X2218: «а ещё моргание вернулось»: a stream's light went through the fires' cells
        steady(30, 6, true);
        steady(60, 10, true);
        steady(100, 10, true);
    }

    @Test
    void fewFiresFarApartALightEach() {
        FireLight.clear();
        for (int k = 0; k < 4; k++) FireLight.candidate(10.0 * k, 64.6, 20, 1.0, 0);
        FireLight.pick(CAM.x, CAM.y, CAM.z, false);
        double[] l = FireLight.lights();
        assertEquals(4, l.length / FireLight.STRIDE);
        assertEquals(0, FireLight.grid());
        FireLight.clear();
    }
}
