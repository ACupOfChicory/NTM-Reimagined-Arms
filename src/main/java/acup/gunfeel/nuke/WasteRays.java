package acup.gunfeel.nuke;

import java.util.HashSet;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.ExplosionBlockSelector;
import com.hbm.explosion.vanillant.standard.AttenuatedRayBlockSelector;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;

/**
 * NTM's blast rays for the mini nuke's wasteland pass ({@link MiniWasteMutator}) and NTM's own big blasts (the mini
 * nukes, at resolution {@link #NTM_FROM}: MixinNukeRays): NTM's {@link AttenuatedRayBlockSelector} worked out cheaper
 * ({@link WasteRaysBase}: its blocks the same and in the same order), the world asked and the set made here. The pass's
 * rays end at the edge of its waste and leave the chunks that are not loaded alone ({@link WasteRaysBase#waste}). A
 * blast with an exploder (whose rules may hang on the power left) or beside a build of Sable's goes to NTM's own.
 */
public final class WasteRays implements ExplosionBlockSelector {
    private final int resolution;
    private final double outer;

    /** The pass's: {@code outer}, how far across the ground from the blast its waste is laid. */
    public WasteRays(int resolution, double outer) {
        this.resolution = resolution;
        this.outer = outer;
    }

    @Override
    public HashSet<BlockPos> allocate(ComposableExplosion explosion, Level world, double x, double y, double z, float size) {
        if (explosion.exploder != null || besideBuilt(world, x, y, z, size)) return new AttenuatedRayBlockSelector(resolution).allocate(explosion, world, x, y, z, size);
        ChunkSource chunks = world.getChunkSource();
        // (getChunkNow: a chunk that is still being made is not waited for either)
        return set(WasteRaysBase.waste(resolution, size, x, y, z, outer, () -> world.getRandom().nextFloat(), (cx, cz) -> chunks.getChunkNow(cx, cz) != null,
                (bx, by, bz) -> resistance(explosion, world, new BlockPos(bx, by, bz))));
    }

    /** the stand's -Dntmgunfeel.standNtmRays=true: NTM's own rays everywhere (what they cost before) */
    public static final boolean STAND_NTM = Boolean.getBoolean("ntmgunfeel.standNtmRays");
    /** NTM's blasts with rays this fine or finer (the mini nukes, the det charge, the shuttle) get them worked out here */
    public static final int NTM_FROM = 64;
    private static volatile Boolean alone;

    /**
     * whether a ship or another moving build of Sable's is within the blast's reach: DE's allocator takes its blocks too
     * (SubLevelBlast, the same reach), the rays worked out here only the world's. Never in 26.2, whose NTM knows none
     */
    public static boolean besideBuilt(Level world, double x, double y, double z, float size) {
        //? if >=26 {
        return false;
        //?} else {
        /*return !com.hbm.backport.SubLevelBlast.around(world, x, y, z, size * 1.75 + 1).isEmpty();
        *///?}
    }

    /**
     * whether NTM's {@code allocator}'s rays go here (MixinNukeRays): NTM's own allocator, no exploder (whose rules
     * may hang on the power left), {@link #NTM_FROM} or finer, and no other mod's mixin in that class (then NTM's rays
     * are left as they are, and one line says so)
     */
    public static boolean forNtm(Object allocator, ComposableExplosion explosion, int resolution) {
        if (STAND_NTM || resolution < NTM_FROM || explosion.exploder != null || allocator.getClass() != AttenuatedRayBlockSelector.class) return false;
        Boolean a = alone;
        if (a == null) alone = a = alone();
        return a;
    }

    private static boolean alone() {
        try {
            var info = org.spongepowered.asm.mixin.transformer.ClassInfo.forName("com/hbm/explosion/vanillant/standard/AttenuatedRayBlockSelector");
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
    public static HashSet<BlockPos> inWorld(ComposableExplosion explosion, Level world, double x, double y, double z, float size, int resolution) {
        return rays(resolution, size, x, y, z, () -> world.getRandom().nextFloat(), pos -> resistance(explosion, world, pos));
    }

    private static float resistance(ComposableExplosion explosion, Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir() ? AIR : explosion.blockResistance(world, pos, state);
    }

    /** a block's resistance to the blast; {@link #AIR}: air */
    interface Resistance {
        float at(BlockPos pos);
    }

    interface Random extends WasteRaysBase.Random {
    }

    static final float AIR = WasteRaysBase.AIR;

    /** NTM's rays' blocks ({@link WasteRaysBase#rays}) as NTM's set: the same blocks put in the same order */
    static HashSet<BlockPos> rays(int resolution, float size, double x, double y, double z, Random random, Resistance resistance) {
        return set(WasteRaysBase.rays(resolution, size, x, y, z, random, (bx, by, bz) -> resistance.at(new BlockPos(bx, by, bz))));
    }

    private static HashSet<BlockPos> set(LongArrayList keys) {
        HashSet<BlockPos> out = new HashSet<>();
        for (int i = 0, n = keys.size(); i < n; i++) out.add(BlockPos.of(keys.getLong(i)));
        return out;
    }
}
