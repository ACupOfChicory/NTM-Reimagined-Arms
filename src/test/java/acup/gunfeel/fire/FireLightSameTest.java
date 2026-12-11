package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

/**
 * FireLight with its scratch arrays kept picks the lights FireLightOld (it as it was) picked, frame by frame: the same
 * numbers, the same grid, through grids going coarser and finer, alike strengths and places, a few fires and hundreds.
 */
class FireLightSameTest {
    @Test
    void theSameLightsFrameByFrame() {
        for (long seed = 1; seed <= 6; seed++) {
            Random r = new Random(seed);
            FireLight.clear();
            FireLightOld.clear();
            double[][] fires = new double[500][];
            for (int k = 0; k < fires.length; k++)
                fires[k] = new double[] {-40 + r.nextInt(80) + (r.nextBoolean() ? 0.5 : r.nextDouble()), 64 + r.nextInt(4), -40 + r.nextInt(80) + r.nextDouble(),
                        r.nextBoolean() ? 1.0 : 0.05 + r.nextDouble() * 2, r.nextInt(5)};
            for (int f = 0; f < 300; f++) {
                // how many burn rises and falls (a few, then hundreds, then a few: the grid coarser and back)
                int n = (int) (250 + 245 * Math.sin(f * 0.05 + seed)) + (f % 50 == 0 ? 0 : r.nextInt(5));
                n = Math.max(0, Math.min(fires.length, n));
                for (int k = 0; k < n; k++) {
                    double[] c = fires[k];
                    double s = c[3] * (r.nextInt(4) == 0 ? 1.0 : 0.8 + 0.4 * r.nextDouble());
                    FireLight.candidate(c[0], c[1], c[2], s, (int) c[4]);
                    FireLightOld.candidate(c[0], c[1], c[2], s, (int) c[4]);
                }
                Vec3 cam = new Vec3(Math.sin(f * 0.03) * 20, 70, Math.cos(f * 0.03) * 20);
                FireLight.pick(cam.x, cam.y, cam.z, false);
                FireLightOld.pick(cam);
                String at = "seed " + seed + " frame " + f + " (" + n + " fires)";
                assertEquals(FireLightOld.grid(), FireLight.grid(), at + ": grid");
                assertEquals(FireLightOld.count(), FireLight.count(), at + ": count");
                assertArrayEquals(FireLightOld.lights(), FireLight.lights(), at + ": lights");
            }
        }
        FireLight.clear();
        FireLightOld.clear();
    }
}
