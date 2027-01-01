package acup.ntmarms.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.GrenadeKind;

// What a fragment grenade throws and where: the numbers, the rays' directions, and how many fragments a creature stops.
class FragTest {
    private static final List<FragSpec> ALL = List.of(FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY);
    private static final double[][] FLIGHTS = {{0, 0, 1}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0.3, -0.7, 0.64}, {-5, 0.2, 2}};
    private static final FragSpread.Sight CLEAR = (x, y, z) -> true;

    // ---- the rays

    @Test
    void raysGoEveryWayAndTheRestAhead() {
        double[] out = new double[3];
        for (FragSpec spec : ALL) for (double[] f : FLIGHTS) for (long seed = 0; seed < 100; seed++) {
            int n = FragSpec.RAYS, even = FragPattern.even(spec, n);
            double[] sum = new double[3];
            for (int i = 0; i < n; i++) {
                FragPattern.direction(spec, seed, i, n, f[0], f[1], f[2], out);
                assertEquals(1, Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]), 1e-9);
                double c = (out[0] * f[0] + out[1] * f[1] + out[2] * f[2]) / Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
                if (i >= even) assertTrue(c >= Math.cos(Math.toRadians(spec.aheadDegrees() / 2)) - 1e-9, "a ray ahead at " + c);
                else for (int a = 0; a < 3; a++) sum[a] += out[a];
            }
            // those every way alike pull to no side
            assertTrue(Math.sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2]) < 0.2 * even, "they lean");
        }
        assertEquals(36, FragPattern.even(FragSpec.AIRBURST, 48));
        assertEquals(14, FragPattern.even(FragSpec.AP, 48));
    }

    // no side of the sphere is left empty: whichever way one looks, a ray goes within 50 degrees of it
    @Test
    void noSideIsEmpty() {
        double[] out = new double[3], d = new double[3];
        for (long seed = 0; seed < 50; seed++) for (int k = 0; k < 200; k++) {
            FragPattern.turned(99, k, k, 200, -1, 1, 0, 0, 1, d);
            double best = -1;
            for (int i = 0; i < FragSpec.RAYS; i++) {
                FragPattern.direction(FragSpec.AIRBURST, seed, i, FragSpec.RAYS, 0, 0, 1, out);
                best = Math.max(best, out[0] * d[0] + out[1] * d[1] + out[2] * d[2]);
            }
            assertTrue(best > Math.cos(Math.toRadians(50)), "empty by " + Math.toDegrees(Math.acos(best)));
        }
    }

    @Test
    void theSeedMakesTheSameRays() {
        double[] a = new double[3], b = new double[3];
        for (FragSpec spec : ALL) for (int i = 0; i < FragSpec.RAYS; i++) {
            FragPattern.direction(spec, 77, i, FragSpec.RAYS, 0.3F, -0.5F, 0.8F, a);
            FragPattern.direction(spec, 77, i, FragSpec.RAYS, 0.3F, -0.5F, 0.8F, b);
            assertArrayEquals(a, b);
            FragPattern.direction(spec, 78, i, FragSpec.RAYS, 0.3F, -0.5F, 0.8F, b);
            assertFalse(java.util.Arrays.equals(a, b));
        }
    }

    // ---- how many meet a creature

    // a standing man, the middle of him (ahead, aside) of a burst at the height of his chest
    private static double[] man(double ahead, double aside) {
        return new double[] {aside - 0.3, -1.2, ahead - 0.3, aside + 0.3, 0.6, ahead + 0.3};
    }

    // the share of the whole damage he takes, the mean of many bursts
    private static double share(FragSpec spec, double ahead, double aside, FragSpread.Sight sight) {
        double come = FragSpread.expected(spec, 0, 0, 0, 0, 0, 1, man(ahead, aside), 0, sight), sum = 0;
        for (int i = 0; i < 4000; i++) sum += spec.damage(FragSpread.thrown(come, i * 7919L, 0)) / spec.damage();
        return sum / 4000;
    }

    @Test
    void theAirburstReachesEverySide() {
        for (FragSpec s : List.of(FragSpec.AIRBURST, FragSpec.INCENDIARY)) {
            for (double[] at : new double[][] {{1.5, 0}, {3, 0}, {0, 1.5}, {-1.5, 0}, {-1, 1}}) assertTrue(share(s, at[0], at[1], CLEAR) > 0.97, at[0] + " " + at[1]);
            assertEquals(0.92, share(s, 0, 2, CLEAR), 0.06);
            assertEquals(0.5, share(s, 0, 3, CLEAR), 0.07);
            assertEquals(0.5, share(s, -3, 0, CLEAR), 0.07);
            assertEquals(0.64, share(s, 5, 0, CLEAR), 0.08);
            assertEquals(0.18, share(s, 0, 5, CLEAR), 0.05);
            assertEquals(0, share(s, 0, 6.6, CLEAR));
            assertEquals(0, share(s, 7, 0, CLEAR));
        }
    }

    @Test
    void theApGoesAheadAndFar() {
        for (double d : new double[] {1.5, 2, 3, 4, 5}) assertTrue(share(FragSpec.AP, d, 0, CLEAR) > 0.95, "ahead " + d);
        assertEquals(0.75, share(FragSpec.AP, 8, 0, CLEAR), 0.1);
        assertTrue(share(FragSpec.AP, 0, 2, CLEAR) < 0.25, "aside");
        assertTrue(share(FragSpec.AP, -2, 0, CLEAR) < 0.25, "behind");
        // burst its two blocks short of one it goes by a block aside of: most of it is still theirs
        assertTrue(share(FragSpec.AP, 3, 0.8, CLEAR) > 0.8);
    }

    // near its shooter: nothing back or aside, and as good as ever ahead
    @Test
    void theForwardBurstSparesWhoIsBehindIt() {
        for (FragSpec s : List.of(FragSpec.AIRBURST, FragSpec.INCENDIARY)) {
            FragSpec f = s.forward();
            for (double[] at : new double[][] {{-1, 0}, {-3, 0}, {-5, 0}, {-2, 1}, {0, 1.5}}) assertEquals(0, share(f, at[0], at[1], CLEAR), at[0] + " " + at[1]);
            for (double d : new double[] {1, 2, 3, 4}) assertTrue(share(f, d, 0, CLEAR) > 0.95, "ahead " + d);
            assertTrue(share(f, 2.5, 1.5, CLEAR) > 0.9);
            double[] out = new double[3];
            for (int i = 0; i < FragSpec.RAYS; i++) {
                FragPattern.direction(f, 5, i, FragSpec.RAYS, 0, 0, 1, out);
                assertTrue(out[2] >= Math.cos(Math.toRadians(45)) - 1e-9);
            }
        }
    }

    // the numbers fall with the distance and never jump up
    @Test
    void fartherIsFewer() {
        for (FragSpec s : ALL) for (double[] way : new double[][] {{0, 1}, {-1, 0}}) {
            double last = Double.MAX_VALUE;
            for (double d = 0.8; d < 7; d += 0.1) {
                double now = FragSpread.expected(s, 0, 0, 0, 0, 0, 1, man(way[0] * d, way[1] * d), 0, CLEAR);
                assertTrue(now <= last + 0.05, s.kind() + " at " + d + ": " + now + " after " + last);
                last = now;
            }
        }
    }

    @Test
    void coverTakesItsShare() {
        double all = FragSpread.expected(FragSpec.AIRBURST, 0, 0, 0, 0, 0, 1, man(0, 2), 0, CLEAR);
        // only the head over a wall, and nobody
        assertEquals(all / 3, FragSpread.expected(FragSpec.AIRBURST, 0, 0, 0, 0, 0, 1, man(0, 2), 0, (x, y, z) -> y > 0.1), 1e-9);
        assertEquals(0, FragSpread.expected(FragSpec.AIRBURST, 0, 0, 0, 0, 0, 1, man(0, 2), 0, (x, y, z) -> false));
    }

    @Test
    void oneOutOfReachIsNotLookedFor() {
        assertEquals(0, FragSpread.expected(FragSpec.AIRBURST, 0, 0, 0, 0, 0, 1, man(0, 9), 0, (x, y, z) -> fail("looked for")));
    }

    @Test
    void theThrowIsAboutTheExpected() {
        for (double e : new double[] {0.3, 2, 6, 14, 29, 31, 80}) {
            double sum = 0, square = 0;
            int n = 20000;
            for (int i = 0; i < n; i++) {
                int k = FragSpread.thrown(e, i * 104729L, 3);
                assertTrue(k >= 0);
                sum += k;
                square += (double) k * k;
            }
            assertEquals(e, sum / n, 0.03 * e + 0.02, "the mean of " + e);
            assertEquals(e, square / n - sum / n * sum / n, 0.08 * e + 0.03, "the spread of " + e);
        }
        assertEquals(0, FragSpread.thrown(0, 5, 0));
        assertEquals(FragSpread.thrown(6, 5, 1), FragSpread.thrown(6, 5, 1));
    }

    // ---- the numbers

    @Test
    void moreThanEnoughHitsAreNoMore() {
        FragSpec s = FragSpec.AIRBURST;
        assertEquals(s.damage() / 2, s.damage(6), 1e-4);
        assertEquals(s.damage(), s.damage(12));
        assertEquals(s.damage(), s.damage(300));
        assertEquals(0, s.damage(0));
    }

    @Test
    void theWheelShowsTheSpecsNumbers() {
        for (FragSpec s : ALL) {
            assertEquals(s.damage(), s.kind().perShot);
            assertEquals(String.valueOf((int) s.damage()), s.kind().damage);
            assertSame(s, FragSpec.of(s.kind()));
        }
        for (GrenadeKind k : GrenadeKind.values()) assertEquals(ALL.stream().anyMatch(s -> s.kind() == k), FragSpec.of(k) != null, k.key);
        assertNull(FragSpec.of(null));
        // the piercing one is the best against the reference armour
        assertTrue(FragSpec.armored(GrenadeKind.AP) > 2 * FragSpec.armored(GrenadeKind.AIRBURST));
        assertTrue(Float.isNaN(FragSpec.armored(GrenadeKind.HE)));
    }

    @Test
    void onlyTheOnesThatBurstEveryWayGoOffByThemselves() {
        assertEquals(2.5, FragSpec.AIRBURST.near());
        assertEquals(2.5, FragSpec.INCENDIARY.near());
        assertEquals(0, FragSpec.AP.near());
        assertEquals(80, FragSpec.INCENDIARY.igniteTicks());
        for (FragSpec s : ALL) assertTrue(s.range() <= FragSpec.RANGE && Math.abs(s.shiftBlock()) <= 3 && Math.abs(s.shiftEntity()) <= 3);
    }

    @Test
    void groundFireRulesAreTheIncendiarysNumbers() {
        assertEquals(5F, FragFireRules.WIDTH);
        assertEquals(100, FragFireRules.TICKS);
        assertEquals(2F, FragFireRules.HEIGHT);
        assertTrue(FragFireRules.ignites(true, 1));
        assertFalse(FragFireRules.ignites(true, 0));
        assertFalse(FragFireRules.ignites(false, 3));
    }

    @Test
    void theBoxTestFindsABoxOnTheRayWithinReach() {
        double[] box = {-0.3, 1, 2, 0.3, 3, 2.6};
        assertTrue(FragBursts.crosses(0, 2, 0, 0, 0, 1, box, 0, 6));
        assertFalse(FragBursts.crosses(0, 2, 0, 0, 0, 1, box, 0, 1.5));
        assertFalse(FragBursts.crosses(0, 2, 0, 0, 0, -1, box, 0, 6));
        assertFalse(FragBursts.crosses(1, 2, 0, 0, 0, 1, box, 0, 6));
        assertTrue(FragBursts.crosses(0, 2.2, 2.3, 1, 0, 0, box, 0, 6));
    }
}
