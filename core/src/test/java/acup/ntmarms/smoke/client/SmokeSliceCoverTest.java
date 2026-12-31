package acup.ntmarms.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.ntmarms.smoke.SmokeGrid;
import acup.ntmarms.smoke.SmokeKind;

/** The slices give their depth where the smoke before them is dense, and nowhere else: met by rays, as SmokeCoverTest's. */
class SmokeSliceCoverTest {
    private static final int RAYS = 1500;

    // the light left up to the first covering quad the ray meets (with it), and past the whole cloud; NaN: it meets none
    private static double[] ray(SmokeSliceMesh.Mesh m, boolean[] covers, int axis, double[] o, double[] d) {
        int ua = axis == 0 ? 1 : 0, va = axis == 2 ? 1 : 2;
        double first = Double.POSITIVE_INFINITY;
        for (int i = 0; i < m.count(); i++) {
            if (!covers[i]) continue;
            int c = i * 12;
            double t = (m.corners()[c + axis] - o[axis]) / d[axis], u = o[ua] + d[ua] * t - m.corners()[c + ua], v = o[va] + d[va] * t - m.corners()[c + va];
            if (t >= 0.05 && u >= 0 && u < 1 && v >= 0 && v < 1) first = Math.min(first, t);
        }
        double all = SmokeCoverTest.slices(m, axis, o, d, 1e9);
        return new double[] {first == Double.POSITIVE_INFINITY ? Double.NaN : SmokeCoverTest.slices(m, axis, o, d, first + 1e-6), all};
    }

    private static void check(String what, SmokeGrid g, double far) {
        SplittableRandom dice = new SplittableRandom(11);
        int met = 0, early = 0, dense = 0, lost = 0, thin = 0;
        for (int place = 0; place < 12; place++) {
            double turn = dice.nextDouble(2 * Math.PI), up = dice.nextDouble(1.2);
            double[] o = {12.5 + far * Math.cos(turn) * Math.cos(up), g.oy() + 1.6 + far * Math.sin(up), 12.5 + far * Math.sin(turn) * Math.cos(up)};
            int axis = SmokeSliceMesh.axis(g, 0, 0, 0, o[0], o[1], o[2], 12.5 - o[0], g.oy() + 1 - o[1], 12.5 - o[2], -1);
            var m = SmokeSliceMesh.build(g, axis, 0xFFFFFF, o[0], o[1], o[2]);
            boolean[] covers = new boolean[m.count()];
            for (int q : SmokeSliceCover.quads(m, axis, o[0], o[1], o[2])) covers[q] = true;
            for (int r = 0; r < RAYS / 12; r++) {
                double[] d = {12.5 + dice.nextDouble(-7, 7) - o[0], g.oy() + dice.nextDouble(0.2, 5) - o[1], 12.5 + dice.nextDouble(-7, 7) - o[2]};
                if (Math.abs(d[axis]) < 1e-3) continue;
                double[] left = ray(m, covers, axis, o, d);
                if (!Double.isNaN(left[0])) {
                    met++;
                    if (left[0] > 0.7) early++;
                }
                if (left[1] < 0.1) {
                    dense++;
                    if (Double.isNaN(left[0])) lost++;
                }
                if (left[1] > 0.8 && !Double.isNaN(left[0])) thin++;
            }
        }
        assertTrue(met > 100 && dense > 100, what + ": rays that meet it " + met + ", dense " + dense);
        // between a quad's corners a ray may go by a little less smoke than its middle
        assertTrue(early <= met * 0.02, what + ": of " + met + " covers " + early + " with most of the light still through");
        assertTrue(thin <= met * 0.005, what + ": " + thin + " covers at the thin edge");
        assertTrue(lost <= dense * 0.02, what + ": of " + dense + " rays the cloud stops " + lost + " meet no cover");
    }

    @Test
    void coversWhereItIsDense() {
        for (int ticks : new int[] {60, 200}) for (double far : new double[] {14, 40}) {
            check("smoke " + ticks + " from " + far, SmokeCoverTest.grown(SmokeKind.SMOKE, ticks, false), far);
            check("smoke at a wall " + ticks + " from " + far, SmokeCoverTest.grown(SmokeKind.SMOKE, ticks, true), far);
        }
    }

    /** the eye in the cloud: both ways from it, and the quads next to it do not cover */
    @Test
    void theEyeInTheCloud() {
        SmokeGrid g = SmokeCoverTest.grown(SmokeKind.SMOKE, 200, false);
        double[] o = {12.5, g.oy() + 1.6, 12.5};
        var m = SmokeSliceMesh.build(g, 0, 0xFFFFFF, o[0], o[1], o[2]);
        int[] covers = SmokeSliceCover.quads(m, 0, o[0], o[1], o[2]);
        assertTrue(Arrays.stream(covers).anyMatch(q -> m.corners()[q * 12] > o[0]) && Arrays.stream(covers).anyMatch(q -> m.corners()[q * 12] < o[0]), "one way only");
        boolean[] is = new boolean[m.count()];
        for (int q : covers) is[q] = true;
        for (double side : new double[] {-1, 1}) assertTrue(ray(m, is, 0, o, new double[] {side, 0.01, 0.01})[0] <= SmokeSliceCover.THROUGH + 0.15);
    }

    @Test
    void nothingNoCover() {
        assertEquals(0, SmokeSliceCover.quads(new SmokeSliceMesh.Mesh(new float[0], new int[0], new float[0], 0), 1, 0, 0, 0).length);
    }
}
