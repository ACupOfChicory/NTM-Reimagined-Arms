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
                want.add(i + " " + d[0] * FragStreaks.REACH + " " + d[1] * FragStreaks.REACH + " " + d[2] * FragStreaks.REACH);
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
            for (double age = 0.001; age < 0.3; age += 0.001) for (float[] k : trails(s, age)) for (int o = 0; o < 6; o += 3) {
                double far = Math.sqrt(k[o] * k[o] + k[o + 1] * k[o + 1] + k[o + 2] * k[o + 2]);
                assertTrue(far <= 3 + 1e-4, spec.kind() + " " + far);
                most = Math.max(most, far);
            }
            assertEquals(3, most, 1e-3);
        }
    }

    // the trails and sparks of a frame, without the splinters; and the splinters
    private static List<float[]> trails(FragStreaks s, double age) {
        return s.frame(0, age, 0, 0, 0, 0.001F).stream().filter(k -> k.length == 12).toList();
    }

    private static List<float[]> splinters(FragStreaks s, double age) {
        return s.frame(0, age, 0, 0, 0, 0.001F).stream().filter(k -> k.length == 14).toList();
    }

    private static double far(float[] k) {
        return Math.sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2]);
    }

    // they fly fast and straight to the end of their way, hardly slower there, and go out
    @Test
    void theyFlyStraightAndHardlySlow() {
        for (FragSpec spec : ALL) {
            FragStreaks s = new FragStreaks();
            burst(s, spec, 24, 200, 3, new World(0, 0));
            List<float[]> a = trails(s, 0.02), b = trails(s, 0.04), c = trails(s, 0.07);
            assertEquals(200, a.size());
            assertEquals(200, c.size());
            assertEquals(200, splinters(s, 0.04).size());
            for (int i = 0; i < 200; i++) {
                double early = far(b.get(i)) - far(a.get(i)), late = (far(c.get(i)) - far(b.get(i))) / 1.5;
                assertTrue(early > 0.9, "a block in a fiftieth of a second: " + early);
                assertTrue(late < early && late > 0.95 * early, early + " then " + late);
                for (int o = 0; o < 3; o++) assertEquals(a.get(i)[o] / far(a.get(i)), c.get(i)[o] / far(c.get(i)), 1e-4, "straight");
                assertTrue(a.get(i)[10] > 0 && a.get(i)[10] < 1 && a.get(i)[11] == 0);
                // the head is a colour and no more: with the strength in it, it could be no number
                assertFalse(Float.isNaN(a.get(i)[6]) || Float.isNaN(a.get(i)[7]));
            }
            double most = 0;
            for (double age = 0.05; age < 0.3; age += 0.001) for (float[] k : trails(s, age)) most = Math.max(most, far(k));
            assertEquals(FragStreaks.REACH, most, 0.2);
            assertTrue(s.frame(0, 0.3, 0, 0, 0, 0.001F).isEmpty(), "out");
            assertTrue(s.frame(0, 0.05, 0, 0, 0, 0.001F).isEmpty(), "and gone");
        }
    }

    // a splinter is a small flat piece about the head of its trail, and it turns
    @Test
    void theSplintersTurn() {
        FragStreaks s = new FragStreaks();
        burst(s, FragSpec.AIRBURST, 24, 200, 0, new World(0, 0));
        List<float[]> heads = trails(s, 0.05), a = splinters(s, 0.05), b = splinters(s, 0.06);
        int turned = 0;
        for (int i = 0; i < 200; i++) {
            float[] k = a.get(i), h = heads.get(i), n = b.get(i);
            for (int c = 0; c < 4; c++) for (int o = 0; o < 3; o++) assertEquals(h[o], k[c * 3 + o], 0.13);
            double dot = 0, la = 0, lb = 0;
            for (int o = 0; o < 3; o++) {
                double x = k[o] - k[6 + o], y = n[o] - n[6 + o];
                dot += x * y;
                la += x * x;
                lb += y * y;
            }
            assertTrue(la > 0.0009 && Math.abs(Math.sqrt(la) - Math.sqrt(lb)) < 1e-3, "its own size");
            if (dot < 0.98 * Math.sqrt(la * lb)) turned++;
            List<Integer> at = new ArrayList<>();
            FragStreaks.streak(k, (x, y, z, argb) -> at.add(argb));
            assertEquals(8, at.size());
            assertEquals(255, at.getFirst() >>> 24);
        }
        assertTrue(turned > 150, turned + " turned");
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

    // the same trail twice as far is half as wide on the screen, until a pixel; from there it fades instead
    @Test
    void aTrailDoesNotGrowWithTheDistance() {
        float pixel = 0.001F, width = 0.01F;
        for (float z : new float[] {2, 5, 10, 20, 40, 80}) {
            float[] y = {0}, seen = {0};
            FragStreaks.streak(new float[] {0, 0, z, 1, 0, z, Float.intBitsToFloat(0xFFF8E0), Float.intBitsToFloat(0xC83408), pixel, width, 1F, 0F}, (px, py, pz, argb) -> {
                if (px != 0) return;
                y[0] = Math.max(y[0], Math.abs(py));
                seen[0] = (argb >>> 24) / 255F;
            });
            assertTrue(y[0] <= Math.max(width, pixel * z / 2) + 1e-6, z + " blocks away: " + y[0]);
            assertEquals(width, y[0] * seen[0], 2e-4, "as much light as its own width gives");
        }
    }
}
