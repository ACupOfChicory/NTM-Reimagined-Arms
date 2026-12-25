package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

// LeastBytes lets the JVM's own bytes by and nothing the new code allocates more: neither at every call nor at one in
// several, whichever of a round's calls they fall on
class LeastBytesTest {
    static final int CALLS = 300;

    @Test
    void theSameCodePasses() throws Exception {
        LeastBytes.noMore(Same.class, "makes one, makes none");
    }

    @Test
    void oneMoreAtEveryCallFails() {
        var e = assertThrows(AssertionFailedError.class, () -> LeastBytes.noMore(EveryCall.class, "makes one, makes none"));
        assertTrue(e.getMessage().startsWith("stage 1: 0 -> "), e.getMessage());
    }

    @Test
    void oneMoreAtOneCallInSevenFails() {
        var e = assertThrows(AssertionFailedError.class, () -> LeastBytes.noMore(OneInSeven.class, "makes one, makes none"));
        assertTrue(e.getMessage().startsWith("stage 1: 0 -> "), e.getMessage());
    }

    // the JVM's bytes in two rounds of the five on either side: gone; with them what the code makes more is still there
    @Test
    void theJvmsOwnBytesDoNotCount() {
        Random r = new Random(5);
        for (int run = 0; run < 1000; run++) {
            long[][] same = null, more = null;
            int a = r.nextInt(LeastBytes.ROUNDS), b = r.nextInt(LeastBytes.ROUNDS);
            for (int k = 0; k < LeastBytes.ROUNDS; k++) {
                long old = 79048 + (k == a ? 728 : 0), now = 79048 + (k == b ? 728 : 0);
                same = LeastBytes.least(same, new long[][] {{old}, {now}});
                more = LeastBytes.least(more, new long[][] {{old}, {now + 16}});
            }
            assertArrayEquals(new long[][] {{79048}, {79048}}, same);
            long[][] m = more;
            assertThrows(AssertionFailedError.class, () -> LeastBytes.check(m[0], m[1]));
        }
    }

    // two rounds the same end the count; bytes of the JVM's own in one, or new code that makes more, do not
    @Test
    void twoRoundsTheSameAreEnough() throws Exception {
        assertEquals(2, rounds(new long[][] {{100}, {100}}, new long[][] {{100}, {100}}));
        // on the old side, where they would hide the new code's 16
        assertEquals(5, rounds(new long[][] {{828}, {116}}, new long[][] {{100}, {116}}));
        assertEquals(3, rounds(new long[][] {{100}, {828}}, new long[][] {{100}, {100}}));
        // once in two rounds
        assertEquals(5, rounds(new long[][] {{100}, {116}}, new long[][] {{100}, {100}}, new long[][] {{100}, {116}},
                new long[][] {{100}, {100}}, new long[][] {{100}, {116}}));
    }

    // rounds run, by what each gives (the last again and again)
    private static int rounds(long[][]... given) throws Exception {
        int[] n = {0};
        long[][] least = LeastBytes.counted(() -> given[Math.min(n[0]++, given.length - 1)]);
        assertEquals(100, least[0][0]);
        return n[0];
    }

    // a step left out of one round is out of all: the sums are of the same steps
    @Test
    void aStepLeftOutOfOneRoundIsOutOfAll() throws Exception {
        LeastBytes.Steps all = new LeastBytes.Steps(1, 10);
        // another step left out of every round; the JVM's bytes on the old side in all but the fifth
        all.counted(to -> {
            for (int step = 0; step < 10; step++) {
                if (step == to.round) to.leave(step);
                else to.add(step, new long[] {100 * step + (step == 9 ? 728 * (4 - to.round) : 0)}, new long[] {100 * step});
            }
        });
        assertEquals(LeastBytes.ROUNDS, all.rounds);
        assertArrayEquals(new long[][] {{3500}, {3500}}, all.least());
        assertEquals(5, all.left());
    }

    @Test
    void twoRoundsOfTheSameStepsAreEnough() throws Exception {
        for (int more : new int[] {0, 16}) {
            LeastBytes.Steps all = new LeastBytes.Steps(1, 10);
            all.counted(to -> {
                for (int step = 0; step < 10; step++) {
                    if (step == to.round) to.leave(step);
                    else to.add(step, new long[] {100 * step}, new long[] {100 * step + (step == 9 ? more : 0)});
                }
            });
            assertEquals(more == 0 ? 2 : LeastBytes.ROUNDS, all.rounds);
            // the rounds not run do not count for nothing made
            assertEquals(more, all.least()[1][0] - all.least()[0][0]);
            assertTrue(all.least()[0][0] > 0);
        }
    }

    // ---- the JVMs' mains: the new side makes one more array at one call in EVERY (0: never), in the second stage

    static volatile Object sink;
    static int called;

    static long[][] round(int every) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().threadId();
        long[][] n = new long[2][2];
        for (int i = 0; i < CALLS; i++) for (int side = 0; side < 2; side++) {
            long s = bean.getThreadAllocatedBytes(id);
            sink = new byte[64];
            n[side][0] += bean.getThreadAllocatedBytes(id) - s;
            s = bean.getThreadAllocatedBytes(id);
            if (side == 1 && every > 0 && ++called % every == 0) sink = new byte[1];
            n[side][1] += bean.getThreadAllocatedBytes(id) - s;
        }
        return n;
    }

    static final class Same {
        public static void main(String[] args) throws Exception {
            LeastBytes.count(() -> round(0));
        }
    }

    static final class EveryCall {
        public static void main(String[] args) throws Exception {
            LeastBytes.count(() -> round(1));
        }
    }

    static final class OneInSeven {
        public static void main(String[] args) throws Exception {
            LeastBytes.count(() -> round(7));
        }
    }
}
