package acup.gunfeel.fire;

import java.util.Arrays;

/**
 * The stream's smoke of a frame, kept until the game's own thread takes it: the stream runs on the cubes' thread, and
 * the game's list of new particles has no lock (two threads in it at once lose particles, or block it for good). Has no
 * lock either: written on the cubes' thread, read once that is waited for.
 */
final class FireSmokeQueue implements FireAmbient.Smoke {
    // a puff: thick (1) or thin (0), its place, its velocity
    private static final int EACH = 7;
    private double[] puffs = new double[EACH * 32];
    private int count;

    @Override
    public void smoke(boolean thick, double x, double y, double z, double vx, double vy, double vz) {
        int o = count * EACH;
        if (o == puffs.length) puffs = Arrays.copyOf(puffs, o * 2);
        puffs[o] = thick ? 1 : 0;
        puffs[o + 1] = x;
        puffs[o + 2] = y;
        puffs[o + 3] = z;
        puffs[o + 4] = vx;
        puffs[o + 5] = vy;
        puffs[o + 6] = vz;
        count++;
    }

    /** All kept, in the order it came, to {@code game} on this thread; none kept after, also when {@code game} fails. */
    void give(FireAmbient.Smoke game) {
        int n = count;
        count = 0;
        for (int o = 0; o < n * EACH; o += EACH)
            game.smoke(puffs[o] != 0, puffs[o + 1], puffs[o + 2], puffs[o + 3], puffs[o + 4], puffs[o + 5], puffs[o + 6]);
    }

    void clear() {
        count = 0;
    }
}
