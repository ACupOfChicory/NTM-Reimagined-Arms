package acup.gunfeel.gas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeKind;

// GasStirBase and GasGrenadesBase against a copy of the old GasStir and GasGrenades (main b9e37b6), call for call on a
// fake ground: what is read of the switch and the clouds, in which order, and what is stirred or let out
class GasStirBaseTest {
    static class Ground implements GasGround {
        final List<String> log = new ArrayList<>();
        boolean on = true;
        @Nullable SmokeCloudSet<?> clouds = new GasPoisonBaseTest.Set();

        final BooleanSupplier enabled = () -> {
            log.add("enabled " + on);
            return on;
        };

        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) {
            log.add("clouds " + (clouds != null));
            return clouds;
        }

        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException(); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException(); }

        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) {
            log.add("stir " + gas + " " + blast + " " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1 + " " + a + " " + b);
            return 0;
        }

        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) {
            log.add("spawn " + x + " " + y + " " + z + " " + dx + " " + dy + " " + dz + " " + kind.name() + " " + scale);
            return 3;
        }
    }

    // the old code, its Vec3s as double[3] (Vec3.distanceToSqr: the other's x - this x, squared and summed; Vec3.add:
    // this x + the other's x) and SmokeClouds.get / stir / spawn as the ground's
    static final class Old {
        static void bullet(Ground g, Object level, double @Nullable [] from, double @Nullable [] to) {
            if (from == null || to == null || dist(from, to) < 1e-6 || !g.enabled.getAsBoolean() || g.clouds(level) == null) return;
            g.stir(level, true, false, from[0], from[1], from[2], to[0], to[1], to[2], 0.80F, 0.94F);
        }

        static double dist(double[] a, double[] v) {
            double d0 = v[0] - a[0], d1 = v[1] - a[1], d2 = v[2] - a[2];
            return d0 * d0 + d1 * d1 + d2 * d2;
        }

        static void blast(Ground g, Object level, double @Nullable [] at, float reach) {
            if (at == null || !(reach > 0F) || !g.enabled.getAsBoolean() || g.clouds(level) == null) return;
            float r = Math.min(16F, reach * 2F);
            g.stir(level, true, true, at[0], at[1], at[2], r, 0, 0, 0.95F, 0F);
        }

        static @Nullable SmokeKind cloudOf(@Nullable GrenadeKind kind) {
            if (kind == null) return null;
            return switch (kind) {
                case SMOKE -> SmokeKind.SMOKE;
                case CHLORINE -> GasKind.CHLORINE.smoke();
                case PHOSGENE -> GasKind.PHOSGENE.smoke();
                case MUSTARD -> GasKind.MUSTARD.smoke();
                case ACID -> GasKind.ACID.smoke();
                default -> null;
            };
        }

        // burst after the kind was a cloud: at, out of the face hit when it is a block (face != null)
        static boolean burst(Ground g, Object level, SmokeKind cloud, double[] at, int @Nullable [] face, double[] motion) {
            double[] p = at;
            if (face != null) p = new double[] {at[0] + face[0] * 0.1, at[1] + face[1] * 0.1, at[2] + face[2] * 0.1};
            g.spawn(level, p[0], p[1], p[2], motion[0], motion[1], motion[2], cloud, 1F);
            return true;
        }
    }

    static final double[] SPECIAL = {0, -0.0, 1e-4, -1e-4, 5e-4, 1e-3, 0.5, 1e300, Double.NaN, Double.POSITIVE_INFINITY};

    static double some(Random r) {
        return r.nextInt(4) == 0 ? SPECIAL[r.nextInt(SPECIAL.length)] : (r.nextDouble() - 0.5) * 200;
    }

    static double @Nullable [] point(Random r, boolean nullable) {
        if (nullable && r.nextInt(12) == 0) return null;
        return new double[] {some(r), some(r), some(r)};
    }

    static void state(Random r, Ground g) {
        g.on = r.nextInt(5) != 0;
        g.clouds = r.nextInt(5) == 0 ? null : new GasPoisonBaseTest.Set();
    }

    @Test
    void aBulletStirsAsBefore() {
        Random r = new Random(11);
        Ground a = new Ground(), b = new Ground();
        Object level = new Object();
        int stirred = 0;
        for (int i = 0; i < 20000; i++) {
            long seed = r.nextLong();
            Random ra = new Random(seed);
            state(ra, a);
            b.on = a.on;
            b.clouds = a.clouds;
            double[] from = point(ra, true), to = ra.nextInt(4) == 0 && from != null ? near(ra, from) : point(ra, true);
            Old.bullet(a, level, from, to);
            // the 26.2 facade: from and to checked for null, then core
            if (from != null && to != null) GasStirBase.bullet(level, from[0], from[1], from[2], to[0], to[1], to[2], b.enabled, b);
            assertEquals(a.log, b.log, "draw " + i);
            if (!a.log.isEmpty() && a.log.getLast().startsWith("stir")) stirred++;
            a.log.clear();
            b.log.clear();
        }
        assertTrue(stirred > 5000, "stirred " + stirred);
    }

    // a point a hair away from another: the 1e-6 of the squared length, both sides of it
    static double[] near(Random r, double[] p) {
        double d = r.nextBoolean() ? 9.99e-4 / Math.sqrt(3) : 1.001e-3 / Math.sqrt(3);
        return new double[] {p[0] + d, p[1] + d, p[2] + d};
    }

    @Test
    void aBlastStirsAsBefore() {
        Random r = new Random(12);
        Ground a = new Ground(), b = new Ground();
        Object level = new Object();
        float[] reaches = {0F, -0F, -1F, Float.NaN, 1e-30F, 0.5F, 3F, 7.99F, 8F, 8.01F, 100F, Float.POSITIVE_INFINITY};
        int stirred = 0;
        for (int i = 0; i < 20000; i++) {
            long seed = r.nextLong();
            Random ra = new Random(seed);
            state(ra, a);
            b.on = a.on;
            b.clouds = a.clouds;
            double[] at = point(ra, true);
            float reach = ra.nextBoolean() ? reaches[ra.nextInt(reaches.length)] : ra.nextFloat() * 20F - 2F;
            Old.blast(a, level, at, reach);
            if (at != null) GasStirBase.blast(level, at[0], at[1], at[2], reach, b.enabled, b);
            assertEquals(a.log, b.log, "draw " + i);
            if (!a.log.isEmpty() && a.log.getLast().startsWith("stir")) stirred++;
            a.log.clear();
            b.log.clear();
        }
        assertTrue(stirred > 5000, "stirred " + stirred);
    }

    @Test
    void theOrderOfTheEarlyOuts() {
        Ground g = new Ground();
        Object level = new Object();
        g.on = false;
        GasStirBase.bullet(level, 0, 0, 0, 1, 0, 0, g.enabled, g);
        GasStirBase.blast(level, 0, 0, 0, 3F, g.enabled, g);
        assertEquals(List.of("enabled false", "enabled false"), g.log, "off: the clouds are not looked at");
        g.log.clear();
        GasStirBase.bullet(level, 0, 0, 0, 0, 0, 0, g.enabled, g);
        GasStirBase.blast(level, 0, 0, 0, 0F, g.enabled, g);
        assertEquals(List.of(), g.log, "not moved, no reach: nothing read");
        // 0.001 squared is 1e-6 to the last bit: a move of exactly that much stirs (the old test is <, not <=)
        GasStirBase.bullet(level, 0, 0, 0, 0.001, 0, 0, g.enabled, g);
        assertEquals(List.of("enabled false"), g.log, "a move of 1e-6 squared is a move");
        g.log.clear();
        g.on = true;
        g.clouds = null;
        GasStirBase.blast(level, 0, 0, 0, 20F, g.enabled, g);
        assertEquals(List.of("enabled true", "clouds false"), g.log);
        g.log.clear();
        g.clouds = new GasPoisonBaseTest.Set();
        GasStirBase.blast(level, 1, 2, 3, 20F, g.enabled, g);
        assertEquals("stir true true 1.0 2.0 3.0 16.0 0.0 0.0 0.95 0.0", g.log.getLast(), "the reach at most 16");
    }

    @Test
    void theGrenadesCloudsAsBefore() {
        for (GrenadeKind k : GrenadeKind.values()) assertEquals(Old.cloudOf(k), GasGrenadesBase.cloudOf(k), k.name());
        assertEquals(null, GasGrenadesBase.cloudOf(null));
        Random r = new Random(13);
        Ground a = new Ground(), b = new Ground();
        Object level = new Object();
        int[][] faces = {null, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < 5000; i++) {
            SmokeKind cloud = GasGrenadesBase.cloudOf(GrenadeKind.values()[r.nextInt(GrenadeKind.values().length)]);
            if (cloud == null) continue;
            double[] at = point(r, false), motion = point(r, false);
            int[] face = faces[r.nextInt(faces.length)];
            Old.burst(a, level, cloud, at, face, motion);
            if (face != null) GasGrenadesBase.burst(level, cloud, at[0], at[1], at[2], true, face[0], face[1], face[2], motion[0], motion[1], motion[2], b);
            else GasGrenadesBase.burst(level, cloud, at[0], at[1], at[2], false, 0, 0, 0, motion[0], motion[1], motion[2], b);
            assertEquals(a.log, b.log, "draw " + i);
            a.log.clear();
            b.log.clear();
        }
        assertEquals(3, GasGrenadesBase.spawn(level, SmokeKind.SMOKE, -0.0, 1, 2, 0, -1, 0, b));
        assertEquals(List.of("spawn -0.0 1.0 2.0 0.0 -1.0 0.0 " + SmokeKind.SMOKE.name() + " 1.0"), b.log);
    }

    // core's part of a bullet and a blast makes nothing (the 26.2 Reads makes its one Stir, as the old code did)
    @Test
    void stirringAllocatesNothingInCore() {
        Ground g = new Ground() {
            @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) {
                return 0;
            }

            @Override public @Nullable SmokeCloudSet<?> clouds(Object level) {
                return clouds;
            }
        };
        BooleanSupplier on = () -> true;
        Object level = new Object();
        Runnable bullet = () -> GasStirBase.bullet(level, 1, 2, 3, 4, 5, 6, on, g), blast = () -> GasStirBase.blast(level, 1, 2, 3, 3F, on, g);
        for (int i = 0; i < 50000; i++) {
            bullet.run();
            blast.run();
        }
        // less than a byte a call: no object made (the least is 16 bytes); what is left is the bean's own bookkeeping
        assertTrue(GasPoisonBaseTest.perTick(bullet) < 1.0, "bytes a bullet");
        assertTrue(GasPoisonBaseTest.perTick(blast) < 1.0, "bytes a blast");
    }

    // no server file: the stir is on (gasStir = true by default)
    @Test
    void onByDefault() {
        assertTrue(GasStirBase.enabled());
    }

    @Test
    void missingSaysSo() {
        assertThrows(UnsupportedOperationException.class, () -> GasGround.MISSING.stir(null, false, false, 0, 0, 0, 0, 0, 0, 0, 0));
        assertThrows(UnsupportedOperationException.class, () -> GasGround.MISSING.spawn(null, 0, 0, 0, 0, 0, 0, SmokeKind.SMOKE, 1F));
        assertFalse(GasStirBase.class.isInterface());
    }
}
