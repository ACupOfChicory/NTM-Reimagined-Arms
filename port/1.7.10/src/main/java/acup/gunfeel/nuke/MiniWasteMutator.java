package acup.gunfeel.nuke;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.VersatileConfig;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.interfaces.IBlockMutator;
import com.hbm.explosion.vanillant.standard.BlockProcessorNoDamage;

import acup.gunfeel.BlockIds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockStem;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;

/**
 * A small nuclear blast's wasteland, breaking nothing (26.2: MiniWasteMutator): what its rays reach dies as under a real
 * nuke (grass to dead earth, leaves to dead leaves, plants and mushrooms gone, uranium ore to schrabidium or scorched),
 * but no wood burns and no block is blown away. The table is NTM's without its burnt wood, doors blown out and coal to
 * diamond.
 * <p>
 * Use: {@link #apply(ExplosionVNT)} on the blast before {@code explode()}. The table and the edge are core's
 * (MiniWasteMutatorBase, in 26.2's names); here the blast's blocks and their names (BlockIds).
 */
public final class MiniWasteMutator extends MiniWasteMutatorBase implements IBlockMutator {

    /** sets the blast's block allocator and a processor that breaks nothing but lays this waste */
    public static ExplosionVNT apply(ExplosionVNT vnt) {
        return apply(vnt, Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /**
     * As {@link #apply(ExplosionVNT)}, the waste whole out to {@code inner} blocks from the blast (across the ground)
     * and dying away to none at {@code outer} in patches and tongues (a smooth noise over x z, not block by block)
     */
    public static ExplosionVNT apply(ExplosionVNT vnt, double inner, double outer) {
        // NTM's rays, cheaper (WasteRays: the same blocks)
        vnt.setBlockAllocator(new WasteRays(RESOLUTION));
        vnt.setBlockProcessor(new Processor().withBlockEffect(new MiniWasteMutator(inner, outer)));
        return vnt;
    }

    private final double inner, outer;
    // what a block with no chance in it (all but URANIUM's and TRINITITE's) turns into, worked out once a blast by its
    // number and metadata: empty, left as it is
    private final Map<Integer, Optional<Block>> sure = new HashMap<>();

    private MiniWasteMutator(double inner, double outer) {
        this.inner = inner;
        this.outer = outer;
    }

    @Override
    public void mutatePre(ExplosionVNT vnt, Block block, int meta, int x, int y, int z) {
        World level = vnt.world;
        if (level == null || level.isRemote) return;
        if (outer < Double.MAX_VALUE) {
            long seed = seed(vnt.posX, vnt.posZ);
            if (!laid(x + 0.5 - vnt.posX, z + 0.5 - vnt.posZ, inner, outer, seed)) return;
        }
        int state = Block.getIdFromBlock(block) << 4 | meta;
        Optional<Block> known = sure.get(state);
        if (known != null) {
            if (known.isPresent()) level.setBlock(x, y, z, known.get(), 0, 3);
            return;
        }
        String id = BlockIds.id(Block.blockRegistry.getNameForObject(block), meta);
        int in = oneIn(id, VersatileConfig.getSchrabOreChance());
        boolean chance = in > 0;
        int roll = chance ? level.rand.nextInt(in) : 1;
        Block b = target(waste(id, tag -> tagged(block, tag), roll));
        if (!chance) sure.put(state, Optional.ofNullable(b));
        if (b != null) level.setBlock(x, y, z, b, 0, 3);
    }

    // the block tags of core's table (1.7.10 has none)
    private static boolean tagged(Block b, String tag) {
        return switch (tag) {
            case "minecraft:leaves" -> b.getMaterial() == Material.leaves;
            // (1.7.10's tall flowers, tall grass and large fern are one block)
            case "minecraft:flowers" -> b instanceof BlockFlower || b instanceof BlockDoublePlant;
            case "minecraft:saplings" -> b instanceof BlockSapling;
            case "minecraft:bee_growables" -> b instanceof BlockCrops || b instanceof BlockStem;
            default -> throw new IllegalArgumentException(tag);
        };
    }

    // the block waste()'s answer names; null: left as it is
    private static @Nullable Block target(@Nullable String to) {
        if (to == null) return null;
        return switch (to) {
            case AIR -> Blocks.air;
            case "minecraft:terracotta" -> Blocks.hardened_clay;
            case "minecraft:coal_ore" -> Blocks.coal_ore;
            case "hbm:waste_earth" -> ModBlocks.waste_earth;
            case "hbm:waste_mycelium" -> ModBlocks.waste_mycelium;
            case "hbm:waste_leaves" -> ModBlocks.waste_leaves;
            case "hbm:waste_trinitite" -> ModBlocks.waste_trinitite;
            case "hbm:waste_trinitite_red" -> ModBlocks.waste_trinitite_red;
            case "hbm:ore_schrabidium" -> ModBlocks.ore_schrabidium;
            case "hbm:ore_uranium_scorched" -> ModBlocks.ore_uranium_scorched;
            case "hbm:ore_nether_schrabidium" -> ModBlocks.ore_nether_schrabidium;
            case "hbm:ore_nether_uranium_scorched" -> ModBlocks.ore_nether_uranium_scorched;
            case "hbm:ore_gneiss_schrabidium" -> ModBlocks.ore_gneiss_schrabidium;
            case "hbm:ore_gneiss_uranium_scorched" -> ModBlocks.ore_gneiss_uranium_scorched;
            default -> throw new IllegalArgumentException(to);
        };
    }

    @Override
    public void mutatePost(ExplosionVNT vnt, int x, int y, int z) {
    }

    /**
     * NTM's BlockProcessorNoDamage but for its second round over the blocks, which looks every one up again (the air
     * too, most of a blast's) to hand the air ones to mutatePost, which here does nothing
     */
    static final class Processor extends BlockProcessorNoDamage {
        @Override
        public void process(ExplosionVNT explosion, World world, double x, double y, double z, HashSet<ChunkPosition> affected) {
            for (ChunkPosition p : affected) {
                Block b = world.getBlock(p.chunkPosX, p.chunkPosY, p.chunkPosZ);
                if (b.getMaterial() == Material.air) continue;
                convert.mutatePre(explosion, b, world.getBlockMetadata(p.chunkPosX, p.chunkPosY, p.chunkPosZ), p.chunkPosX, p.chunkPosY, p.chunkPosZ);
            }
            affected.clear();
        }
    }
}
