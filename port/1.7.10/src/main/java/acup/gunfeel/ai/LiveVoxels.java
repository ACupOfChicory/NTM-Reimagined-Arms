package acup.gunfeel.ai;

import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * The live world as {@link Voxel} bytes, for rays on the server thread: always the blocks as they are now, and far
 * past the cells the map keeps (a mob sees further than it plans). A chunk that is not loaded reads as a wall.
 */
public final class LiveVoxels extends LiveVoxelsBase implements LiveVoxelsBase.Staff {
    private final WorldServer level;
    private final ChunkSection section = new ChunkSection();

    public LiveVoxels(WorldServer level) {
        super(0, 255);
        this.level = level;
    }

    public Object chunk(int x, int z) { return ChunkSection.loaded(level, x, z); }
    public Object section(Object chunk, int y) { return section.at((Chunk) chunk, y >> 4); }
    public boolean hasOnlyAir(Object s) { return ((ChunkSection) s).onlyAir(); }
    public int live(Object s, int x, int y, int z) {
        return BlockClasses.live(((ChunkSection) s).state(x, y, z));
    }
}
