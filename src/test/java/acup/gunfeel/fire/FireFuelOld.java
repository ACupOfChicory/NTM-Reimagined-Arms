package acup.gunfeel.fire;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * FireFuel as it was on 26.2 (BlockPos.asLong in dropOn): FireFuelCoreTest's reference.
 *
 * The burning fuel on the ground (only what is seen; NTM's damage is its own): cells an eighth of a block, each with
 * its fuel. The more fuel, the more cubes rise from the cell (the demo: 6 a second for each unit of fuel, a full cell
 * 1.5) and the longer they live. Fuel is there only while NTM burns there: while one of NTM's lingering fires covers a
 * cell, its fuel stays as it was laid (NTM's fire burns the same to its end, its damage too); once none does (the fire's
 * gone, its damage too), what is left burns away at {@link #DRAIN} a second (the coordinator 11-19: the look must not
 * lie about the damage). Fuel added on top (none yet: the stream's) burns down a twenty-fifth a second, the demo's.
 * A cell is of one fuel's ramp: fires of two fuels over the same ground burn in cells of their own, both seen; fires of
 * one fuel over one cell add up (to {@link #CAP}: the owner 11-19, fire on fire is thicker).
 * A cell also keeps its tongues' rise (a wide fire's are taller) and how much open sky is over it (its cubes' day).
 */
final class FireFuelOld {
    /** Cells to a block's side. */
    static final int PER_BLOCK = 8;
    /** The demo's: cubes a second from a cell for each unit of fuel (its 1800 / 300). */
    static final float CUBES = 6F;
    static final float BURN = 1F / 25F, DRAIN = 1F, FLOOR = 0.25F, CAP = 1.5F;
    /**
     * A Daybreaker's shell bursting on burning ground of its fuel (the owner 11-20: fire on fire is seen, every shot;
     * then «давай +2»): fuel over the cap, {@link #FLARE} at most over it, burning off at {@link #FLARE_DRAIN} a second
     * (some three seconds).
     */
    static final float FLARE = 2F, FLARE_DRAIN = 0.7F;
    /** The flare's cap in use: FLARE; the stand's fire-d-*-f1 the one before (1, burning off as fast). */
    static float flare = FLARE;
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
    // the fires over a cell: the game tick they were last added up in, their sum then, the sum of the tick before
    long[] at = new long[256];
    float[] sum = new float[256], last = new float[256];

    FireFuelOld() {
        index.defaultReturnValue(-1);
    }

    /** A cell's key: its column (eighths of a block), its ground's height in half blocks, its ramp. */
    static long key(int cellX, int cellZ, double ground, int r) {
        long hy = (long) Math.floor(ground * 2.0);
        return (cellX & 0xFFFFFFL) << 39 | (cellZ & 0xFFFFFFL) << 15 | (hy & 0xFFFL) << 3 | r & 7L;
    }

    /** The cell of a ramp at a column and ground height (made empty if new); its index. */
    int touch(int cellX, int cellZ, double ground, int r) {
        long k = key(cellX, cellZ, ground, r);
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
        at[i] = Long.MIN_VALUE;
        sum[i] = last[i] = 0F;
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

    /** A shell's burst over a cell ({@link #FLARE}): its fuel over the cap for a while. */
    void flare(int i, float amount) {
        fuel[i] = Math.min(CAP + flare, fuel[i] + amount);
    }

    /** A fire of NTM covers the cell now: its fuel stays as laid (the floor at least) while it does. */
    void hold(int i, float now) {
        held[i] = now;
        float keep = Math.max(FLOOR, base[i]);
        if (fuel[i] < keep) fuel[i] = keep;
    }

    /**
     * A fire of NTM covers the cell now (game tick {@code tick}), burning up ({@code grow} 0..1 of the fuel it laid
     * there, {@code laid}: VoxelFire.spread): the fires over it this tick add up, its fuel at their sum at least. One of
     * them gone (the sum of a tick less than the one before), its share goes with it.
     */
    void hold(int i, float now, float laid, float grow, long tick) {
        held[i] = now;
        if (at[i] != tick) {
            float done = at[i] == tick - 1 ? sum[i] : 0F;
            if (done > 0F && done < last[i]) fuel[i] = Math.max(done, fuel[i] - (last[i] - done));
            last[i] = done;
            sum[i] = 0F;
            at[i] = tick;
        }
        sum[i] = Math.min(CAP, sum[i] + Math.max(FLOOR, laid) * Math.max(0.02F, Math.min(1F, grow)));
        if (fuel[i] < sum[i]) fuel[i] = sum[i];
    }

    /**
     * {@code dt} seconds burnt: everything down a twenty-fifth a second, a shell's burst over the cap fast, what no fire
     * holds fast; empty cells go.
     */
    void step(float dt, float now) {
        if (dt <= 0F) return;
        int i = 0;
        while (i < count) {
            float f = fuel[i] - BURN * dt;
            if (f > CAP) f = Math.max(CAP, f - FLARE_DRAIN * flare / FLARE * dt);
            if (now - held[i] > HOLD) f -= DRAIN * dt;
            if (f <= 0F) {
                remove(i);
                continue;
            }
            fuel[i] = f;
            i++;
        }
    }

    /** The cells on or in one of {@code blocks} (their ground its top or within it) gone; how many. */
    int dropOn(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        int n = 0, i = 0;
        while (i < count) {
            int bx = Math.floorDiv(cx[i], PER_BLOCK), bz = Math.floorDiv(cz[i], PER_BLOCK);
            if (blocks.contains(net.minecraft.core.BlockPos.asLong(bx, (int) Math.floor(y[i] - 1e-3), bz))
                    || blocks.contains(net.minecraft.core.BlockPos.asLong(bx, (int) Math.floor(y[i] + 1e-3), bz))) {
                remove(i);
                n++;
                continue;
            }
            i++;
        }
        return n;
    }

    /** The cells of these keys (the first {@code n}) gone; how many were. */
    int dropKeys(long[] keys, int n) {
        int out = 0;
        for (int k = 0; k < n; k++) {
            int i = find(keys[k]);
            if (i < 0) continue;
            remove(i);
            out++;
        }
        return out;
    }

    /** The cells of a ramp in the box (block coordinates) gone; how many were. */
    int dropIn(double x0, double y0, double z0, double x1, double y1, double z1, int r) {
        int out = 0, i = 0;
        while (i < count) {
            double x = (cx[i] + 0.5) / PER_BLOCK, z = (cz[i] + 0.5) / PER_BLOCK;
            if (ramp[i] == r && x >= x0 && x <= x1 && z >= z0 && z <= z1 && y[i] >= y0 && y[i] <= y1) {
                remove(i);
                out++;
                continue;
            }
            i++;
        }
        return out;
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
        at[i] = at[last];
        sum[i] = sum[last];
        this.last[i] = this.last[last];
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
        at = java.util.Arrays.copyOf(at, n);
        sum = java.util.Arrays.copyOf(sum, n);
        last = java.util.Arrays.copyOf(last, n);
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
