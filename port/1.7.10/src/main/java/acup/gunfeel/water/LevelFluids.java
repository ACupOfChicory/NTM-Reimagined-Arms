package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vec3d;
import acup.gunfeel.water.LiquidEvents.Liquid;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;

/**
 * 1.7.10's liquids for core's LiquidPath: the liquid is a block and its metadata, its height 26.2's: 8 - metadata
 * ninths, 1 under the same liquid, a falling stream (metadata 8 and over) full; a Forge fluid's by its filled share. No
 * waterlogged blocks here.
 */
public final class LevelFluids implements LiquidPath.Fluids {
    private final World level;

    private LevelFluids(World level) {
        this.level = level;
    }

    public static LiquidPath.Fluids of(World level) {
        return new LevelFluids(level);
    }

    @Override
    public LiquidPath.@Nullable Cell at(int x, int y, int z) {
        Block b = level.getBlock(x, y, z);
        Material m = b.getMaterial();
        if (!m.isLiquid()) return null;
        Liquid liquid = m == Material.water ? Liquid.WATER : m == Material.lava ? Liquid.LAVA : Liquid.OTHER;
        int meta = level.getBlockMetadata(x, y, z);
        float height = level.getBlock(x, y + 1, z).getMaterial() == m ? 1F : ownHeight(level, b, meta, x, y, z);
        return new LiquidPath.Cell(liquid, height, falling(b, meta));
    }

    @Override
    public Vec3d flow(int x, int y, int z) {
        Vec3 v = Vec3.createVectorHelper(0, 0, 0);
        flow(level, x, y, z, v);
        return new Vec3d(v.xCoord, v.yCoord, v.zCoord);
    }

    /** the liquid's height in its cell whatever is over it (26.2: FluidState.getOwnHeight) */
    static float ownHeight(World level, Block b, int meta, int x, int y, int z) {
        if (b instanceof BlockFluidBase f) return Math.min(1F, Math.abs(f.getFilledPercentage(level, x, y, z)));
        return ownHeight(meta);
    }

    static float ownHeight(int meta) {
        return (8 - (meta >= 8 ? 0 : meta)) / 9F;
    }

    /** a falling stream (26.2: FlowingFluid.FALLING) */
    static boolean falling(Block b, int meta) {
        return b instanceof BlockLiquid && meta >= 8;
    }

    /** the cell's flow into {@code out} (26.2: FluidState.getFlow), 0 where nothing flows */
    static void flow(World level, int x, int y, int z, Vec3 out) {
        out.xCoord = out.yCoord = out.zCoord = 0;
        Block b = level.getBlock(x, y, z);
        if (!b.getMaterial().isLiquid()) return;
        try {
            b.velocityToAddToEntity(level, x, y, z, null, out);
        } catch (RuntimeException e) {
            // a mod's liquid that wants the entity: taken as still
            out.xCoord = out.yCoord = out.zCoord = 0;
        }
    }
}
