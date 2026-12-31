package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import com.hbm.particle.casing.Casing;
import com.hbm.particle.casing.CasingShape;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

/** How many of NTM's casings are drawn: the nearest casingMax of those in view, by squared distance. */
class CasingCullTest {
    @Test
    void theLimitKeepsTheNearestMax() {
        Random r = new Random(7);
        double[] d2 = new double[300];
        for (int i = 0; i < d2.length; i++) d2[i] = r.nextDouble() * 2000;
        for (int max : new int[] {1, 5, 96, 299}) {
            double limit = CasingLimits.nearest(d2, d2.length, max);
            int kept = 0;
            double farthestKept = 0, nearestLeft = Double.MAX_VALUE;
            for (double d : d2) {
                if (d <= limit) {
                    kept++;
                    farthestKept = Math.max(farthestKept, d);
                } else nearestLeft = Math.min(nearestLeft, d);
            }
            assertEquals(max, kept, "max " + max);
            assertTrue(farthestKept < nearestLeft, "max " + max + ": a nearer one left out");
        }
    }

    @Test
    void noLimitBelowZeroOrWhenThereAreFewer() {
        double[] d2 = {4, 1, 9};
        assertEquals(Double.MAX_VALUE, CasingLimits.nearest(d2, 3, -1));
        assertEquals(Double.MAX_VALUE, CasingLimits.nearest(d2, 3, 3));
        assertEquals(Double.MAX_VALUE, CasingLimits.nearest(d2, 3, 96));
        assertEquals(1, CasingLimits.nearest(d2, 3, 1));
        assertTrue(CasingLimits.nearest(d2, 3, 0) < 0, "0: none drawn");
    }

    @Test
    void onlyTheFirstNCountWhenTheArrayIsLonger() {
        double[] d2 = {9, 1, 4, 0.5, 0.25};
        assertEquals(4, CasingLimits.nearest(d2, 3, 2));
    }

    // a frame of casings as NTM's CasingParticleGroup.Frame has it: five floats each (the place, the yaw, the pitch)
    private static final class Frame {
        final Casing[] casings;
        final float[] poses;
        final int[] lights;
        final int count;
        final List<float[]> places = new ArrayList<>();

        // more room than casings, as NTM's arrays have
        Frame(int count, float reach, long seed) {
            Random r = new Random(seed);
            this.count = count;
            casings = new Casing[count + 7];
            poses = new float[(count + 7) * 5];
            lights = new int[count + 7];
            for (int i = 0; i < count; i++) {
                casings[i] = new Casing("c" + i, CasingShape.STRAIGHT, 1.3F, r.nextFloat() * 9, 1.1F, new int[] {i}, 1F, 1F, 240);
                poses[i * 5] = (r.nextFloat() - 0.5F) * reach;
                poses[i * 5 + 1] = r.nextFloat() * 4 - 2;
                poses[i * 5 + 2] = (r.nextFloat() - 0.5F) * reach;
                poses[i * 5 + 3] = r.nextFloat() * 360;
                poses[i * 5 + 4] = r.nextFloat() * 360;
                lights[i] = i * 16;
                places.add(java.util.Arrays.copyOfRange(poses, i * 5, i * 5 + 5));
            }
        }

        double d2(int i) {
            float[] p = places.get(i);
            float x = p[0], y = p[1] + lift(i), z = p[2];
            return (double) x * x + (double) y * y + (double) z * z;
        }

        private float lift(int i) {
            return all[i].meshLift();
        }

        Casing[] all;

        // the casings left to NTM, by their place in the frame at first
        List<Integer> keep(int max, IntPredicate taken) {
            int before = Config.casingMax;
            all = casings.clone();
            try {
                Config.casingMax = max;
                CameraRenderState cam = new CameraRenderState();
                cam.pos = Vec3.ZERO;
                cam.cullFrustum = null;
                int kept = CasingCull.keep(casings, poses, lights, count, cam, taken);
                List<Integer> out = new ArrayList<>();
                for (int k = 0; k < kept; k++) {
                    int i = casings[k].tint(0);
                    out.add(i);
                    assertEquals(i * 16, lights[k], "its light goes with it");
                    assertArrayEquals(places.get(i), java.util.Arrays.copyOfRange(poses, k * 5, k * 5 + 5), "its pose goes with it");
                }
                for (int k = kept; k < casings.length; k++) assertNull(casings[k], "NTM clears only what it counts");
                assertEquals(out.stream().sorted().toList(), out, "in NTM's order");
                return out;
            } finally {
                Config.casingMax = before;
            }
        }

        long near() {
            all = casings.clone();
            return IntStream.range(0, count).filter(i -> d2(i) <= CasingCull.FAR * CasingCull.FAR).count();
        }
    }

    @Test
    void theFrameDrawsTheNearestMaxWithinFarOnly() {
        Frame f = new Frame(400, 120, 3);
        assertTrue(f.near() > 120, "the test needs more than 96 within reach: " + f.near());
        List<Integer> got = f.keep(96, i -> false);
        assertEquals(96, got.size());
        assertEquals(96, CasingCull.drawn());
        assertEquals(400, CasingCull.alive());
        double farthest = got.stream().mapToDouble(f::d2).max().orElseThrow();
        for (int i = 0; i < f.count; i++) if (!got.contains(i)) assertTrue(f.d2(i) >= farthest, "a nearer casing left out");
    }

    @Test
    void noLimitStillLeavesOutThoseTooFar() {
        Frame f = new Frame(400, 120, 4);
        long near = f.near();
        assertEquals(near, f.keep(-1, i -> false).size());
        assertTrue(near < f.count);
    }

    @Test
    void zeroDrawsNone() {
        assertEquals(0, new Frame(50, 20, 5).keep(0, i -> false).size());
    }

    @Test
    void fewerThanTheLimitAreAllDrawnWhenNear() {
        assertEquals(10, new Frame(10, 20, 6).keep(96, i -> false).size());
    }

    // those the GPU takes are gone from NTM's arrays, and only those in view are offered to it
    @Test
    void theGpusAreNotNtms() {
        Frame f = new Frame(300, 160, 7);
        long near = f.near();
        List<Integer> offered = new ArrayList<>();
        List<Integer> left = f.keep(-1, i -> {
            offered.add(i);
            return i % 3 != 0;
        });
        assertEquals(near, offered.size());
        assertEquals(offered.stream().filter(i -> i % 3 == 0).toList(), left);
    }

    @Test
    void theModelStandsWhereTheLimitMeasures() {
        Frame f = new Frame(20, 60, 8);
        for (int i = 0; i < f.count; i++) {
            PoseStack s = new PoseStack();
            CasingCull.place(s, f.casings[i], f.poses, i * 5);
            var m = s.last().pose();
            assertEquals(f.poses[i * 5], m.m30());
            assertEquals(f.poses[i * 5 + 1] + f.casings[i].meshLift(), m.m31());
            assertEquals(f.poses[i * 5 + 2], m.m32());
            // a case's length goes along its scale: a unit along the model's y is 0.05 of the scale long
            assertEquals(0.05F * f.casings[i].scaleY(), m.transformDirection(new org.joml.Vector3f(0, 1, 0)).length(), 1e-5F);
        }
    }
}
