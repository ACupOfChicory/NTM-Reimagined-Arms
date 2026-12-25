package acup.gunfeel.nuke;

import java.util.HashSet;
import java.util.Set;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.ExplosionBlockSelector;
import com.hbm.explosion.vanillant.standard.AttenuatedRayBlockSelector;

import acup.gunfeel.NtmBlast;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;

/**
 * NTM's blast rays for the mini nuke's wasteland pass ({@link MiniWasteMutator}): NTM's {@link AttenuatedRayBlockSelector}
 * worked out cheaper ({@link WasteRaysBase}), the world asked and the set made here. The rays end at the edge of the
 * pass's waste and leave the chunks that are not loaded alone ({@link WasteRaysBase#waste}). A blast with an exploder
 * (whose rules may hang on the power left) goes to NTM's own, on 1.21.1 one beside a build of Sable's too.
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
    //? if >=26 {
    public Set<BlockPos> select(ComposableExplosion explosion, ServerLevel world, double x, double y, double z, float size) {
        if (NtmBlast.source(explosion) != null) return new AttenuatedRayBlockSelector(resolution).select(explosion, world, x, y, z, size);
    //?} else {
    /*public HashSet<BlockPos> allocate(ComposableExplosion explosion, Level world, double x, double y, double z, float size) {
        if (NtmBlast.source(explosion) != null || NukeRays.besideBuilt(world, x, y, z, size)) return new AttenuatedRayBlockSelector(resolution).allocate(explosion, world, x, y, z, size);
    *///?}
        ChunkSource chunks = world.getChunkSource();
        // (getChunkNow: a chunk that is still being made is not waited for either)
        return set(WasteRaysBase.waste(resolution, size, x, y, z, outer, () -> world.getRandom().nextFloat(), (cx, cz) -> chunks.getChunkNow(cx, cz) != null,
                (bx, by, bz) -> resistance(explosion, world, new BlockPos(bx, by, bz))));
    }

    /** the stand's -Dntmgunfeel.standNtmRays=true: NTM's own rays everywhere (what they cost before) */
    public static final boolean STAND_NTM = Boolean.getBoolean("ntmgunfeel.standNtmRays");

    // the block's resistance to the blast (a liquid in it counts), AIR: air
    static float resistance(ComposableExplosion explosion, Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return WasteRaysBase.AIR;
        //? if >=26 {
        return explosion.resistance(world, pos, state);
        //?} else {
        /*return explosion.blockResistance(world, pos, state);
        *///?}
    }

    static HashSet<BlockPos> set(LongArrayList keys) {
        HashSet<BlockPos> out = new HashSet<>();
        for (int i = 0, n = keys.size(); i < n; i++) out.add(BlockPos.of(keys.getLong(i)));
        return out;
    }
}
