package acup.gunfeel.ai;

import acup.gunfeel.ai.TerrainMapContract.BlockPos;
import acup.gunfeel.ai.TerrainMapContract.ServerLevel;
import acup.gunfeel.ai.TerrainMapContract.LevelChunk;
import acup.gunfeel.ai.TerrainMapContract.BlockTags;
import acup.gunfeel.ai.TerrainMapContract.FluidTags;
import acup.gunfeel.ai.TerrainMapContract.FluidState;
import acup.gunfeel.ai.TerrainMapContract.Heightmap;

// Эталон c6ab042: исходный метод, окружение сокращено до его полей.
final class OldTerrainRead {
 final ServerLevel level;
 static final int MAX_WATER=32;
 OldTerrainRead(ServerLevel level) { this.level=level; }
    private static final java.util.EnumSet<Heightmap.Types> KINDS = java.util.EnumSet.of(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.OCEAN_FLOOR);

    boolean read(int cx, int cz, short[] ground, byte[] canopy, byte[] under, byte[] water) {
        if (!(level.getChunkSource().getChunkNow(cx, cz) instanceof LevelChunk chunk)) return false;
        for (Heightmap.Types kind : KINDS) if (!chunk.hasPrimedHeightmap(kind)) Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(kind));
        Heightmap noLeaves = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        Heightmap all = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
        Heightmap bed = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int bx = cx << 4, bz = cz << 4, minY = level.getMinY();
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int i = z << 4 | x;
                // the first block over the top one that stops a mob or holds a fluid, leaves aside; and with leaves
                int over = noLeaves.getFirstAvailable(x, z), leaves = all.getFirstAvailable(x, z);
                int depth = 0;
                if (bed.getFirstAvailable(x, z) != over && over > minY) {
                    int top = over - 1;
                    at.set(bx + x, top, bz + z);
                    FluidState fluid = chunk.getFluidState(at);
                    if (!fluid.isEmpty() && fluid.is(FluidTags.WATER)) {
                        depth = 1;
                        while (depth < MAX_WATER && top - depth >= minY) {
                            at.setY(top - depth);
                            FluidState below = chunk.getFluidState(at);
                            if (below.isEmpty() || !below.is(FluidTags.WATER)) break;
                            depth++;
                        }
                    }
                }
                ground[i] = (short) (over - depth);
                water[i] = (byte) depth;
                canopy[i] = (byte) Math.max(0, Math.min(127, leaves - over));
                // the lowest leaves over the ground: a crown one looks under, or underwood in the way
                int u = 0;
                if (canopy[i] > 0) {
                    at.set(bx + x, over, bz + z);
                    while (u < canopy[i] - 1 && !chunk.getBlockState(at).is(BlockTags.LEAVES)) at.setY(over + ++u);
                }
                under[i] = (byte) u;
            }
        return true;
    }
}
