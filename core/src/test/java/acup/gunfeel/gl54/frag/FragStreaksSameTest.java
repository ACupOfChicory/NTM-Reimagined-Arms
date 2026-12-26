package acup.gunfeel.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// FragStreaks against the 26.2 code it came from (FragFx): the same rays, the same holes and the same corners, bit for bit.
class FragStreaksSameTest {
    // a made-up world: ray i stops after stop[i] blocks, or not at all (negative)
    static final class World implements FragStreaks.Host {
        final double[] stop;
        final double px, py, pz;
        boolean holes = true;
        final List<String> asked = new ArrayList<>(), made = new ArrayList<>();

        World(double[] stop, double px, double py, double pz) {
            this.stop = stop;
            this.px = px;
            this.py = py;
            this.pz = pz;
        }

        @Override public double clip(int i, double x, double y, double z) {
            asked.add(i + " " + x + " " + y + " " + z);
            return stop[i];
        }

        @Override public boolean holes() { return holes; }

        @Override public void hole(int i, double dx, double dy, double dz, boolean fx) {
            made.add(i + " " + dx + " " + dy + " " + dz + " " + fx);
        }
    }

    // ---- 26.2's code as it was

    static List<String> oldHoles(FragSpec spec, double[] stop, float[] dir) {
        List<String> out = new ArrayList<>();
        int stopped = 0;
        for (double h : stop) if (h >= 0) stopped++;
        if (stopped == 0) return out;
        int every = (stopped + 24 - 1) / 24, seen = 0, made = 0;
        for (int i = 0; i < stop.length; i++) {
            if (stop[i] < 0 || seen++ % every != 0) continue;
            out.add(i + " " + (double) dir[i * 3] + " " + (double) dir[i * 3 + 1] + " " + (double) dir[i * 3 + 2] + " " + (made % 8 == 0));
            made++;
        }
        return out;
    }

    static void oldStreak(float[] k, List<String> vc) {
        float ax = k[0] - k[3], ay = k[1] - k[4], az = k[2] - k[5];
        if (ax * ax + ay * ay + az * az < 1e-8F) return;
        float sx = ay * k[2] - az * k[1], sy = az * k[0] - ax * k[2], sz = ax * k[1] - ay * k[0];
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-5F) return;
        sx /= sl;
        sy /= sl;
        sz /= sl;
        float hd = (float) Math.sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2]), td = (float) Math.sqrt(k[3] * k[3] + k[4] * k[4] + k[5] * k[5]);
        float wh = Math.max(0.025F, 1.5F * k[8] * hd), wt = Math.max(0.0125F, 1.5F * k[8] * td);
        int light = Float.floatToRawIntBits(k[6]) | 0xFF000000, dark = (Float.floatToRawIntBits(k[7]) & 0x00FFFFFF) | 0x30000000;
        float[][] q = {{k[0] + sx * wh, k[1] + sy * wh, k[2] + sz * wh}, {k[0] - sx * wh, k[1] - sy * wh, k[2] - sz * wh},
                {k[3] - sx * wt, k[4] - sy * wt, k[5] - sz * wt}, {k[3] + sx * wt, k[4] + sy * wt, k[5] + sz * wt}};
        int[] col = {light, light, dark, dark};
        for (int pass = 0; pass < 2; pass++)
            for (int j = 0; j < 4; j++) {
                int i = pass == 0 ? j : 3 - j;
                vc.add(q[i][0] + " " + q[i][1] + " " + q[i][2] + " " + col[i]);
            }
    }

    static List<float[]> oldFrame(double age, float[] dir, float[] len, double[] p, double[] cam, int[] c, float pixel) {
        List<float[]> streaks = new ArrayList<>();
        double flown = 30.0 * age, tail = Math.max(0, flown - 2.5);
        if (tail > FragSpec.RANGE) return streaks;
        for (int i = 0; i < len.length; i++) {
            double head = Math.min(len[i], flown), back = Math.min(head, tail);
            if (head - back < 1e-3) continue;
            float dx = dir[i * 3], dy = dir[i * 3 + 1], dz = dir[i * 3 + 2];
            streaks.add(new float[] {(float) (p[0] + dx * head - cam[0]), (float) (p[1] + dy * head - cam[1]), (float) (p[2] + dz * head - cam[2]),
                    (float) (p[0] + dx * back - cam[0]), (float) (p[1] + dy * back - cam[1]), (float) (p[2] + dz * back - cam[2]),
                    Float.intBitsToFloat(c[0]), Float.intBitsToFloat(c[1]), pixel});
        }
        return streaks;
    }

    // ----

    @Test
    void sameRaysHolesAndStreaks() {
        SplittableRandom r = new SplittableRandom(54);
        FragSpec[] specs = {FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY};
        int[][] colors = {{0xFFF0B0, 0xFF9020}, {0xCFE0FF, 0x4468FF}, {0xFFC060, 0xFF3000}};
        for (int round = 0; round < 60; round++) {
            int s = round % 3, n = specs[s].rays();
            long seed = r.nextLong();
            double[] p = {r.nextDouble(-500, 500), r.nextDouble(0, 200), r.nextDouble(-500, 500)};
            double[] f = {r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 1)}, d = new double[3];
            double[] stop = new double[n];
            double share = r.nextDouble();
            float[] dir = new float[n * 3], len = new float[n];
            List<String> asked = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                stop[i] = r.nextDouble() < share ? r.nextDouble(0, FragSpec.RANGE) : -1;
                FragPattern.direction(specs[s], seed, i, f[0], f[1], f[2], d);
                for (int a = 0; a < 3; a++) dir[i * 3 + a] = (float) d[a];
                len[i] = stop[i] < 0 ? (float) FragSpec.RANGE : (float) stop[i];
                asked.add(i + " " + (p[0] + d[0] * 6.0) + " " + (p[1] + d[1] * 6.0) + " " + (p[2] + d[2] * 6.0));
            }
            FragStreaks now = new FragStreaks();
            World world = new World(stop, p[0], p[1], p[2]);
            int made = now.burst(specs[s], seed, p[0], p[1], p[2], f[0], f[1], f[2], 1000L, world);
            List<String> holes = oldHoles(specs[s], stop, dir);
            assertEquals(asked, world.asked);
            assertEquals(holes, world.made);
            assertEquals(holes.size(), made);
            assertTrue(made <= FragStreaks.MAX_HOLES);

            double[] cam = {p[0] + r.nextDouble(-9, 9), p[1] + r.nextDouble(-9, 9), p[2] + r.nextDouble(-9, 9)};
            for (double age : new double[] {0, 0.03, 0.1, 0.2, 0.28}) {
                List<float[]> was = oldFrame(age, dir, len, p, cam, colors[s], 0.002F), is = now.frame(0, age, cam[0], cam[1], cam[2], 0.002F);
                assertEquals(was.size(), is.size());
                List<String> a = new ArrayList<>(), b = new ArrayList<>();
                for (int i = 0; i < was.size(); i++) {
                    assertArrayEquals(was.get(i), is.get(i));
                    oldStreak(was.get(i), a);
                    FragStreaks.streak(is.get(i), (x, y, z, argb) -> b.add(x + " " + y + " " + z + " " + argb));
                }
                assertEquals(a, b);
            }
        }
    }

    @Test
    void goneOnceFlownOrCleared() {
        double[] stop = new double[FragSpec.AP.rays()];
        java.util.Arrays.fill(stop, -1);
        World world = new World(stop, 0, 0, 0);
        FragStreaks s = new FragStreaks();
        s.burst(FragSpec.AP, 7, 0, 0, 0, 0, 0, 1, 0, world);
        assertTrue(world.made.isEmpty());
        assertEquals(stop.length, s.frame(100_000_000L, Double.NaN, 1, 1, 1, 0.002F).size());
        assertTrue(s.frame(400_000_000L, Double.NaN, 1, 1, 1, 0.002F).isEmpty());
        assertTrue(s.frame(100_000_000L, Double.NaN, 1, 1, 1, 0.002F).isEmpty());
        s.burst(FragSpec.AP, 7, 0, 0, 0, 0, 0, 1, 0, world);
        s.clear();
        assertTrue(s.frame(0, 0.1, 1, 1, 1, 0.002F).isEmpty());
    }

    @Test
    void noHolesWhenNotWanted() {
        double[] stop = new double[FragSpec.AP.rays()];
        World world = new World(stop, 0, 0, 0);
        world.holes = false;
        assertEquals(0, new FragStreaks().burst(FragSpec.AP, 7, 0, 0, 0, 0, 0, 1, 0, world));
        assertTrue(world.made.isEmpty());
    }

    // a low step of the quality makes fewer of the same holes: never more than its number, spread over the whole burst,
    // and the ones that sound (they are heard) all of them; the rays and the streaks are the same
    @Test
    void fewerHolesSoundTheSame() {
        FragSpec spec = FragSpec.AIRBURST;
        for (int stops = 1; stops <= spec.rays(); stops++) {
            double[] stop = new double[spec.rays()];
            for (int i = 0; i < stop.length; i++) stop[i] = i < stops ? 3 : -1;
            World full = new World(stop, 0, 0, 0);
            FragStreaks all = new FragStreaks();
            all.burst(spec, 7, 0, 0, 0, 0, 0, 1, 0, FragStreaks.MAX_HOLES, full);
            for (int most : new int[] {8, 12, 18, 24}) {
                World few = new World(stop, 0, 0, 0);
                FragStreaks s = new FragStreaks();
                int made = s.burst(spec, 7, 0, 0, 0, 0, 0, 1, 0, most, few);
                assertEquals(few.made.size(), made);
                assertEquals(Math.min(most, full.made.size()), made, stops + " stops, at most " + most);
                List<String> left = new ArrayList<>(full.made);
                left.retainAll(few.made);
                assertEquals(few.made, left, "the same holes in their order");
                assertEquals(loud(full), loud(few), stops + " stops, at most " + most);
                // no gap of more than a third of the burst
                int gap = 0, run = 0;
                for (String h : full.made) gap = Math.max(gap, run = few.made.contains(h) ? 0 : run + 1);
                assertTrue(gap * 3 <= full.made.size(), stops + " stops, at most " + most + ": " + gap + " missing in a row");
                assertEquals(full.asked, few.asked);
                assertEquals(all.frame(0, 0.1, 1, 1, 1, 0.002F).size(), s.frame(0, 0.1, 1, 1, 1, 0.002F).size());
            }
        }
    }

    private static List<String> loud(World w) {
        return w.made.stream().filter(h -> h.endsWith("true")).toList();
    }

    @Test
    void theDefaultStepMakesAllTaken() {
        assertEquals(FragStreaks.MAX_HOLES, acup.gunfeel.QualityTable.FRAG_HOLES.at(acup.gunfeel.Quality.HIGH));
        assertEquals(FragStreaks.MAX_HOLES, acup.gunfeel.QualityTable.FRAG_HOLES.at(acup.gunfeel.Quality.REALISM));
    }
}
