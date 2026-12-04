package acup.gunfeel.fire;

import net.minecraft.world.phys.Vec3;

/** FireLight as it was before its scratch arrays were kept (FireLightSameTest's reference).
 * The fires' lights: the burning places of a frame gathered into lights, at most {@link #MAX}, each a block light
 * level by how much burns there. They light the world through LambDynamicLights when it is in the game
 * ({@link FireLdl}), else through our own block light ({@link FireBlockLight}). The places are gathered by a grid fixed
 * in the world ({@link #MERGE} blocks), not by their order: a fire's flames burning up and down frame to frame do not
 * move it into another light. While the cells with fire are more than {@link #MAX}, the grid is taken twice and four
 * times as coarse (a group of small fires one light), and back finer only when the finer has two to spare; of more
 * cells than that, those lit last frame count twice (the owner 11-20: with many small fires on the screen the light
 * flickered: the strongest eight picked anew each frame, the set going round them).
 */
final class FireLightOld {
    static final int MAX = 8;
    /** The finest grid's cell (blocks): the places in one cell are one light. */
    static final double MERGE = 4.0;
    /** Grids: MERGE, 2 MERGE, 4 MERGE. */
    static final int GRIDS = 3;
    /** Numbers a light: x, y, z (world), level (a fraction: FireLdl and FireBlockLight hold it to whole levels). */
    static final int STRIDE = 4;

    // the lights picked this frame
    private static final double[] LIGHTS = new double[MAX * STRIDE];
    private static int count;
    // candidates this frame: x, y, z, strength, ramp
    private static double[] cand = new double[64 * 5];
    private static int candidates;
    // the grid in use (0 the finest), the cells lit last frame (their keys in it)
    private static int grid;
    private static final long[] LIT = new long[MAX];
    private static int litCount;

    private FireLightOld() {
    }

    /** A burning place this frame: {@code strength} as blocks of full fuel (a burning mob 1.5). */
    static void candidate(double x, double y, double z, double strength, int ramp) {
        if (strength <= 0.01) return;
        if ((candidates + 1) * 5 > cand.length) cand = java.util.Arrays.copyOf(cand, cand.length * 2);
        int o = candidates++ * 5;
        cand[o] = x;
        cand[o + 1] = y;
        cand[o + 2] = z;
        cand[o + 3] = strength;
        cand[o + 4] = ramp;
    }

    /** A light's block level from its strength: a small fire a torch (14), a big one a fire block (15). */
    static int level(double strength) {
        return (int) Math.round(levelOf(strength));
    }

    /** The same, its fraction kept (1 to 15). */
    static double levelOf(double strength) {
        return Math.max(1, Math.min(15, 11 + 2 * Math.log(1 + strength) / Math.log(2)));
    }

    /** The candidates gathered into at most {@link #MAX} lights, the strongest (for the camera) first. */
    static void pick(Vec3 cam) {
        Cells c = new Cells(cand, candidates, MERGE * (1 << grid));
        int g = grid;
        while (c.n > MAX && g < GRIDS - 1) c = new Cells(cand, candidates, MERGE * (1 << ++g));
        while (g > 0 && g == grid) {
            Cells finer = new Cells(cand, candidates, MERGE * (1 << (g - 1)));
            if (finer.n > MAX - 2) break;
            c = finer;
            g--;
        }
        if (g != grid) litCount = 0;
        grid = g;
        int[] chosen = c.choose(cam, LIT, litCount, MAX);
        count = chosen.length;
        litCount = count;
        for (int k = 0; k < count; k++) {
            int i = chosen[k], o = k * STRIDE;
            LIT[k] = c.key[i];
            double s = c.sum[i * 4 + 3];
            LIGHTS[o] = c.sum[i * 4] / s;
            LIGHTS[o + 1] = c.sum[i * 4 + 1] / s;
            LIGHTS[o + 2] = c.sum[i * 4 + 2] / s;
            LIGHTS[o + 3] = levelOf(s);
        }
        candidates = 0;
    }

    /** The candidates by the cells of a grid of {@code size} blocks: each cell's key and its sums x s, y s, z s, s. */
    static final class Cells {
        final long[] key;
        final double[] sum;
        final int n;

        Cells(double[] cand, int candidates, double size) {
            long[] keys = new long[candidates];
            Integer[] order = new Integer[candidates];
            for (int i = 0; i < candidates; i++) {
                int o = i * 5;
                keys[i] = key(Math.floor(cand[o] / size), Math.floor(cand[o + 1] / size), Math.floor(cand[o + 2] / size));
                order[i] = i;
            }
            java.util.Arrays.sort(order, (a, b) -> Long.compare(keys[a], keys[b]));
            long[] k = new long[candidates];
            double[] s = new double[candidates * 4];
            int m = -1;
            for (int j = 0; j < candidates; j++) {
                int i = order[j], o = i * 5;
                if (m < 0 || k[m] != keys[i]) k[++m] = keys[i];
                double w = cand[o + 3];
                s[m * 4] += cand[o] * w;
                s[m * 4 + 1] += cand[o + 1] * w;
                s[m * 4 + 2] += cand[o + 2] * w;
                s[m * 4 + 3] += w;
            }
            n = m + 1;
            key = k;
            sum = s;
        }

        private static long key(double x, double y, double z) {
            return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
        }

        /**
         * At most {@code most} cells, the strongest first by their strength, a far one counting for less and one of
         * {@code lit} (the last frame's) twice.
         */
        int[] choose(Vec3 cam, long[] lit, int litCount, int most) {
            Integer[] order = new Integer[n];
            double[] w = new double[n];
            for (int i = 0; i < n; i++) {
                order[i] = i;
                double s = sum[i * 4 + 3], dx = sum[i * 4] / s - cam.x, dy = sum[i * 4 + 1] / s - cam.y, dz = sum[i * 4 + 2] / s - cam.z;
                w[i] = s / (1 + (dx * dx + dy * dy + dz * dz) * 0.002);
                for (int j = 0; j < litCount; j++) if (lit[j] == key[i]) {
                    w[i] *= 2;
                    break;
                }
            }
            java.util.Arrays.sort(order, (a, b) -> Double.compare(w[b], w[a]));
            int[] out = new int[Math.min(n, most)];
            for (int i = 0; i < out.length; i++) out[i] = order[i];
            return out;
        }
    }

    /** The lights picked last (FireLdl and FireBlockLight read them on the client tick): {@link #STRIDE} numbers each. */
    static double[] lights() {
        return java.util.Arrays.copyOf(LIGHTS, count * STRIDE);
    }

    static int count() {
        return count;
    }

    /** The grid in use (0 the finest; the stand). */
    static int grid() {
        return grid;
    }

    static void clear() {
        count = 0;
        candidates = 0;
        litCount = 0;
        grid = 0;
    }
}
