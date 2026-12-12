package acup.gunfeel.ai;

import acup.gunfeel.McApi;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The live world as {@link Voxel} bytes, for rays on the server thread: always the blocks as they are now, and far
 * past the cells the map keeps (a mob sees further than it plans). A chunk that is not loaded reads as a wall.
 */
public final class LiveVoxels extends LiveVoxelsBase implements LiveVoxelsBase.Staff {
    private final ServerLevel level;

    public LiveVoxels(ServerLevel level) {
        super(McApi.minY(level), McApi.maxY(level));
        this.level = level;
    }

    public Object chunk(int x, int z) { return level.getChunkSource().getChunkNow(x, z); }
    public Object section(Object chunk, int y) {
        LevelChunk c = (LevelChunk) chunk;
        return c.getSection(c.getSectionIndex(y));
    }
    public boolean hasOnlyAir(Object section) { return ((LevelChunkSection) section).hasOnlyAir(); }
    public int live(Object section, int x, int y, int z) {
        return BlockClasses.live(((LevelChunkSection) section).getBlockState(x, y, z));
    }
}
