package acup.ntmarms.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.Quality;
import acup.ntmarms.QualityTable;

// The fragments as they are seen: the server's rays and only them looked for in the blocks, the holes, and the streaks.
class FragStreaksTest {
    private static final List<FragSpec> ALL = List.of(FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY);
    private static final int N = FragSpec.RAYS;

    // stop: how far ray i goes, negative: no block
    private static final class World implements FragStreaks.Host {
        final double[] stop;
        boolean holes = true;
        final List<String> asked = new ArrayList<>(), made = new ArrayList<>();

        World(int stops, double at) {
            stop = new double[N];
            for (int i = 0; i < N; i++) stop[i] = i < stops ? at : -1;
        }

        @Override public double clip(int i, double x, double y, double z) {
            asked.add(i + " " + x + " " + y + " " + z);
            return stop[i];
        }

        @Override public boolean holes() {
            return holes;
        }

        @Override public void hole(int i, double dx, double dy, double dz, boolean fx) {
            assertTrue(stop[i] >= 0);
            made.add(i + " " + fx);
        }
    }

    private static int burst(FragStreaks s, FragSpec spec, int holes, int streaks, int sparks, World w) {
        return s.burst(spec, 7, 0, 0, 0, 0, 0, 1, 0, holes, streaks, sparks, w);
    }

    @Test
    void onlyTheServersRaysAreLookedFor() {
        for (FragSpec spec : ALL) for (int streaks : new int[] {0, 48, 200, 400}) {
            World w = new World(0, 0);
            burst(new FragStreaks(), spec, 24, streaks, 3, w);
            List<String> want = new ArrayList<>();
            double[] d = new double[3];
            for (int i = 0; i < N; i++) {
                FragPattern.direction(spec, 7, i, N, 0, 0, 1, d);
                want.add(i + " " + d[0] * spec.range() + " " + d[1] * spec.range() + " " + d[2] * spec.range());
            }
            assertEquals(want, w.asked);
        }
    }

    // none of them goes through the wall the rays have met, and they reach it
    @Test
    void theyStopWhereTheRaysDo() {
        for (FragSpec spec : ALL) {
            FragStreaks s = new FragStreaks();
            burst(s, spec, 24, 300, 0, new World(N, 3));
            double most = 0;
            for (double age = 0.01; age < 1.4; age += 0.01) for (float[] k : s.frame(0, age, 0, 0, 0, 0.001F)) for (int o = 0; o < 6; o += 3) {
                double far = Math.sqrt(k[o] * k[o] + k[o + 1] * k[o + 1] + k[o + 2] * k[o + 2]);
                assertTrue(far <= 3 + 1e-4, spec.kind() + " " + far);
                most = Math.max(most, far);
            }
            assertEquals(3, most, 1e-3);
        }
    }

    // they slow down, fall, cool and go out
    @Test
    void theyFlyAndGoOut() {
        for (FragSpec spec : ALL) {
            FragStreaks s = new FragStreaks();
            burst(s, spec, 24, 200, 3, new World(0, 0));
            List<float[]> a = s.frame(0, 0.1, 0, 0, 0, 0.001F), b = s.frame(0, 0.22, 0, 0, 0, 0.001F);
            assertEquals(200, a.size());
            assertEquals(200, b.size());
            double early = 0, late = 0, down = 0;
            for (int i = 0; i < 200; i++) {
                early += length(a.get(i));
                late += length(b.get(i));
                down += b.get(i)[1] - a.get(i)[1];
                assertTrue(b.get(i)[10] <= 1 && b.get(i)[10] > 0 && b.get(i)[11] < b.get(i)[10]);
                // the head is a colour and no more: with the strength in it, it could be no number
                assertFalse(Float.isNaN(b.get(i)[6]) || Float.isNaN(b.get(i)[7]));
            }
            assertTrue(late < early * (spec == FragSpec.INCENDIARY ? 1.1 : 0.9), "slower: " + early + " then " + late);
            assertTrue(down < 0, "they fall");
            assertTrue(s.frame(0, 1.35, 0, 0, 0, 0.001F).isEmpty(), "out");
            assertTrue(s.frame(0, 0.05, 0, 0, 0, 0.001F).isEmpty(), "and gone");
        }
    }

    private static double length(float[] k) {
        return Math.sqrt(Math.pow(k[0] - k[3], 2) + Math.pow(k[1] - k[4], 2) + Math.pow(k[2] - k[5], 2));
    }

    @Test
    void sparksJumpWhereOneStrikes() {
        FragStreaks with = new FragStreaks(), without = new FragStreaks();
        burst(with, FragSpec.AIRBURST, 24, 48, 3, new World(N, 2));
        burst(without, FragSpec.AIRBURST, 24, 48, 0, new World(N, 2));
        int most = 0;
        for (double age = 0.01; age < 0.5; age += 0.01) {
            List<float[]> all = with.frame(0, age, 0, 0, 0, 0.001F);
            int sparks = all.size() - without.frame(0, age, 0, 0, 0, 0.001F).size();
            assertTrue(sparks >= 0);
            most = Math.max(most, sparks);
        }
        assertTrue(most > N && most <= 3 * N, "sparks at once " + most);
    }

    @Test
    void clearedAreGone() {
        FragStreaks s = new FragStreaks();
        burst(s, FragSpec.AP, 24, 200, 3, new World(0, 0));
        s.clear();
        assertTrue(s.frame(0, 0.1, 1, 1, 1, 0.002F).isEmpty());
    }

    @Test
    void noHolesWhenNotWanted() {
        World w = new World(N, 2);
        w.holes = false;
        assertEquals(0, burst(new FragStreaks(), FragSpec.AP, 24, 200, 3, w));
        assertTrue(w.made.isEmpty());
    }

    // a low step of the quality makes fewer of the same holes: never more than its number, spread over the whole burst,
    // and the ones that sound (they are heard) all of them
    @Test
    void fewerHolesSoundTheSame() {
        for (int stops = 1; stops <= N; stops++) {
            World full = new World(stops, 3);
            burst(new FragStreaks(), FragSpec.AIRBURST, FragStreaks.MAX_HOLES, 48, 0, full);
            for (int most : new int[] {8, 12, 18, 24}) {
                World few = new World(stops, 3);
                int made = burst(new FragStreaks(), FragSpec.AIRBURST, most, 48, 0, few);
                assertEquals(few.made.size(), made);
                assertEquals(Math.min(most, full.made.size()), made, stops + " stops, at most " + most);
                List<String> left = new ArrayList<>(full.made);
                left.retainAll(few.made);
                assertEquals(few.made, left, "the same holes in their order");
                assertEquals(loud(full), loud(few));
                int gap = 0, run = 0;
                for (String h : full.made) gap = Math.max(gap, run = few.made.contains(h) ? 0 : run + 1);
                assertTrue(gap * 3 <= full.made.size(), stops + " stops, at most " + most + ": " + gap + " missing in a row");
            }
        }
    }

    private static List<String> loud(World w) {
        return w.made.stream().filter(h -> h.endsWith("true")).toList();
    }

    @Test
    void theDefaultStepMakesAllTaken() {
        assertEquals(FragStreaks.MAX_HOLES, QualityTable.FRAG_HOLES.at(Quality.HIGH));
        // the rays themselves are seen at every step
        assertEquals(N, QualityTable.FRAG_STREAKS.at(Quality.MINIMAL));
    }

    @Test
    void theSmokeGoesEveryWayAndUp() {
        double[] v = new double[3], sum = new double[3];
        for (int i = 0; i < FragStreaks.PUFFS; i++) {
            FragStreaks.puff(3, i, v);
            for (int a = 0; a < 3; a++) sum[a] += v[a];
            assertTrue(Math.abs(v[0]) + Math.abs(v[1]) + Math.abs(v[2]) < 0.3);
        }
        assertTrue(sum[1] > 0.1);
    }

    @Test
    void aStreakIsAStripFacingTheEye() {
        List<Integer> colours = new ArrayList<>();
        FragStreaks.streak(new float[] {0, 0, 5, 1, 0, 5, Float.intBitsToFloat(0xFFF8E0), Float.intBitsToFloat(0xC83408), 0.001F, 0.03F, 1F, 0.15F}, (x, y, z, argb) -> {
            assertEquals(5, z, 1e-5);
            assertTrue(Math.abs(y) <= 0.0301);
            colours.add(argb);
        });
        assertEquals(8, colours.size());
        assertEquals(List.of(0xFFFFF8E0, 0xFFFFF8E0, 0x26C83408, 0x26C83408), colours.subList(0, 4));
    }
}
