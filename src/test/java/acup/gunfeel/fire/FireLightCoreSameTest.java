package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

/**
 * Core's FireLight (the camera as three numbers, the stand's flag a parameter) picks the lights OldFireLight (26.2's as
 * it was) picked, frame by frame, bit for bit: the lights, their count, the grid, and the stand's counts (flickers, grid
 * changes, moved lights) with the stand on and off; still fires and flame bullets' moving ones, a few and hundreds.
 */
class FireLightCoreSameTest {
    @Test
    void theSameLightsAndCountsFrameByFrame() {
        long counted = 0;
        for (long seed = 1; seed <= 8; seed++) {
            boolean stand = seed % 4 != 0;
            Random r = new Random(seed);
            FireLight.clear();
            OldFireLight.clear();
            OldFireLight.stand = stand;
            zero();
            double[][] fires = new double[500][];
            for (int k = 0; k < fires.length; k++)
                fires[k] = new double[] {-40 + r.nextInt(80) + (r.nextBoolean() ? 0.5 : r.nextDouble()), 64 + r.nextInt(4), -40 + r.nextInt(80) + r.nextDouble(),
                        r.nextBoolean() ? 1.0 : r.nextInt(9) == 0 ? 0.005 : 0.05 + r.nextDouble() * 2, r.nextInt(5)};
            for (int f = 0; f < 300; f++) {
                int n = (int) (250 + 245 * Math.sin(f * 0.05 + seed)) + (f % 50 == 0 ? 0 : r.nextInt(5));
                n = Math.max(0, Math.min(fires.length, n));
                for (int k = 0; k < n; k++) {
                    double[] c = fires[k];
                    double s = c[3] * (r.nextInt(4) == 0 ? 1.0 : 0.8 + 0.4 * r.nextDouble());
                    FireLight.candidate(c[0], c[1], c[2], s, (int) c[4]);
                    OldFireLight.candidate(c[0], c[1], c[2], s, (int) c[4]);
                }
                // flame bullets: none, one, more than MOVING
                int bullets = r.nextInt(5);
                for (int k = 0; k < bullets; k++) {
                    double x = r.nextGaussian() * 30, y = 64 + r.nextDouble() * 10, z = r.nextGaussian() * 30, s = 0.3 + r.nextDouble();
                    FireLight.candidate(x, y, z, s, k, true);
                    OldFireLight.candidate(x, y, z, s, k, true);
                }
                Vec3 cam = new Vec3(Math.sin(f * 0.03) * 20 + r.nextDouble(), 70, Math.cos(f * 0.03) * 20);
                FireLight.pick(cam.x, cam.y, cam.z, stand);
                OldFireLight.pick(cam);
                String at = "seed " + seed + " frame " + f + " (" + n + " fires, " + bullets + " bullets)";
                assertEquals(OldFireLight.grid(), FireLight.grid(), at + ": grid");
                assertEquals(OldFireLight.count(), FireLight.count(), at + ": count");
                assertArrayEquals(OldFireLight.lights(), FireLight.lights(), at + ": lights");
                assertEquals(OldFireLight.standFlickers, FireLight.standFlickers, at + ": flickers");
                assertEquals(OldFireLight.standGridChanges, FireLight.standGridChanges, at + ": grid changes");
                assertEquals(OldFireLight.standMovedLights, FireLight.standMovedLights, at + ": moved lights");
            }
            if (stand) counted += FireLight.standFlickers + FireLight.standGridChanges + FireLight.standMovedLights;
            else assertEquals(0, FireLight.standFlickers + FireLight.standGridChanges + FireLight.standMovedLights, "stand off counts nothing");
        }
        // the counts were taken (not all zero, else the comparison of them says nothing)
        assertTrue(counted > 0, "stand counts taken: " + counted);
        FireLight.clear();
        OldFireLight.clear();
        zero();
    }

    private static void zero() {
        FireLight.standFlickers = FireLight.standGridChanges = FireLight.standMovedLights = 0;
        OldFireLight.standFlickers = OldFireLight.standGridChanges = OldFireLight.standMovedLights = 0;
    }
}
