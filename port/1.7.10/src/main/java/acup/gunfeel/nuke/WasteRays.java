package acup.gunfeel.nuke;

import java.util.HashSet;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.interfaces.IBlockAllocator;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;

import acup.gunfeel.PosLong;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;

/**
 * NTM's blast rays for the mini nuke's wasteland pass ({@link MiniWasteMutator}): NTM's {@link BlockAllocatorStandard}
 * worked out cheaper ({@link WasteRaysBase}: its blocks the same and in the same order), the world asked and the set made
 * here. A blast with an exploder (whose rules may hang on the power left) goes to NTM's own.
 */
public final class WasteRays implements IBlockAllocator {
    private final int resolution;

    public WasteRays(int resolution) {
        this.resolution = resolution;
    }

    @Override
    public HashSet<ChunkPosition> allocate(ExplosionVNT explosion, World world, double x, double y, double z, float size) {
        if (explosion.exploder != null) return new BlockAllocatorStandard(resolution).allocate(explosion, world, x, y, z, size);
        return inWorld(world, x, y, z, size, resolution);
    }

    /** NTM's rays in {@code world}, as its allocator would give them (no exploder) */
    public static HashSet<ChunkPosition> inWorld(World world, double x, double y, double z, float size, int resolution) {
        var keys = WasteRaysBase.rays(resolution, size, x, y, z, world.rand::nextFloat, (bx, by, bz) -> {
            Block b = world.getBlock(bx, by, bz);
            return b.getMaterial() == Material.air ? WasteRaysBase.AIR : b.getExplosionResistance(null, world, bx, by, bz, x, y, z);
        });
        HashSet<ChunkPosition> out = new HashSet<>();
        for (int i = 0, n = keys.size(); i < n; i++) {
            long key = keys.getLong(i);
            out.add(new ChunkPosition(PosLong.blockX(key), PosLong.blockY(key), PosLong.blockZ(key)));
        }
        return out;
    }
}
