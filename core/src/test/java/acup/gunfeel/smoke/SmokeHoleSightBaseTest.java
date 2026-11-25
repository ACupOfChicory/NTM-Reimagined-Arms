package acup.gunfeel.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.GasGround;

// SmokeHoleBase and SmokeSightBase against copies of the old 26.2 SmokeHole and SmokeSight (at 1378292) on a fake
// ground: what is read (the switch, the clouds, whether they are empty, the depth) in which order, and what is stirred
class SmokeHoleSightBaseTest {
    // the level's clouds, logging what is asked of them
    static class Clouds extends SmokeCloudSet<SmokeCloud> {
        final List<String> log;
        boolean empty;
        float depth;

        Clouds(List<String> log) {
            super(c -> null);
            this.log = log;
        }

        @Override public boolean isEmpty() {
            log.add("empty " + empty);
            return empty;
        }

        @Override public float opticalDepth(double fx, double fy, double fz, double tx, double ty, double tz) {
            log.add("depth " + fx + " " + fy + " " + fz + " " + tx + " " + ty + " " + tz);
            return depth;
        }
    }

    static class Ground implements GasGround {
        final List<String> log = new ArrayList<>();
        final Clouds set = new Clouds(log);
        boolean none;
        boolean on = true;
        final BooleanSupplier enabled = () -> {
            log.add("enabled " + on);
            return on;
        };

        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) {
            log.add("clouds " + !none);
            return none ? null : set;
        }

        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException(); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException(); }

        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) {
            log.add("stir " + gas + " " + blast + " " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1 + " " + a + " " + b);
            return 0;
        }

        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) {
            throw new UnsupportedOperationException();
        }
    }

    // the old SmokeHole.blast: at null, reach, the switch, the clouds; SmokeClouds.stir with k -> !GasKind.gas(k) is the
    // ground's stir of the smoke (gas false)
    static void oldBlast(Ground g, Object level, double @Nullable [] at, float reach) {
        if (at == null || !(reach > 0F) || !g.enabled.getAsBoolean() || g.clouds(level) == null) return;
        float r = Math.min(12F, reach * 1.5F);
        g.stir(level, false, true, at[0], at[1], at[2], r, 0, 0, 0.95F, 1F);
    }

    // the old SmokeSight.hides past the facade's checks: Vec3 from and to, distanceToSqr (to minus from), opticalDepth
    static boolean oldHides(Ground g, Object level, double[] from, double[] to) {
        SmokeCloudSet<?> all = g.clouds(level);
        if (all == null || all.isEmpty()) return false;
        if (!g.enabled.getAsBoolean()) return false;
        double dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2];
        if (dx * dx + dy * dy + dz * dz < 2.5 * 2.5) return false;
        return all.opticalDepth(from[0], from[1], from[2], to[0], to[1], to[2]) > 3F;
    }

    static final float[] REACH = {0F, -0F, -1F, Float.NaN, 1e-30F, 0.5F, 3F, 6F, 7.999F, 8F, 8.0001F, 100F, Float.POSITIVE_INFINITY};

    @Test
    void aBlastHolesAsBefore() {
        Random r = new Random(11);
        Object level = new Object();
        for (int n = 0; n < 20000; n++) {
            Ground a = new Ground(), b = new Ground();
            boolean on = r.nextInt(5) != 0, none = r.nextInt(5) == 0;
            a.on = b.on = on;
            a.none = b.none = none;
            float reach = r.nextBoolean() ? REACH[r.nextInt(REACH.length)] : r.nextFloat() * 12F - 1F;
            double[] at = {r.nextGaussian() * 100, r.nextGaussian() * 50, r.nextGaussian() * 100};
            oldBlast(a, level, at, reach);
            SmokeHoleBase.blast(level, at[0], at[1], at[2], reach, b.enabled, b);
            assertEquals(a.log, b.log, "reach " + reach);
        }
        Ground g = new Ground();
        SmokeHoleBase.blast(level, 1, 2, 3, 100F, g.enabled, g);
        assertEquals(List.of("enabled true", "clouds true", "stir false true 1.0 2.0 3.0 12.0 0.0 0.0 0.95 1.0"), g.log,
                "the smoke, not the gas; the hole at most 12");
    }

    // the order of the early outs: the reach before the switch before the clouds (a NaN reach reads nothing)
    @Test
    void theHolesEarlyOuts() {
        Object level = new Object();
        Ground g = new Ground();
        SmokeHoleBase.blast(level, 0, 0, 0, Float.NaN, g.enabled, g);
        assertEquals(List.of(), g.log);
        g.on = false;
        SmokeHoleBase.blast(level, 0, 0, 0, 1F, g.enabled, g);
        assertEquals(List.of("enabled false"), g.log);
        g.log.clear();
        g.on = true;
        g.none = true;
        SmokeHoleBase.blast(level, 0, 0, 0, 1F, g.enabled, g);
        assertEquals(List.of("enabled true", "clouds false"), g.log);
    }

    @Test
    void aMobSeesAsBefore() {
        Random r = new Random(12);
        Object level = new Object();
        for (int n = 0; n < 20000; n++) {
            Ground a = new Ground(), b = new Ground();
            boolean on = r.nextInt(4) != 0, none = r.nextInt(6) == 0, empty = r.nextInt(6) == 0;
            float depth = r.nextInt(5) == 0 ? 3F : r.nextFloat() * 6F;
            for (Ground g : new Ground[]{a, b}) {
                g.on = on;
                g.none = none;
                g.set.empty = empty;
                g.set.depth = depth;
            }
            double[] from = {r.nextGaussian() * 50, 60 + r.nextGaussian() * 5, r.nextGaussian() * 50};
            double s = r.nextInt(3) == 0 ? 1 : 0.05;
            double[] to = {from[0] + r.nextGaussian() * s * 4, from[1] + r.nextGaussian() * s, from[2] + r.nextGaussian() * s * 4};
            if (n % 97 == 0) to = new double[]{from[0] + 2.5, from[1], from[2]};
            boolean old = oldHides(a, level, from, to);
            boolean now = SmokeSightBase.hides(level, from[0], from[1], from[2], to[0], to[1], to[2], b.enabled, b);
            assertEquals(old, now);
            assertEquals(a.log, b.log);
        }
    }

    // the order: the clouds, whether they are empty, the switch, near enough to touch (exactly 2.5 is not), the depth
    // (exactly 3 is not past it)
    @Test
    void theSightsEarlyOuts() {
        Object level = new Object();
        Ground g = new Ground();
        g.none = true;
        assertFalse(SmokeSightBase.hides(level, 0, 0, 0, 9, 0, 0, g.enabled, g));
        assertEquals(List.of("clouds false"), g.log);
        g.log.clear();
        g.none = false;
        g.set.empty = true;
        assertFalse(SmokeSightBase.hides(level, 0, 0, 0, 9, 0, 0, g.enabled, g));
        assertEquals(List.of("clouds true", "empty true"), g.log);
        g.log.clear();
        g.set.empty = false;
        g.on = false;
        assertFalse(SmokeSightBase.hides(level, 0, 0, 0, 9, 0, 0, g.enabled, g));
        assertEquals(List.of("clouds true", "empty false", "enabled false"), g.log);
        g.log.clear();
        g.on = true;
        g.set.depth = 9F;
        assertFalse(SmokeSightBase.hides(level, 0, 0, 0, 2.4999, 0, 0, g.enabled, g));
        assertEquals(List.of("clouds true", "empty false", "enabled true"), g.log);
        g.log.clear();
        assertTrue(SmokeSightBase.hides(level, 0, 0, 0, 2.5, 0, 0, g.enabled, g));
        assertEquals(List.of("clouds true", "empty false", "enabled true", "depth 0.0 0.0 0.0 2.5 0.0 0.0"), g.log);
        g.set.depth = 3F;
        assertFalse(SmokeSightBase.hides(level, 0, 0, 0, 2.5, 0, 0, g.enabled, g));
        g.set.depth = Math.nextUp(3F);
        assertTrue(SmokeSightBase.hides(level, 1, 2, 3, 1, 2, 5.5, g.enabled, g));
    }

    // the switches as the server file sets them: the hole on, the sight off
    @Test
    void theSwitchesByDefault() {
        assertTrue(SmokeHoleBase.enabled());
        assertFalse(SmokeSightBase.enabled());
    }

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    static double perCall(Runnable call) {
        for (int i = 0; i < 50000; i++) call.run();
        double least = Double.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long before = allocated();
            for (int i = 0; i < 20000; i++) call.run();
            least = Math.min(least, (allocated() - before) / 20000.0);
        }
        return least;
    }

    // a mob's sight in core makes nothing (the old one made two Vec3 past the switch), nor does core's part of a blast
    @Test
    void sightAndHoleAllocateNothingInCore() {
        GasGround g = new GasGround() {
            final Clouds set = new Clouds(new ArrayList<>()) {
                @Override public boolean isEmpty() { return false; }
                @Override public float opticalDepth(double fx, double fy, double fz, double tx, double ty, double tz) { return (float) (tx - fx); }
            };
            @Override public @Nullable SmokeCloudSet<?> clouds(Object level) { return set; }
            @Override public boolean dry(Object level, int x, int y, int z) { return false; }
            @Override public boolean paint(Object level, long cell, int floorY) { return false; }
            @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) { return 0; }
            @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) { return 0; }
        };
        Object level = new Object();
        BooleanSupplier on = () -> true;
        boolean[] sink = new boolean[1];
        double sight = perCall(() -> sink[0] ^= SmokeSightBase.hides(level, 0, 60, 0, 9, 61, 2, on, g));
        double hole = perCall(() -> SmokeHoleBase.blast(level, 0, 60, 0, 3F, on, g));
        System.out.println("bytes a sight in core: " + sight + ", a hole: " + hole);
        assertTrue(sight < 1.0, "sight " + sight);
        assertTrue(hole < 1.0, "hole " + hole);
    }
}
