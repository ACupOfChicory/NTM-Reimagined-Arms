package acup.gunfeel.gas;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import acup.gunfeel.host.GasGround;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;

/**
 * Ground under the gas for long becomes a poisoned biome of its own (server key {@code gasPoison}, on by
 * default), for good, as NTM's nuclear crater: nothing grows there, the plants on it die and the grass and leaves turn a
 * sick yellow-brown. The biome is {@code ntmgunfeel:poisoned} (its colours in its json); it is put into the chunk as NTM
 * puts its crater ({@code BiomeUtil.paintCraterBiome}): the chunk's biomes refilled with it where it goes and sent to the
 * players again.
 *
 * <p>How long is long. A biome cell is 4 by 4 blocks across; the server adds up the gas on its floor, the density of
 * every floor cell under the gas times the ticks it lay there times the gas's weight ({@link GasSoil#weight}),
 * averaged over the 16 columns. The cell turns at {@link #THRESHOLD}. What is gathered halves every
 * {@link #HALF_LIFE} ticks (10 minutes), so a grenade now and then at one place never turns it. All four gases do it,
 * each as hard as it is on plants and soil (one magazine is 8 grenades fired a second apart; the sums in GasSoilTest):
 *
 * <ul>
 * <li>mustard, weight 2: a persistent agent, its liquid soaks the soil and stays there for weeks. One magazine turns it
 * (about 2650), one grenade gives a sixth;
 * <li>chlorine, 0.6: gone with its cloud, but it bleaches and kills leaves (the 2005 Graniteville spill bleached the
 * plants for about a kilometre). Two magazines (about 2750), one is 1380;
 * <li>acid, 0.7: the acid mist burns the leaves and sours the soil. Two magazines (about 2410), one is 1210;
 * <li>phosgene, 0.5: water breaks it down to carbon dioxide and a little hydrochloric acid, plants suffer it least.
 * Three magazines (about 2480), two are 1660.
 * </ul>
 *
 * Gases fired at one place add up. The sums are kept while the server runs (a restart forgets them, not the biome).
 * Ground poisoned already gathers nothing; a cave or a floor over or under it, past the biome's height, turns by itself,
 * and so does ground whose biome was put back (/fillbiome).
 */
public final class GasPoison extends GasPoisonBase {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("ntmgunfeel", "poisoned"));
    /** Blocks under and over the floor the biome goes. */
    public static final int BELOW = 4, ABOVE = 12;

    private GasPoison() {
    }

    /** Every server tick; the sums every {@link #EVERY} ({@link GasPoisonBase}). */
    public static void tick(ServerLevel level) {
        GasPoisonBase.tick(level);
    }

    public static void forget(Level level) {
        GasPoisonBase.forget(level);
    }

    /** The level's ground for {@link GasPoisonBase} (Wiring). */
    public static final class Reads implements GasGround {
        @Override public @Nullable SmokeClouds clouds(Object level) { return SmokeClouds.get((Level) level); }
        @Override public boolean dry(Object level, int x, int y, int z) { return ((Level) level).getFluidState(new BlockPos(x, y, z)).isEmpty(); }
        @Override public boolean paint(Object level, long cell, int floorY) { return GasPoison.paint((ServerLevel) level, cell, floorY); }
        @Override public boolean poisoned(Object level, long cell, int floorY) {
            return GasPoison.poisoned((Level) level, new BlockPos(QuartPos.toBlock((int) (cell >> 32)), floorY, QuartPos.toBlock((int) cell)));
        }
        // the gas clouds (GasStir's rule) or the smoke (SmokeHole's); neither lambda captures anything: one Predicate
        // each for all calls
        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) {
            return SmokeClouds.stir((ServerLevel) level, new SmokeClouds.Stir(0, blast, x0, y0, z0, x1, y1, z1, a, b),
                    gas ? GasKind::gas : k -> !GasKind.gas(k));
        }
        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) {
            return SmokeClouds.spawn((ServerLevel) level, new Vec3(x, y, z), new Vec3(dx, dy, dz), kind, scale);
        }
    }

    /**
     * A turned biome cell by its key ({@code GasSoil.key}): its x and z, the lowest and highest biome cells painted (in
     * biome cells), and its chunk's x and z. A biome cell (4 by 4, at a multiple of 4) never crosses a chunk's border,
     * so it is one chunk.
     */
    static long[] cell(long cell, int floorY) {
        int qx = (int) (cell >> 32), qz = (int) cell;
        return new long[] {qx, qz, QuartPos.fromBlock(floorY - BELOW), QuartPos.fromBlock(floorY + ABOVE), QuartPos.toBlock(qx) >> 4, QuartPos.toBlock(qz) >> 4};
    }

    // a biome cell that turned, as NTM paints its crater: the chunk's biomes refilled with the poisoned one around the
    // floor and sent again, its plants withered
    private static boolean paint(ServerLevel level, long cell, int floorY) {
        Holder<Biome> biome = level.registryAccess().lookupOrThrow(Registries.BIOME).get(BIOME).orElse(null);
        if (biome == null) return false;
        long[] q = cell(cell, floorY);
        int cx = (int) q[4], cz = (int) q[5];
        ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null) return false;
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            if (q[0] == x && q[1] == z && y >= q[2] && y <= q[3]) return biome;
            return chunk.getNoiseBiome(x, y, z);
        }, level.getChunkSource().randomState().sampler());
        //? if >=26 {
        chunk.markUnsaved();
        //?} else {
        /*chunk.setUnsaved(true);
        *///?}
        wither(level, (int) q[0], (int) q[1], QuartPos.toBlock((int) q[2]), QuartPos.toBlock((int) q[3]) + 3);
        level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
        return true;
    }

    // the plants of a biome cell that turned die: gone, now and then a dead bush in their place
    private static void wither(ServerLevel level, int qx, int qz, int y0, int y1) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int bx = QuartPos.toBlock(qx), bz = QuartPos.toBlock(qz);
        for (int y = y1; y >= y0; y--) for (int dz = 0; dz < 4; dz++) for (int dx = 0; dx < 4; dx++) {
            p.set(bx + dx, y, bz + dz);
            BlockState s = level.getBlockState(p);
            // not under water: kelp and sea grass are left, the water with them
            if (plant(s) && s.getFluidState().isEmpty()) die(level, p.immutable());
        }
    }

    // what dies on poisoned ground: the plants (VegetationBlock: flowers, grass, ferns, saplings, crops, mushrooms and fungi,
    // lily pads), sugar cane, cacti, vines, kelp and the like and bamboo; not the dead bush, the leaves or the trees' wood
    public static boolean plant(BlockState s) {
        Block b = s.getBlock();
        // 1.21.1: VegetationBlock is BushBlock, DryVegetationBlock the dead bush
        //? if >=26 {
        if (b instanceof net.minecraft.world.level.block.DryVegetationBlock) return false;
        return b instanceof net.minecraft.world.level.block.VegetationBlock || b instanceof net.minecraft.world.level.block.SugarCaneBlock
        //?} else {
        /*if (b instanceof net.minecraft.world.level.block.DeadBushBlock) return false;
        return b instanceof net.minecraft.world.level.block.BushBlock || b instanceof net.minecraft.world.level.block.SugarCaneBlock
        *///?}
                || b instanceof net.minecraft.world.level.block.CactusBlock || b instanceof net.minecraft.world.level.block.VineBlock
                || b instanceof net.minecraft.world.level.block.GrowingPlantBlock || b instanceof net.minecraft.world.level.block.BambooStalkBlock;
    }

    static void die(ServerLevel level, BlockPos pos) {
        BlockState bush = Blocks.DEAD_BUSH.defaultBlockState();
        boolean leave = Math.floorMod(pos.getX() * 31 + pos.getZ() * 17 + pos.getY(), 4) == 0;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (leave && bush.canSurvive(level, pos)) level.setBlock(pos, bush, Block.UPDATE_ALL);
    }

    /** Whether a block stands in the poisoned biome (its own biome cell, not the blended one the game draws). */
    public static boolean poisoned(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        return level.getChunkAt(pos).getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ())).is(BIOME);
    }

    /**
     * A random tick (MixinPoisonTick): whether it is taken away. A plant on poisoned ground dies instead of growing, and grass
     * does not spread from it.
     */
    public static boolean randomTick(BlockState s, ServerLevel level, BlockPos pos) {
        boolean plant = plant(s);
        //? if >=26 {
        if (!plant && !(s.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyBlock)) return false;
        //?} else {
        /*if (!plant && !(s.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyDirtBlock)) return false;
        *///?}
        if (!enabled() || !poisoned(level, pos)) return false;
        if (plant && s.getFluidState().isEmpty()) die(level, pos);
        return true;
    }

    /** What bone meal would make grow: a plant, grass, anything bonemealable. */
    public static boolean grows(BlockState s) {
        //? if >=26 {
        return plant(s) || s.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyBlock
        //?} else {
        /*return plant(s) || s.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyDirtBlock
        *///?}
                || s.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock;
    }

    // dev and tests: the sum of the biome cell a block is in, now
    public static float sumAt(Level level, int x, int z) {
        return GasPoisonBase.sumAt(level, x, z);
    }
}
