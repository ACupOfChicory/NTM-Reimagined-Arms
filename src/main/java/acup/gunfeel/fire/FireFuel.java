package acup.gunfeel.fire;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * The burning fuel on the ground (only what is seen; NTM's damage is its own): cells an eighth of a block, each with
 * its fuel. The more fuel, the more cubes rise from the cell (the demo: 6 a second for each unit of fuel, a full cell
 * 1.5) and the longer they live. Fuel is there only while NTM burns there: while one of NTM's lingering fires covers a
 * cell, its fuel stays as it was laid (NTM's fire burns the same to its end, its damage too); once none does (the fire's
 * gone, its damage too), what is left burns away at {@link #DRAIN} a second (the coordinator 11-19: the look must not
 * lie about the damage). Fuel added on top (none yet: the stream's) burns down a twenty-fifth a second, the demo's.
 * A cell also keeps its tongues' rise (a wide fire's are taller) and how much open sky is over it (its cubes' day).
 */
final class FireFuel {
    /** Cells to a block's side. */
    static final int PER_BLOCK = 8;
    /** The demo's: cubes a second from a cell for each unit of fuel (its 1800 / 300). */
    static final float CUBES = 6F;
    static final float BURN = 1F / 25F, DRAIN = 1F, FLOOR = 0.25F, CAP = 1.5F;
    /** Seconds a cell stays held after the last tick of a fire over it (a client tick is 0.05 s). */
    static final float HOLD = 0.15F;

    private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();
    int count;
    int[] cx = new int[256], cz = new int[256];
    double[] y = new double[256];
    float[] fuel = new float[256], held = new float[256], base = new float[256], rise = new float[256], sky = new float[256];
    byte[] ramp = new byte[256];
    long[] key = new long[256];
    /**
     * Whether the cell was in the view last frame (VoxelFire.inView): 1 it was, 0 it was not (its cubes are warmed up as
     * it comes in), 2 new since (seen first: it grows from nothing).
     */
    byte[] seen = new byte[256];

    FireFuel() {
        index.defaultReturnValue(-1);
    }

    /** A cell's key: its column (eighths of a block) and its ground's height in half blocks. */
    static long key(int cellX, int cellZ, double ground) {
        long hy = (long) Math.floor(ground * 2.0);
        return (cellX & 0x3FFFFFFL) << 38 | (cellZ & 0x3FFFFFFL) << 12 | hy & 0xFFFL;
    }

    /** The cell at a column and ground height (made empty if new); its index. */
    int touch(int cellX, int cellZ, double ground, int r) {
        long k = key(cellX, cellZ, ground);
        int i = index.get(k);
        if (i >= 0) return i;
        if (count == fuel.length) grow();
        i = count++;
        cx[i] = cellX;
        cz[i] = cellZ;
        y[i] = ground;
        fuel[i] = 0F;
        base[i] = 0F;
        rise[i] = 1F;
        sky[i] = 0F;
        held[i] = Float.NEGATIVE_INFINITY;
        ramp[i] = (byte) r;
        key[i] = k;
        seen[i] = 2;
        index.put(k, i);
        return i;
    }

    /** The index of a cell, or -1. */
    int find(long k) {
        return index.get(k);
    }

    /** Fuel added to a cell (to {@link #CAP} at most). */
    void add(int i, float amount) {
        fuel[i] = Math.min(CAP, fuel[i] + amount);
    }

    /** A fire of NTM covers the cell now: its fuel stays as laid (the floor at least) while it does. */
    void hold(int i, float now) {
        held[i] = now;
        float keep = Math.max(FLOOR, base[i]);
        if (fuel[i] < keep) fuel[i] = keep;
    }

    /**
     * A fire of NTM covers the cell now, burning up ({@code grow} 0..1 of its laid fuel: VoxelFire.spread): its fuel at
     * that share of it at least.
     */
    void hold(int i, float now, float grow) {
        held[i] = now;
        float keep = Math.max(FLOOR, base[i]) * Math.max(0.02F, Math.min(1F, grow));
        if (fuel[i] < keep) fuel[i] = keep;
    }

    /** {@code dt} seconds burnt: everything down a twenty-fifth a second, what no fire holds fast; empty cells go. */
    void step(float dt, float now) {
        if (dt <= 0F) return;
        int i = 0;
        while (i < count) {
            float f = fuel[i] - BURN * dt;
            if (now - held[i] > HOLD) f -= DRAIN * dt;
            if (f <= 0F) {
                remove(i);
                continue;
            }
            fuel[i] = f;
            i++;
        }
    }

    void clear() {
        count = 0;
        index.clear();
    }

    private void remove(int i) {
        index.remove(key[i]);
        int last = --count;
        if (i == last) return;
        cx[i] = cx[last];
        cz[i] = cz[last];
        y[i] = y[last];
        fuel[i] = fuel[last];
        held[i] = held[last];
        base[i] = base[last];
        rise[i] = rise[last];
        sky[i] = sky[last];
        ramp[i] = ramp[last];
        key[i] = key[last];
        seen[i] = seen[last];
        index.put(key[i], i);
    }

    private void grow() {
        int n = fuel.length * 2;
        cx = java.util.Arrays.copyOf(cx, n);
        cz = java.util.Arrays.copyOf(cz, n);
        y = java.util.Arrays.copyOf(y, n);
        fuel = java.util.Arrays.copyOf(fuel, n);
        held = java.util.Arrays.copyOf(held, n);
        base = java.util.Arrays.copyOf(base, n);
        rise = java.util.Arrays.copyOf(rise, n);
        sky = java.util.Arrays.copyOf(sky, n);
        ramp = java.util.Arrays.copyOf(ramp, n);
        key = java.util.Arrays.copyOf(key, n);
        seen = java.util.Arrays.copyOf(seen, n);
    }


    /**
     * How much of a lingering fire burns at a cell, 0..1, or -1 none (the owner 11-19: a spot, not a square): a blot
     * round the fire's middle, thickest there and thinning to its rim, the rim ragged (a wavy outline of the fire's own,
     * {@code seed}, and each cell's noise), and splashes round it (the demo's addFuel: small rounds thrown about).
     * {@code dx, dz} the cell's centre from the fire's, {@code half} half its width.
     */
    static float blot(double dx, double dz, double half, int cellX, int cellZ, long seed) {
        double r = Math.sqrt(dx * dx + dz * dz) / half, a = Math.atan2(dz, dx);
        double edge = 0.78 + 0.12 * Math.sin(2 * a + rnd(seed, 1) * 6.283) + 0.08 * Math.sin(3 * a + rnd(seed, 2) * 6.283)
                + 0.05 * Math.sin(5 * a + rnd(seed, 3) * 6.283) + 0.12 * (noise(cellX, cellZ) - 0.5);
        double best = -1;
        if (r < edge) {
            double k = 1 - (r / edge) * (r / edge);
            best = 0.25 + 0.75 * k * k;
        }
        int splashes = 4 + (int) (rnd(seed, 4) * 5);
        for (int i = 0; i < splashes; i++) {
            double sa = rnd(seed, 10 + i) * 6.283, sd = (0.75 + 0.5 * rnd(seed, 30 + i)) * half, sr = (0.1 + 0.18 * rnd(seed, 50 + i)) * half;
            double ex = dx - Math.cos(sa) * sd, ez = dz - Math.sin(sa) * sd, d = Math.sqrt(ex * ex + ez * ez) / sr;
            if (d < 1) best = Math.max(best, 0.5 * (1 - d * d) + 0.1);
        }
        return (float) best;
    }

    // a fire's own random 0..1 (its seed, the use)
    static double rnd(long seed, int use) {
        long h = seed * 0x9E3779B97F4A7C15L + use * 0xD1B54A32D192ED03L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** A cell's own noise 0..1. */
    static double noise(int cellX, int cellZ) {
        long h = cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53;
    }
}
