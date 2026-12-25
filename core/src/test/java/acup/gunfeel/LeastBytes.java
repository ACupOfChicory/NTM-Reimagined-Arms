package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

/**
 * What old code and new allocate on the same calls, by stage: the new no more than the old. Counted in a JVM of the
 * test's own, interpreted (-Xint: a JIT's own bytes would be counted too).
 * <p>
 * The JVM still adds some bytes of its own now and then (728 at a time under load, to either side, even in a stage
 * whose code allocates nothing). So each side runs {@link #ROUNDS} times and each stage's least counts: such bytes only
 * ever add, and what the code allocates is there in every round, the rounds being alike (the same seeds). An allocation
 * that comes less often than once a round is not seen.
 */
public final class LeastBytes {
    public static final int ROUNDS = 5;

    private LeastBytes() {
    }

    /** The same calls on both sides: the bytes by side (0 the old, 1 the new) and stage. */
    public interface Round {
        long[][] run() throws Exception;
    }

    /** A round that hands its bytes over step by step ({@link Steps#add}, {@link Steps#leave}). */
    public interface StepRound {
        void run(Steps to) throws Exception;
    }

    // ---- in the test

    /** Runs {@code alloc}'s main, which ends in {@link #count} or {@link #countSteps}; {@code stages} names them. */
    public static void noMore(Class<?> alloc, String stages) throws Exception {
        long[][] n = run(alloc);
        System.out.println(alloc.getEnclosingClass().getSimpleName() + ": bytes interpreted (" + stages + "), the least of " + ROUNDS
                + " rounds: old " + line(n[0]) + ", new " + line(n[1]));
        check(n[0], n[1]);
    }

    static void check(long[] old, long[] now) {
        assertTrue(old.length > 0, "no stages");
        assertEquals(old.length, now.length, "stages");
        for (int i = 0; i < old.length; i++) assertTrue(now[i] <= old[i], "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static long[][] run(Class<?> alloc) throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process p = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), alloc.getName())
                .redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(0, p.waitFor(), out);
        String[] line = out.trim().split("\\R");
        assertTrue(line.length >= 2, out);
        long[][] n = new long[2][];
        for (int side = 0; side < 2; side++)
            n[side] = Arrays.stream(line[line.length - 2 + side].trim().split(" ")).mapToLong(Long::parseLong).toArray();
        return n;
    }

    // ---- in the JVM of its own

    /** One round uncounted (classes loaded, caches filled), then the counted ones; prints the least, the old's line first. */
    public static void count(Round round) throws Exception {
        round.run();
        long[][] least = null;
        for (int k = 0; k < ROUNDS; k++) least = least(least, round.run());
        print(least);
    }

    /**
     * As {@link #count}, for rounds some of whose steps a clock spoils: a step left out of one round is left out of all,
     * or the rounds' sums would not be of the same steps. More than {@code most} left out fails.
     */
    public static void countSteps(int stages, int steps, int most, StepRound round) throws Exception {
        round.run(new Steps(stages, steps));
        Steps all = new Steps(stages, steps);
        for (all.round = 0; all.round < ROUNDS; all.round++) round.run(all);
        int left = all.left();
        System.out.println("steps left out " + left + " of " + steps);
        if (left > most) throw new IllegalStateException("steps left out " + left + ", at most " + most);
        print(all.least());
    }

    public static final class Steps {
        // by round, side, stage, step
        private final long[][][][] got;
        private final boolean[] out;
        int round;

        Steps(int stages, int steps) {
            got = new long[ROUNDS][2][stages][steps];
            out = new boolean[steps];
        }

        public void add(int step, long[] old, long[] now) {
            for (int i = 0; i < old.length; i++) {
                got[round][0][i][step] = old[i];
                got[round][1][i][step] = now[i];
            }
        }

        public void leave(int step) {
            out[step] = true;
        }

        int left() {
            int n = 0;
            for (boolean o : out) if (o) n++;
            return n;
        }

        long[][] least() {
            long[][] least = null;
            for (long[][][] r : got) {
                long[][] sum = new long[2][r[0].length];
                for (int side = 0; side < 2; side++) for (int i = 0; i < sum[side].length; i++)
                    for (int step = 0; step < out.length; step++) if (!out[step]) sum[side][i] += r[side][i][step];
                least = LeastBytes.least(least, sum);
            }
            return least;
        }
    }

    static long[][] least(long[][] a, long[][] b) {
        if (a == null) return new long[][] {b[0].clone(), b[1].clone()};
        for (int side = 0; side < 2; side++) for (int i = 0; i < a[side].length; i++) a[side][i] = Math.min(a[side][i], b[side][i]);
        return a;
    }

    private static void print(long[][] n) {
        System.out.println(line(n[0]));
        System.out.println(line(n[1]));
    }

    private static String line(long[] n) {
        StringBuilder s = new StringBuilder();
        for (long v : n) s.append(s.length() == 0 ? "" : " ").append(v);
        return s.toString();
    }
}
