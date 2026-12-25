package acup.gunfeel.nuke;

import java.util.Map;

import com.hbm.config.VersatileConfig;
import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.ExplosionBlockTransform;
import com.hbm.explosion.vanillant.standard.BlockProcessorNoDamage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A small nuclear blast's wasteland, breaking nothing: what its rays reach dies as under a real nuke (grass to dead
 * earth, leaves to dead leaves, plants and mushrooms gone, uranium ore to schrabidium or scorched), but no wood burns
 * and no block is blown away (owner 2026-11-17). The table is NTM's (ExplosionNukeGeneric.wasteDest,
 * RadiationWorldHandler.decayBlock, the fallout table) without its burnt wood, doors blown out and coal to diamond.
 * <p>
 * Use: {@link #apply(ComposableExplosion)} on the blast before {@code explode()}. The table and the edge are core's
 * (MiniWasteMutatorBase); here the blast's blocks.
 */
public final class MiniWasteMutator extends MiniWasteMutatorBase implements ExplosionBlockTransform {

    /** sets the blast's block allocator and a processor that breaks nothing but lays this waste */
    public static ComposableExplosion apply(ComposableExplosion vnt) {
        return apply(vnt, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /**
     * As {@link #apply(ComposableExplosion)}, the waste whole out to {@code inner} blocks from the blast (across the ground)
     * and dying away to none at {@code outer} in patches and tongues (a smooth noise over x z, not block by block)
     */
    public static ComposableExplosion apply(ComposableExplosion vnt, double inner, double outer) {
        // NTM's rays, cheaper (WasteRays: the same blocks out to the edge); the stand's -Dntmgunfeel.standNtmRays=true:
        // NTM's own
        vnt.setBlockAllocator(STAND_NTM ? new com.hbm.explosion.vanillant.standard.AttenuatedRayBlockSelector(RESOLUTION) : new WasteRays(RESOLUTION, outer));
        vnt.setBlockProcessor((STAND_NTM ? new BlockProcessorNoDamage() : new Processor()).withBlockEffect(new MiniWasteMutator(inner, outer)));
        return vnt;
    }

    private final double inner, outer;
    // what a block with no chance in it (all but URANIUM's and TRINITITE's) turns into, worked out once a blast (its
    // id and tags looked up once, not for each of its blocks): empty, left as it is
    private final java.util.IdentityHashMap<Block, java.util.Optional<Block>> sure = new java.util.IdentityHashMap<>();
    // the stand's -Dntmgunfeel.standNtmRays=true: NTM's rays and no blocks remembered (what the pass cost before)
    static final boolean STAND_NTM = WasteRays.STAND_NTM;
    private static final Map<String, TagKey<Block>> TAG_KEYS = new java.util.concurrent.ConcurrentHashMap<>();

    private MiniWasteMutator(double inner, double outer) {
        this.inner = inner;
        this.outer = outer;
    }

    @Override
    public void mutatePre(ComposableExplosion vnt, BlockState state, BlockPos pos) {
        Level level = vnt.world;
        if (level == null || level.isClientSide()) return;
        if (outer < Double.MAX_VALUE) {
            long seed = seed(vnt.posX, vnt.posZ);
            if (!laid(pos.getX() + 0.5 - vnt.posX, pos.getZ() + 0.5 - vnt.posZ, inner, outer, seed)) return;
        }
        java.util.Optional<Block> known = STAND_NTM ? null : sure.get(state.getBlock());
        if (known != null) {
            if (known.isPresent()) level.setBlock(pos, known.get().defaultBlockState(), 3);
            return;
        }
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        int in = oneIn(id, URANIUM.containsKey(id) ? VersatileConfig.getSchrabOreChance() : 0);
        boolean chance = in > 0;
        int roll = chance ? level.getRandom().nextInt(in) : 1;
        Block b = target(waste(id, tag -> state.is(TAG_KEYS.computeIfAbsent(tag, t -> TagKey.create(Registries.BLOCK, Identifier.parse(t)))), roll));
        if (!chance) sure.put(state.getBlock(), java.util.Optional.ofNullable(b));
        if (b != null) level.setBlock(pos, b.defaultBlockState(), 3);
    }

    // the block waste()'s answer names; null: left as it is (none, or a block this NTM has not)
    private static Block target(String to) {
        if (to == null) return null;
        Block b = to.equals(AIR) ? Blocks.AIR : acup.gunfeel.McApi.value(BuiltInRegistries.BLOCK, Identifier.parse(to));
        return b == Blocks.AIR && !to.equals(AIR) ? null : b;
    }

    @Override
    public void mutatePost(ComposableExplosion vnt, BlockPos pos) {
    }

    /**
     * NTM's BlockProcessorNoDamage but for its second round over the blocks, which looks every one up again (the air
     * too, most of a blast's) to hand the air ones to mutatePost, which here does nothing
     */
    static final class Processor extends BlockProcessorNoDamage {
        @Override
        public void process(ComposableExplosion explosion, Level world, double x, double y, double z, java.util.HashSet<BlockPos> affected) {
            if (!(convert instanceof MiniWasteMutator)) {
                super.process(explosion, world, x, y, z, affected);
                return;
            }
            for (BlockPos pos : affected) {
                BlockState state = world.getBlockState(pos);
                if (!state.isAir()) convert.mutatePre(explosion, state, pos);
            }
            affected.clear();
        }
    }
}
