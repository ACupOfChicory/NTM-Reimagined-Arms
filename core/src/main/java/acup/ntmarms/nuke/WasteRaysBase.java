package acup.ntmarms.nuke;

import acup.ntmarms.GameMath;
import acup.ntmarms.PosLong;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * NTM's blast rays (BlockAllocatorStandard's) worked out cheaper: NTM's steps a ray 0.3 of a block at a time and looks
 * up the block, its resistance and the set at each step, three or four times a block, and the many rays near the middle
 * the same blocks again: here a block's resistance is looked up once for the whole pass, and a block is taken the first
 * time only (where NTM's set first took it, so the version's set is built alike and goes round in the same order). The
 * rays, their random power and its losses are NTM's, step for step. The version asks the world and makes its set
 * (WasteRays on 26.2).
 */
public final class WasteRaysBase {
    private WasteRaysBase() {
    }

    /** A block's resistance to the blast; {@link #AIR}: air. */
    public interface Resistance {
        float at(int x, int y, int z);
    }

    /** The world's random, drawn once a ray. */
    public interface Random {
        float next();
    }

    /** The chunks that are there to be read (a chunk's x and z): asking for a block of another loads or makes it. */
    public interface Chunks {
        boolean loaded(int x, int z);
    }

    public static final float AIR = Float.NaN;
    private static final float UNSEEN = Float.NEGATIVE_INFINITY;

    /** The blocks the rays take (keys, PosLong.block), in the order NTM's set first took each. */
    public static LongArrayList rays(int resolution, float size, double x, double y, double z, Random random, Resistance resistance) {
        return trace(resolution, size, x, y, z, Double.POSITIVE_INFINITY, true, random, resistance);
    }

    // a ray this far past the edge is in no block whose middle is within it (a block's middle is 0.71 at most from any
    // point of it, across the ground)
    private static final double PAST_EDGE = 0.75;

    /**
     * The blocks of a wasteland pass: the ones {@link #rays} would take that are not air and are less than {@code outer}
     * across the ground from the blast (as {@link MiniWasteMutatorBase#laid} measures it), in the same order. A ray goes
     * out and never back, so it ends at the edge and what is within comes out the same; whole, the rays go 1.7 times as
     * far. A chunk that is not loaded is not read, a ray crosses it as air. A block on the border of one is left out: to
     * change a block is to update the ones beside it, and that loads their chunk.
     */
    public static LongArrayList waste(int resolution, float size, double x, double y, double z, double outer, Random random, Chunks chunks, Resistance resistance) {
        Loaded loaded = new Loaded(chunks);
        LongArrayList reached = trace(resolution, size, x, y, z, outer + PAST_EDGE, false, random,
                (bx, by, bz) -> loaded.at(bx >> 4, bz >> 4) ? resistance.at(bx, by, bz) : AIR);
        LongArrayList out = new LongArrayList(reached.size());
        for (int i = 0, n = reached.size(); i < n; i++) {
            long key = reached.getLong(i);
            int bx = PosLong.blockX(key), bz = PosLong.blockZ(key);
            if (Math.hypot(bx + 0.5 - x, bz + 0.5 - z) < outer && loaded.beside(bx, bz)) out.add(key);
        }
        return out;
    }

    /** The chunks, each asked about once a pass. */
    private static final class Loaded {
        private final Chunks chunks;
        private final LongOpenHashSet there = new LongOpenHashSet(), absent = new LongOpenHashSet();

        Loaded(Chunks chunks) {
            this.chunks = chunks;
        }

        boolean at(int cx, int cz) {
            long key = PosLong.section(cx, 0, cz);
            if (there.contains(key)) return true;
            if (absent.contains(key)) return false;
            boolean loaded = chunks.loaded(cx, cz);
            (loaded ? there : absent).add(key);
            return loaded;
        }

        /** The four blocks beside this one are in loaded chunks. */
        boolean beside(int bx, int bz) {
            int cx = bx >> 4, cz = bz >> 4, x = bx & 15, z = bz & 15;
            return (x != 0 || at(cx - 1, cz)) && (x != 15 || at(cx + 1, cz)) && (z != 0 || at(cx, cz - 1)) && (z != 15 || at(cx, cz + 1));
        }
    }

    // the rays, each to {@code reach} across the ground at most; {@code air}: the air they go through taken too
    private static LongArrayList trace(int resolution, float size, double x, double y, double z, double reach, boolean air, Random random, Resistance resistance) {
        double reachSqr = reach * reach;
        LongArrayList out = new LongArrayList();
        LongOpenHashSet taken = new LongOpenHashSet();
        Long2FloatOpenHashMap known = new Long2FloatOpenHashMap();
        known.defaultReturnValue(UNSEEN);
        for (int i = 0; i < resolution; ++i) {
            for (int j = 0; j < resolution; ++j) {
                for (int k = 0; k < resolution; ++k) {
                    if (i != 0 && i != resolution - 1 && j != 0 && j != resolution - 1 && k != 0 && k != resolution - 1) continue;
                    // NTM's sums, float and double as there
                    double d0 = (double) ((float) i / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d1 = (double) ((float) j / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d2 = (double) ((float) k / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
                    d0 /= d3;
                    d1 /= d3;
                    d2 /= d3;
                    float power = size * (0.7F + random.next() * 0.6F);
                    double cx = x, cy = y, cz = z;
                    // the block the ray is in: its key and its resistance
                    long key = 0;
                    boolean in = false;
                    float r = AIR;
                    for (float step = 0.3F; power > 0.0F; power -= step * 0.75F) {
                        if ((cx - x) * (cx - x) + (cz - z) * (cz - z) > reachSqr) break;
                        int bx = GameMath.floor(cx), by = GameMath.floor(cy), bz = GameMath.floor(cz);
                        long now = PosLong.block(bx, by, bz);
                        if (!in || now != key) {
                            in = true;
                            key = now;
                            r = known.get(key);
                            if (r == UNSEEN) {
                                r = resistance.at(bx, by, bz);
                                known.put(key, r);
                            }
                        }
                        if (!Float.isNaN(r)) power -= (r + 0.3F) * step;
                        if (power > 0.0F && taken.add(key) && (air || !Float.isNaN(r))) out.add(key);
                        cx += d0 * (double) step;
                        cy += d1 * (double) step;
                        cz += d2 * (double) step;
                    }
                }
            }
        }
        return out;
    }
}
