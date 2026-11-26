package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.management.ManagementFactory;

import org.junit.jupiter.api.Test;

/**
 * WoodBoxesBase against main's WoodBoxes: the boards of every kind and key bit for bit, the keys of every set of
 * neighbours as main's expressions made them, the cells made once and given again without making anything.
 */
class WoodBoxesSameTest {
    @Test
    void sameBoards() {
        for (int kind = 0; kind < 4; kind++)
            for (int key = 0; key < 32; key++) {
                assertArrayEquals(WoodBoxesOld.make(kind, key), WoodBoxesBase.make(kind, key), kind + " " + key);
                assertArrayEquals(WoodBoxesOld.make(kind, key), WoodBoxesBase.cells(kind, key), kind + " " + key);
            }
    }

    // main's key expressions, the reads as arguments
    private static int oldBarrier(boolean w, boolean e, boolean n, boolean s, boolean above) {
        return (w ? 1 : 0) | (e ? 2 : 0) | (n ? 4 : 0) | (s ? 8 : 0) | (above ? 16 : 0);
    }

    private static int oldRoof(boolean w, boolean e) {
        return (w ? 1 : 0) | (e ? 2 : 0);
    }

    private static int oldScaffold(boolean w, boolean e, boolean n, boolean s, boolean up) {
        return (w ? 1 : 0) | (e ? 2 : 0) | (n ? 4 : 0) | (s ? 8 : 0) | (up ? 16 : 0);
    }

    @Test
    void sameKeys() {
        for (int m = 0; m < 32; m++) {
            boolean a = (m & 1) != 0, b = (m & 2) != 0, c = (m & 4) != 0, d = (m & 8) != 0, e = (m & 16) != 0;
            assertEquals(oldBarrier(a, b, c, d, e), WoodBoxesBase.barrierKey(a, b, c, d, e), "barrier " + m);
            assertEquals(oldScaffold(a, b, c, d, e), WoodBoxesBase.scaffoldKey(a, b, c, d, e), "scaffold " + m);
            assertEquals(oldRoof(a, b), WoodBoxesBase.roofKey(a, b), "roof " + m);
        }
    }

    @Test
    void madeOnce() {
        com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[][] first = new long[128][];
        for (int i = 0; i < 128; i++) first[i] = WoodBoxesBase.cells(i / 32, i % 32);
        long id = Thread.currentThread().threadId();
        // the least of five rounds (as SmokeMarchAllocTest): a cold JVM's first rounds count a few hundred bytes of its own
        // (the JIT at work: 160 and 208 in a JVM of this test alone), a copy per call would be 128 000 of them every round
        long made = Long.MAX_VALUE;
        for (int w = 0; w < 5 && made > 0; w++) {
            long before = bean.getThreadAllocatedBytes(id);
            int sum = 0;
            for (int r = 0; r < 1000; r++) for (int i = 0; i < 128; i++) sum += WoodBoxesBase.cells(i / 32, i % 32).length;
            made = Math.min(made, bean.getThreadAllocatedBytes(id) - before);
            assertEquals(128 * 1000 * 65, sum);
        }
        assertEquals(0L, made, "bytes made by 128 000 cells calls");
        for (int i = 0; i < 128; i++) assertSame(first[i], WoodBoxesBase.cells(i / 32, i % 32));
    }
}
