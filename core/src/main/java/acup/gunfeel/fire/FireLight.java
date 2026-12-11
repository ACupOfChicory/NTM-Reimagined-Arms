package acup.gunfeel.fire;

/**
 * The fires' lights: the burning places of a frame gathered into lights, at most {@link #MAX}, each a block light
 * level by how much burns there. They light the world through LambDynamicLights when it is in the game
 * ({@code FireLdl}), else through our own block light ({@code FireBlockLight}). The places are gathered by a grid fixed
 * in the world ({@link #MERGE} blocks), not by their order: a fire's flames burning up and down frame to frame do not
 * move it into another light. While the cells with fire are more than {@link #MAX}, the grid is taken twice and four
 * times as coarse (a group of small fires one light), and back finer only when the finer has two to spare; of more
 * cells than that, those lit last frame count twice (the owner 11-20: with many small fires on the screen the light
 * flickered: the strongest eight picked anew each frame, the set going round them).
 */
final class FireLight {
    static final int MAX = 8;
    /** The finest grid's cell (blocks): the places in one cell are one light. */
    static final double MERGE = 4.0;
    /** Grids: MERGE, 2 MERGE, 4 MERGE. */
    static final int GRIDS = 3;
    /** Numbers a light: x, y, z (world), level (a fraction: FireLdl and FireBlockLight hold it to whole levels). */
    static final int STRIDE = 4;
    /** LambDynamicLights' light moves when its fire's middle is this far (blocks; FireLdl.MOVE, the stand's count). */
    static final double LDL_MOVE = 2.0;
    /** LambDynamicLights' light takes a new level this far (levels) off it (FireLdl.BAND, the stand's count). */
    static final double LDL_BAND = 0.75;

    // the lights picked this frame
    private static final double[] LIGHTS = new double[MAX * STRIDE];
    private static int count;
    // candidates this frame: x, y, z, strength, ramp, 1 a flame bullet's (moving)
    private static final int C = 6;
    private static double[] cand = new double[64 * C];
    private static int candidates;
    // the grid in use (0 the finest), the cells lit last frame (their keys in it)
    private static int grid;
    private static final long[] LIT = new long[MAX];
    private static int litCount;

    private FireLight() {
    }

    /** A burning place this frame: {@code strength} as blocks of full fuel (a burning mob 1.5). */
    static void candidate(double x, double y, double z, double strength, int ramp) {
        candidate(x, y, z, strength, ramp, false);
    }

    /** The same, {@code moving}: a flame bullet's (the stand tells the still fires' lights from it). */
    static void candidate(double x, double y, double z, double strength, int ramp, boolean moving) {
        if (strength <= 0.01) return;
        if ((candidates + 1) * C > cand.length) cand = java.util.Arrays.copyOf(cand, cand.length * 2);
        int o = candidates++ * C;
        cand[o] = x;
        cand[o + 1] = y;
        cand[o + 2] = z;
        cand[o + 3] = strength;
        cand[o + 4] = ramp;
        cand[o + 5] = moving ? 1 : 0;
    }

    /** A light's block level from its strength: a small fire a torch (14), a big one a fire block (15). */
    static int level(double strength) {
        return (int) Math.round(levelOf(strength));
    }

    /** The same, its fraction kept (1 to 15). */
    static double levelOf(double strength) {
        return Math.max(1, Math.min(15, 11 + 2 * Math.log(1 + strength) / Math.log(2)));
    }

    /**
     * The candidates gathered into at most {@link #MAX} lights, the strongest (for the camera at cx, cy, cz) first;
     * {@code stand}, the stand's counts kept (26.2: ParticleStandHooks.ON).
     */
    static void pick(double cx, double cy, double cz, boolean stand) {
        // a flame bullet's (a stream's, a Daybreaker shell's) a light of its own, outside the cells (the owner 11-21: the
        // light flickered again: a stream's light going through the fires' cells moved their lights with it), at most
        // MOVING of them, the rest the still fires'
        int mv = 0;
        for (int i = 0; i < candidates && mv < MOVING; i++) if (cand[i * C + 5] != 0) MOVED[mv++] = i;
        int room = MAX - mv;
        // two cells' sets kept (the one in use and a finer one tried), nothing made anew a frame
        Cells c = CELLS_A.of(cand, candidates, MERGE * (1 << grid)), spare = CELLS_B;
        int g = grid;
        while (c.n > room && g < GRIDS - 1) c = c.of(cand, candidates, MERGE * (1 << ++g));
        while (g > 0 && g == grid) {
            Cells finer = spare.of(cand, candidates, MERGE * (1 << (g - 1)));
            if (finer.n > room - 2) break;
            spare = c;
            c = finer;
            g--;
        }
        if (g != grid) {
            litCount = 0;
            if (stand) standGridChanges++;
        }
        boolean sameGrid = g == grid;
        grid = g;
        count = c.choose(cx, cy, cz, LIT, litCount, room, CHOSEN);
        if (stand) standFlicker(c, count, sameGrid);
        litCount = count;
        int stillCount = count;
        for (int k = 0; k < count; k++) {
            int i = CHOSEN[k], o = k * STRIDE;
            LIT[k] = c.key[i];
            double s = c.sum[i * 4 + 3];
            LIGHTS[o] = c.sum[i * 4] / s;
            LIGHTS[o + 1] = c.sum[i * 4 + 1] / s;
            LIGHTS[o + 2] = c.sum[i * 4 + 2] / s;
            LIGHTS[o + 3] = levelOf(s);
        }
        if (stand) standMoved(stillCount);
        for (int k = 0; k < mv; k++, count++) {
            int i = MOVED[k] * C, o = count * STRIDE;
            LIGHTS[o] = cand[i];
            LIGHTS[o + 1] = cand[i + 1];
            LIGHTS[o + 2] = cand[i + 2];
            LIGHTS[o + 3] = levelOf(cand[i + 3]);
        }
        candidates = 0;
    }

    /** Flame bullets' lights at most (each its own, outside the still fires' cells). */
    static final int MOVING = 2;
    private static final int[] MOVED = new int[MOVING];

    private static final Cells CELLS_A = new Cells(), CELLS_B = new Cells();
    private static final int[] CHOSEN = new int[MAX];

    // the stand's: the still fires' cells last frame, all and those lit
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet STILL = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(),
            STILL_LIT = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** The stand's: still fires' lights put out or lit while their cells stayed (the owner 11-20, 11-21: flicker); grid changes. */
    static long standFlickers, standGridChanges;
    /** The stand's: still fires' lights moved or changed level past what FireLdl lets by, frame to frame. */
    static long standMovedLights;
    private static double[] standPrev = new double[0];

    private static void standMoved(int still) {
        double[] now = java.util.Arrays.copyOf(LIGHTS, still * STRIDE);
        if (standPrev.length == now.length && now.length > 0) for (int o = 0; o < now.length; o += STRIDE) {
            double best = Double.MAX_VALUE;
            int near = 0;
            for (int p = 0; p < standPrev.length; p += STRIDE) {
                double dx = now[o] - standPrev[p], dy = now[o + 1] - standPrev[p + 1], dz = now[o + 2] - standPrev[p + 2], dd = dx * dx + dy * dy + dz * dz;
                if (dd < best) {
                    best = dd;
                    near = p;
                }
            }
            if (best >= LDL_MOVE * LDL_MOVE || Math.abs(now[o + 3] - standPrev[near + 3]) >= LDL_BAND) standMovedLights++;
        } else if (standPrev.length != now.length && standPrev.length > 0) standMovedLights++;
        standPrev = now;
    }

    private static void standFlicker(Cells c, int chosen, boolean sameGrid) {
        var still = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        var lit = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int i = 0; i < c.n; i++) still.add(c.key[i]);
        for (int k = 0; k < chosen; k++) lit.add(c.key[CHOSEN[k]]);
        if (sameGrid) {
            for (long k : STILL_LIT) if (still.contains(k) && !lit.contains(k)) standFlickers++;
            for (long k : lit) if (STILL.contains(k) && !STILL_LIT.contains(k)) standFlickers++;
        }
        STILL.clear();
        STILL.addAll(still);
        STILL_LIT.clear();
        STILL_LIT.addAll(lit);
    }

    /**
     * The candidates by the cells of a grid: each cell's key and its sums x s, y s, z s, s, the cells by their keys and
     * a cell's candidates summed in their order. Its arrays kept and grown, made anew by {@link #of}.
     */
    static final class Cells {
        long[] key = new long[64];
        double[] sum = new double[64 * 4];
        int n;
        // the candidates' keys and their order (by key, then as they came: as a stable sort by key leaves them)
        private long[] keys = new long[64];
        private int[] order = new int[64];
        private double[] w = new double[64];
        private int[] merged = new int[64];

        /** This set made anew of the candidates by a grid of {@code size} blocks; itself. */
        Cells of(double[] cand, int candidates, double size) {
            if (keys.length < candidates) {
                int l = Math.max(candidates, keys.length * 2);
                keys = new long[l];
                order = new int[l];
                key = new long[l];
                sum = new double[l * 4];
                w = new double[l];
                merged = new int[l];
            }
            long[] ks = keys;
            // the still fires' only (a flame bullet's is a light of its own: pick)
            int still = 0;
            for (int i = 0; i < candidates; i++) {
                int o = i * C;
                if (cand[o + 5] != 0) continue;
                ks[i] = key(Math.floor(cand[o] / size), Math.floor(cand[o + 1] / size), Math.floor(cand[o + 2] / size));
                order[still++] = i;
            }
            sort(order, still, false);
            long[] k = key;
            double[] s = sum;
            java.util.Arrays.fill(s, 0, candidates * 4, 0.0);
            int m = -1;
            for (int j = 0; j < still; j++) {
                int i = order[j], o = i * C;
                if (m < 0 || k[m] != ks[i]) k[++m] = ks[i];
                double wt = cand[o + 3];
                s[m * 4] += cand[o] * wt;
                s[m * 4 + 1] += cand[o + 1] * wt;
                s[m * 4 + 2] += cand[o + 2] * wt;
                s[m * 4 + 3] += wt;
            }
            n = m + 1;
            return this;
        }

        private static long key(double x, double y, double z) {
            return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
        }

        /**
         * At most {@code most} cells into {@code out}, the strongest first by their strength, a far one counting for
         * less and one of {@code lit} (the last frame's) twice (equal ones in the cells' order); how many.
         */
        int choose(double cx, double cy, double cz, long[] lit, int litCount, int most, int[] out) {
            double[] ws = w;
            for (int i = 0; i < n; i++) {
                order[i] = i;
                double s = sum[i * 4 + 3], dx = sum[i * 4] / s - cx, dy = sum[i * 4 + 1] / s - cy, dz = sum[i * 4 + 2] / s - cz;
                ws[i] = s / (1 + (dx * dx + dy * dy + dz * dz) * 0.002);
                for (int j = 0; j < litCount; j++) if (lit[j] == key[i]) {
                    ws[i] *= 2;
                    break;
                }
            }
            sort(order, n, true);
            int m = Math.min(n, most);
            System.arraycopy(order, 0, out, 0, m);
            return m;
        }

        // a before b: by the candidates' keys (byWeight false) or the cells' weights, the greater first (true); alike, by
        // their numbers (so the order is the one a stable sort leaves)
        private boolean before(int a, int b, boolean byWeight) {
            int c = byWeight ? Double.compare(w[b], w[a]) : Long.compare(keys[a], keys[b]);
            return c != 0 ? c < 0 : a < b;
        }

        // the first n of a sorted by before(), in place (a merge sort from the bottom, its other half kept: no garbage)
        private void sort(int[] a, int n, boolean byWeight) {
            int[] from = a, to = merged;
            for (int width = 1; width < n; width *= 2) {
                for (int lo = 0; lo < n; lo += 2 * width) {
                    int mid = Math.min(lo + width, n), hi = Math.min(lo + 2 * width, n), i = lo, j = mid, k = lo;
                    while (i < mid && j < hi) to[k++] = before(from[j], from[i], byWeight) ? from[j++] : from[i++];
                    while (i < mid) to[k++] = from[i++];
                    while (j < hi) to[k++] = from[j++];
                }
                int[] t = from;
                from = to;
                to = t;
            }
            if (from != a) System.arraycopy(from, 0, a, 0, n);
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
        standPrev = new double[0];
        STILL.clear();
        STILL_LIT.clear();
        count = 0;
        candidates = 0;
        litCount = 0;
        grid = 0;
    }
}
