package acup.gunfeel.fire;

import acup.gunfeel.ParticleStandHooks;

/** Число новых языков пламени каждого комка за кадр; тело топлива не считается огнём. */
public final class FireDripProbe {
    public static final int FLIGHT = 0, WALL = 1, GROUND = 2;
    private static final long[] counts = new long[3], cubes = new long[3];
    private static final int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};

    private FireDripProbe() {}

    static void sample(int state, int emitted) {
        if (!ParticleStandHooks.ON) return;
        counts[state]++;
        cubes[state] += emitted;
        min[state] = Math.min(min[state], emitted);
    }

    /** Стенд забирает кадр, включая капли, не выпустившие ни одного кубика. */
    public static long[] take() {
        long[] frame = new long[9];
        for (int i = 0; i < 3; i++) {
            frame[i * 3] = counts[i];
            frame[i * 3 + 1] = cubes[i];
            frame[i * 3 + 2] = min[i];
            counts[i] = cubes[i] = 0;
            min[i] = Integer.MAX_VALUE;
        }
        return frame;
    }
}
