package acup.gunfeel.nuke;

import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;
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

    public static final float AIR = Float.NaN;
    private static final float UNSEEN = Float.NEGATIVE_INFINITY;

    /** The blocks the rays take (keys, PosLong.block), in the order NTM's set first took each. */
    public static LongArrayList rays(int resolution, float size, double x, double y, double z, Random random, Resistance resistance) {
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
                        if (power > 0.0F && taken.add(key)) out.add(key);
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
