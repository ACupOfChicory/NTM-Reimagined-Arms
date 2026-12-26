package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// What stands behind a cloud is hidden no worse at any step of the quality than at high, nor by the slices (a shader pack,
// a cloud past the volume's number or reach): else a setting shows what another player does not see. The march is
// smoke_march.fsh's and smoke_density.glsl's lines on the processor, the slices are the very quads, met by a ray. A man
// is some half a block across, so what is compared is the light through a patch that wide, not through one ray. The
// volume's noise drifts, and the slices have none: they are held to what the volume lets through as its noise goes by.
class SmokeCoverTest {
    private static final int PATCH = 12, JITTERS = 4, PLACES = 60;
    // how much more light than high, a share of all of it, a place may let through (the slices, half a block apart, leave
    // faint bands next to a wall) and all of them on average
    private static final double STEPS = 0.05, SLICES = 0.08, ON_AVERAGE = 0.01;

    // the noise as it is at a moment, and as it goes by (its lattice cells upwards)
    private static final double[] STILL = {0}, DRIFTING = {0, 1.3, 2.6, 3.9, 5.2, 6.5, 7.8, 9.1};

    private static final SmokeKind[] KINDS = {SmokeKind.SMOKE, SmokeKind.WP, SmokeKind.byName("chlorine"), SmokeKind.byName("phosgene")};

    // ---- the march

    private static double smokeAt(SmokeGrid g, double px, double py, double pz) {
        double cx = px - 0.5, cy = py - 0.5, cz = pz - 0.5;
        int x = (int) Math.floor(cx), y = (int) Math.floor(cy), z = (int) Math.floor(cz);
        double fx = cx - x, fy = cy - y, fz = cz - z, d = 0, open = 0;
        for (int i = 0; i < 8; i++) {
            int ax = x + (i & 1), ay = y + (i >> 1 & 1), az = z + (i >> 2);
            double w = ((i & 1) == 1 ? fx : 1 - fx) * ((i >> 1 & 1) == 1 ? fy : 1 - fy) * (i >> 2 == 1 ? fz : 1 - fz);
            if (SmokeGrid.inside(ax, ay, az) && g.closed(ax, ay, az)) continue;
            open += w;
            if (SmokeGrid.inside(ax, ay, az)) d += w * g.density(ax, ay, az);
        }
        return open > 0.02 ? d / open : 0;
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float hash(float x, float y, float z) {
        x = fract(x * 0.1031F);
        y = fract(y * 0.1030F);
        z = fract(z * 0.0973F);
        float dot = x * (y + 33.33F) + y * (x + 33.33F) + z * (z + 33.33F);
        return fract((x + dot + y + dot) * (z + dot));
    }

    private static double noise(double x, double y, double z) {
        x += 300;
        y += 300;
        z += 300;
        float ix = (float) Math.floor(x), iy = (float) Math.floor(y), iz = (float) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz, sum = 0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        for (int i = 0; i < 8; i++)
            sum += ((i & 1) == 1 ? fx : 1 - fx) * ((i >> 1 & 1) == 1 ? fy : 1 - fy) * (i >> 2 == 1 ? fz : 1 - fz) * hash(ix + (i & 1), iy + (i >> 1 & 1), iz + (i >> 2));
        return sum;
    }

    private static double march(SmokeGrid g, double[] o, double[] d, double t0, double t1, int q, double jitter, double drift) {
        double len = t1 - t0;
        int steps = (int) Math.clamp(Math.ceil(len / SmokePlan.stepLength(q)), 2, SmokePlan.maxSteps(q));
        double dt = len / steps, t = t0, through = 1;
        for (int i = 0; i < 128 && i < steps && through >= SmokePlan.THROUGH_MIN && t < t1 - 1e-3; i++) {
            double dti = Math.min(dt * Math.clamp(1 + Math.max(0, t - 8) / 8, 1, 2), Math.max(t1 - t, 0)), at = t + dti * jitter;
            double x = o[0] + d[0] * at, y = o[1] + d[1] * at, z = o[2] + d[2] * at, s = smokeAt(g, x, y, z);
            if (s > 0.004) through *= Math.exp(-g.kind().look() * Math.max(0, s * (0.45 + 1.1 * noise(x * 0.9, y * 0.9 + drift, z * 0.9 - drift * 0.4)) - 0.04) * dti);
            t += dti;
        }
        return through;
    }

    // ---- the slices: each quad the ray meets, its opacity between its corners

    private static double slices(SmokeSliceMesh.Mesh m, int axis, double[] o, double[] d, double t1) {
        int ua = axis == 0 ? 1 : 0, va = axis == 2 ? 1 : 2;
        double through = 1;
        for (int i = 0; i < m.count(); i++) {
            int c = i * 12;
            double t = (m.corners()[c + axis] - o[axis]) / d[axis];
            if (t < 0.05 || t > t1) continue;
            double u = o[ua] + d[ua] * t - m.corners()[c + ua], v = o[va] + d[va] * t - m.corners()[c + va];
            if (u < 0 || u >= 1 || v < 0 || v >= 1) continue;
            double a = 0;
            double[] w = {(1 - u) * (1 - v), u * (1 - v), u * v, (1 - u) * v};
            for (int k = 0; k < 4; k++) a += w[k] * (m.colours()[i * 4 + k] >>> 24) / 255.0;
            through *= 1 - a;
        }
        return through;
    }

    // ---- the places looked at

    private static SmokeGrid grown(SmokeKind kind, int ticks, boolean wall) {
        SmokeGrid g = new SmokeGrid(kind, 71294L, 1F, 0.2F, 1F, 0F, 0F);
        g.scan((x, y, z) -> y < g.oy() || wall && x == SmokeGrid.OX + 4);
        g.place();
        for (int i = 0; i < ticks; i++) g.step();
        return g;
    }

    private interface Way {
        double through(double[] o, double[] d, double t0, double t1);
    }

    // the light through patches behind the cloud: by high, and by another way
    private static void compare(String what, SmokeGrid g, double far, double[] drifts, java.util.function.Function<double[], Way> other) {
        SplittableRandom dice = new SplittableRandom(7);
        double sumHigh = 0, sum = 0, worst = 0;
        int n = 0;
        int[] b = g.box();
        for (int place = 0; place < PLACES; place++) {
            // all round, from the ground's height up to steeply from above: every angle to the slices
            double turn = dice.nextDouble(2 * Math.PI), up = dice.nextDouble(1.2);
            double[] o = {12.5 + far * Math.cos(turn) * Math.cos(up), g.oy() + 1.6 + far * Math.sin(up), 12.5 + far * Math.sin(turn) * Math.cos(up)};
            double ax = 12.5 + dice.nextDouble(-6, 6), ay = g.oy() + dice.nextDouble(0.3, 2), az = 12.5 + dice.nextDouble(-6, 6);
            Way way = other.apply(o);
            double high = 0, now = 0;
            int rays = 0;
            for (int r = 0; r < PATCH; r++) {
                double[] d = {ax + dice.nextDouble(-0.5, 0.5) - o[0], ay + dice.nextDouble(-0.3, 0.3) - o[1], az + dice.nextDouble(-0.5, 0.5) - o[2]};
                double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]), t0 = 0.05, t1 = 1e9;
                for (int k = 0; k < 3; k++) {
                    d[k] /= len;
                    double p = (b[k] - 1 - o[k]) / d[k], q = (b[k + 3] + 2 - o[k]) / d[k];
                    t0 = Math.max(t0, Math.min(p, q));
                    t1 = Math.min(t1, Math.max(p, q));
                }
                // down to the ground, and to the wall where there is one
                if (d[1] < 0) t1 = Math.min(t1, (g.oy() - o[1]) / d[1]);
                for (double t = t0; t < t1; t += 0.05) {
                    int x = (int) Math.floor(o[0] + d[0] * t), y = (int) Math.floor(o[1] + d[1] * t), z = (int) Math.floor(o[2] + d[2] * t);
                    if (y >= g.oy() && SmokeGrid.inside(x, y, z) && g.closed(x, y, z)) t1 = t;
                }
                if (t1 <= t0 + 0.1) continue;
                for (double drift : drifts) for (int j = 0; j < JITTERS; j++)
                    high += march(g, o, d, t0, t1, 3, (j + 0.5) / JITTERS, drift) / JITTERS / drifts.length;
                now += way.through(o, d, t0, t1);
                rays++;
            }
            if (rays < PATCH / 2) continue;
            sumHigh += high / rays;
            sum += now / rays;
            worst = Math.max(worst, (now - high) / rays);
            n++;
        }
        assertTrue(n > PLACES / 2, what + ": places " + n);
        String numbers = String.format(Locale.ROOT, "%s: light through %.3f, high's %.3f, the worst place %.3f more", what, sum / n, sumHigh / n, worst);
        if (Boolean.getBoolean("ntmgunfeel.coverPrint")) System.out.println(numbers);
        assertTrue(sum / n <= sumHigh / n + ON_AVERAGE, numbers);
        assertTrue(worst <= (drifts == DRIFTING ? SLICES : STEPS), numbers);
    }

    private static Way slicesFrom(SmokeGrid g, double[] o) {
        int axis = SmokeSliceMesh.axis(g, 0, 0, 0, o[0], o[1], o[2], 1, 0, 0, -1);
        SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, axis, 0xFFFFFF, o[0], o[1], o[2]);
        return (from, d, t0, t1) -> slices(m, axis, from, d, t1);
    }

    @Test void everyStepHidesAsHigh() {
        for (SmokeKind kind : KINDS) for (int age : new int[] {20, 100, 400}) for (double far : new double[] {14, 40}) {
            SmokeGrid g = grown(kind, age, false);
            if (!g.occupied()) continue;
            for (String step : new String[] {"minimal", "low", "medium", "realism"}) {
                int q = SmokePlan.quality(step);
                compare(kind.name() + " " + age + " " + step + " from " + far, g, far, STILL, o -> (from, d, t0, t1) -> {
                    double sum = 0;
                    for (int j = 0; j < JITTERS; j++) sum += march(g, from, d, t0, t1, q, (j + 0.5) / JITTERS, 0) / JITTERS;
                    return sum;
                });
            }
        }
    }

    // a shader pack, and a cloud past the number or the reach
    @Test void theSlicesHideAsHigh() {
        for (SmokeKind kind : KINDS) for (int age : new int[] {20, 100, 400}) for (boolean wall : new boolean[] {false, true})
            for (double far : new double[] {14, 40, 140}) {
                SmokeGrid g = grown(kind, age, wall);
                if (g.occupied()) compare(kind.name() + " " + age + (wall ? " by a wall" : "") + " slices from " + far, g, far, DRIFTING, o -> slicesFrom(g, o));
            }
    }

    // ---- a picture's whole steps

    // what is left of a colour behind clouds in a row, blended slice by slice into a picture of {@code steps} to a full colour
    private static double[] left(List<SmokeSliceMesh.Mesh> clouds, double u, double v, double[] behind) {
        double[] px = behind.clone();
        for (SmokeSliceMesh.Mesh m : clouds) {
            // from the last slice to the first: the eye is at the low end of the x axis
            java.util.TreeMap<Float, double[]> layers = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
            for (int i = 0; i < m.count(); i++) {
                double du = u - m.corners()[i * 12 + 1], dv = v - m.corners()[i * 12 + 2];
                if (du < 0 || du >= 1 || dv < 0 || dv >= 1) continue;
                double[] w = {(1 - du) * (1 - dv), du * (1 - dv), du * dv, (1 - du) * dv}, c = new double[4];
                for (int k = 0; k < 4; k++) for (int ch = 0; ch < 4; ch++) c[ch] += w[k] * (m.colours()[i * 4 + k] >>> 24 - 8 * ch & 255);
                layers.put(m.corners()[i * 12], c);
            }
            for (double[] c : layers.values()) for (int ch = 0; ch < 3; ch++) px[ch] = Math.rint(px[ch] + (c[ch + 1] - px[ch]) * c[0] / 255);
        }
        return px;
    }

    // a man and the wall he stands before, behind several clouds of thin gas: no easier told apart than behind the volume
    @Test void aManBehindSeveralCloudsOfGasDoesNotShowInThePicturesSteps() {
        for (String name : new String[] {"chlorine", "phosgene"}) for (float day : new float[] {1F, 0.1F}) for (int clouds : new int[] {3, 4, 6}) {
            SmokeKind kind = SmokeKind.byName(name);
            SmokeGrid g = grown(kind, 100, false);
            List<SmokeSliceMesh.Mesh> shaded = new ArrayList<>(), flat = new ArrayList<>();
            for (int i = 0; i < clouds; i++) {
                SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, 0, kind.rgb(), new SmokeShade(i * 9, 64, 0, (x, y, z) -> day), -1000, 6, 12);
                shaded.add(m);
                int f = (int) (0.1F * 255 + 0.9F * 255 * day), rgb = kind.rgb();
                flat.add(SmokeSliceMesh.build(g, 0, (rgb >> 16 & 255) * f / 255 << 16 | (rgb >> 8 & 255) * f / 255 << 8 | (rgb & 255) * f / 255, -1000, 6, 12));
            }
            double worst = 0, was = 0, exact = 0;
            SplittableRandom dice = new SplittableRandom(3);
            for (int n = 0; n < 200; n++) {
                double u = g.oy() + dice.nextDouble(0.6, 2), v = 12.5 + dice.nextDouble(-2, 2);
                double[] wall = {110 * day, 110 * day, 110 * day}, man = {60 * day, 50 * day, 30 * day};
                double[] o = {-100, u, v}, d = {1, 0, 0};
                double through = 1;
                for (int j = 0; j < clouds; j++) through *= march(g, o, d, 90, 135, 3, 0.5, 1.3 * j);
                double[] a = left(shaded, u, v, wall), b = left(shaded, u, v, man), a0 = left(flat, u, v, wall), b0 = left(flat, u, v, man);
                for (int ch = 0; ch < 3; ch++) {
                    worst = Math.max(worst, Math.abs(a[ch] - b[ch]));
                    was = Math.max(was, Math.abs(a0[ch] - b0[ch]));
                    exact = Math.max(exact, Math.abs(wall[ch] - man[ch]) * through);
                }
            }
            String numbers = String.format(Locale.ROOT, "%s, light %.1f, %d clouds: a man is off the wall by %.0f steps, without the nudge %.0f, by high %.1f", name, day, clouds, worst, was, exact);
            if (Boolean.getBoolean("ntmgunfeel.coverPrint")) System.out.println(numbers);
            assertTrue(worst <= exact + 3, numbers);
        }
    }

    // the slices' lighter and darker spots are the volume's: its noise, its light, a cell at a time
    @Test void theSlicesAreLitAndSpottedAsTheVolume() {
        SmokeShade shade = new SmokeShade(-3000 + 300, 300, 5300, (x, y, z) -> x < 12 ? 1F : 0.25F);
        float least = 9, most = 0;
        for (int x = 0; x < 25; x++) for (int y = 0; y < 13; y++) for (int z = 0; z < 25; z++) {
            float lit = x < 12 ? 1F : 0.10F + 0.90F * 0.25F;
            double at = noise((x + 0.5) * 0.9 + 270 - 300, (y + 0.5) * 0.9 + 270 - 300, (z + 0.5) * 0.9 + 270 - 300);
            assertEquals(lit * (0.88 + 0.24 * at), shade.at(x, y, z), 0.02, x + ", " + y + ", " + z);
            least = Math.min(least, shade.at(x, y, z) / lit);
            most = Math.max(most, shade.at(x, y, z) / lit);
        }
        assertTrue(least < 0.93F && most > 1.07F, least + " to " + most);
        // the light: a mesh without a shade has one colour, with one as many as its corners need
        SmokeGrid g = grown(SmokeKind.SMOKE, 100, false);
        assertTrue(java.util.Arrays.stream(SmokeSliceMesh.build(g, 0, 0xB4B6B8, -1000, 6, 12).colours()).map(c -> c & 0xFFFFFF).distinct().count() <= 2);
        assertTrue(java.util.Arrays.stream(SmokeSliceMesh.build(g, 0, 0xB4B6B8, shade, -1000, 6, 12).colours()).map(c -> c & 0xFFFFFF).distinct().count() > 30);
    }

    // seen straight on in the open the slices are as they were
    @Test void straightOnTheSlicesAreAsBefore() {
        SmokeGrid g = new SmokeGrid(SmokeKind.SMOKE, 71294L, 1F, 0.2F, 1F, 0F, 0F);
        g.scan((x, y, z) -> false);
        g.place();
        for (int i = 0; i < 100; i++) g.step();
        SmokeSliceMesh.Mesh was = SmokeSliceMesh.build(g, 0, 0xB4B6B8), now = SmokeSliceMesh.build(g, 0, 0xB4B6B8, -100_000, 6, 12);
        assertEquals(was.count(), now.count());
        org.junit.jupiter.api.Assertions.assertArrayEquals(was.colours(), now.colours());
        org.junit.jupiter.api.Assertions.assertArrayEquals(was.corners(), now.corners());
    }

    private static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeGrid grid, int x) {
            super(id, grid, x, 64, 0, 0L, 1F, 0.2F, 1F);
        }
    }

    private static final class Set extends SmokeCloudSet<Cloud> {
        private final List<Cloud> added = new ArrayList<>();

        Set() {
            super(c -> (x, y, z) -> false);
        }

        void add(Cloud c) {
            added.add(c);
        }

        @Override public List<Cloud> clouds() {
            return added;
        }
    }

    // however many clouds and however far: each is drawn, once
    @Test void noCloudIsLeftOut() {
        for (int clouds : new int[] {1, 8, 9, 40}) for (int most : new int[] {1, 8, 16}) for (double reach : new double[] {8, 128}) {
            Set all = new Set();
            SmokeGrid smoke = grown(SmokeKind.SMOKE, 30, false);
            for (int i = 0; i < clouds; i++) all.add(new Cloud(i, smoke, i * 30));
            var drawn = SmokeCopies.drawn(all, 0, 64, 0, 30L, reach, most);
            List<Integer> ids = new ArrayList<>();
            for (SmokeCloud c : drawn.volume()) ids.add(c.id);
            for (SmokeCloud c : drawn.slices()) ids.add(c.id);
            assertEquals(clouds, ids.size());
            for (int i = 0; i < clouds; i++) assertEquals(i, ids.get(i), "nearest first");
            assertTrue(drawn.volume().size() <= most);
        }
    }
}
