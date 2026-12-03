package acup.gunfeel.nuke;

import java.util.HashSet;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.interfaces.IBlockAllocator;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The mini nuke's wasteland pass's rays ({@link MiniWasteMutator}): NTM's {@link BlockAllocatorStandard} worked out
 * cheaper, its blocks the same and in the same order. NTM's steps a ray 0.3 of a block at a time and looks up the
 * block, its resistance and the set at each step, three or four times a block, and the many rays near the middle the
 * same blocks again: here a block's resistance is looked up once for the whole pass, and a block goes into the set the
 * first time only (where NTM's set first took it, so the set is built alike and goes round in the same order). The
 * rays, their random power and its losses are NTM's, step for step. A blast with an exploder (whose rules may hang on
 * the power left) goes to NTM's own.
 */
public final class WasteRays implements IBlockAllocator {
    private final int resolution;

    public WasteRays(int resolution) {
        this.resolution = resolution;
    }

    @Override
    public HashSet<BlockPos> allocate(ExplosionVNT explosion, Level world, double x, double y, double z, float size) {
        if (explosion.exploder != null) return new BlockAllocatorStandard(resolution).allocate(explosion, world, x, y, z, size);
        return rays(resolution, size, x, y, z, () -> world.getRandom().nextFloat(), pos -> {
            BlockState state = world.getBlockState(pos);
            return state.isAir() ? AIR : explosion.blockResistance(world, pos, state);
        });
    }

    /** a block's resistance to the blast; {@link #AIR}: air */
    interface Resistance {
        float at(BlockPos pos);
    }

    interface Random {
        float next();
    }

    static final float AIR = Float.NaN;
    private static final float UNSEEN = Float.NEGATIVE_INFINITY;

    static HashSet<BlockPos> rays(int resolution, float size, double x, double y, double z, Random random, Resistance resistance) {
        HashSet<BlockPos> out = new HashSet<>();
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
                    // the block the ray is in: its key, its resistance and (once made) its position
                    long key = 0;
                    boolean in = false;
                    float r = AIR;
                    BlockPos pos = null;
                    for (float step = 0.3F; power > 0.0F; power -= step * 0.75F) {
                        int bx = Mth.floor(cx), by = Mth.floor(cy), bz = Mth.floor(cz);
                        long now = BlockPos.asLong(bx, by, bz);
                        if (!in || now != key) {
                            in = true;
                            key = now;
                            pos = null;
                            r = known.get(key);
                            if (r == UNSEEN) {
                                pos = new BlockPos(bx, by, bz);
                                r = resistance.at(pos);
                                known.put(key, r);
                            }
                        }
                        if (!Float.isNaN(r)) power -= (r + 0.3F) * step;
                        if (power > 0.0F && taken.add(key)) {
                            if (pos == null) pos = new BlockPos(bx, by, bz);
                            out.add(pos);
                        }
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
