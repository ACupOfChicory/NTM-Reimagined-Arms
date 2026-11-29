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

    // Counted in a JVM of its own, interpreted (-Xint): with the JIT the least of five rounds still caught the
    // compiler's own bytes under load (160 in charlie-72)
    @Test
    void madeOnce() throws Exception {
        String jvm = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        assertEquals(0L, Long.parseLong(line[line.length - 1].trim()), "bytes made by 128 000 cells calls: " + out);
    }

    static final class Alloc {
        public static void main(String[] args) {
            com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
            long[][] first = new long[128][];
            for (int i = 0; i < 128; i++) first[i] = WoodBoxesBase.cells(i / 32, i % 32);
            long id = Thread.currentThread().threadId();
            // the least of five rounds (as SmokeMarchAllocTest); a copy per call would be 128 000 of them every round
            long made = Long.MAX_VALUE;
            for (int w = 0; w < 5 && made > 0; w++) {
                long before = bean.getThreadAllocatedBytes(id);
                int sum = 0;
                for (int r = 0; r < 1000; r++) for (int i = 0; i < 128; i++) sum += WoodBoxesBase.cells(i / 32, i % 32).length;
                made = Math.min(made, bean.getThreadAllocatedBytes(id) - before);
                if (sum != 128 * 1000 * 65) throw new AssertionError("sum " + sum);
            }
            for (int i = 0; i < 128; i++) if (first[i] != WoodBoxesBase.cells(i / 32, i % 32)) throw new AssertionError("cells " + i + " made again");
            System.out.println(made);
        }
    }
}
