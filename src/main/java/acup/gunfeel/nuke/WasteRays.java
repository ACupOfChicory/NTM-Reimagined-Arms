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
 * NTM's blast rays for the mini nuke's wasteland pass ({@link MiniWasteMutator}) and NTM's own big blasts (the mini
 * nukes, at resolution {@link #NTM_FROM}: MixinNukeRays): NTM's {@link BlockAllocatorStandard} worked out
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
        return inWorld(explosion, world, x, y, z, size, resolution);
    }

    /** the stand's -Dntmgunfeel.standNtmRays=true: NTM's own rays everywhere (what they cost before) */
    public static final boolean STAND_NTM = Boolean.getBoolean("ntmgunfeel.standNtmRays");
    /** NTM's blasts with rays this fine or finer (the mini nukes, the det charge, the shuttle) get them worked out here */
    public static final int NTM_FROM = 64;
    private static volatile Boolean alone;

    /**
     * whether NTM's {@code allocator}'s rays go here (MixinNukeRays): NTM's own allocator, no exploder (whose rules
     * may hang on the power left), {@link #NTM_FROM} or finer, and no other mod's mixin in that class (then NTM's rays
     * are left as they are, and one line says so)
     */
    public static boolean forNtm(Object allocator, ExplosionVNT explosion, int resolution) {
        if (STAND_NTM || resolution < NTM_FROM || explosion.exploder != null || allocator.getClass() != BlockAllocatorStandard.class) return false;
        Boolean a = alone;
        if (a == null) alone = a = alone();
        return a;
    }

    private static boolean alone() {
        try {
            var info = org.spongepowered.asm.mixin.transformer.ClassInfo.forName("com/hbm/explosion/vanillant/standard/BlockAllocatorStandard");
            if (info != null) for (var m : info.getAppliedMixins()) {
                if (m.getClassName().startsWith("acup.gunfeel.")) continue;
                acup.gunfeel.DebugLog.LOGGER.info("[nuke] NTM's blast rays are changed by {} as well: left to NTM", m.getClassName());
                return false;
            }
            acup.gunfeel.DebugLog.LOGGER.info("[nuke] NTM's big blasts' rays worked out here (resolution {} and finer)", NTM_FROM);
        } catch (Throwable t) {
            // the check itself not there (another Mixin): the rays go here, as with no other mod
        }
        return true;
    }

    /** NTM's rays in {@code world}, as its allocator would give them (no exploder) */
    public static HashSet<BlockPos> inWorld(ExplosionVNT explosion, Level world, double x, double y, double z, float size, int resolution) {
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
