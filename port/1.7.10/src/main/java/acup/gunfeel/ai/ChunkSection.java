package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.BlockStates;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * A 16-block section of a loaded chunk as the AI reads it (LiveVoxels, TacticalMap): its states by our number, an
 * upper door half over an open lower one read as {@link BlockClasses#UPPER_OPEN} (the lower half may be in the section
 * under it). Holds the chunk too, for that. Used over again by its one reader: server thread.
 */
final class ChunkSection {
    @Nullable Chunk chunk;
    @Nullable ExtendedBlockStorage storage;
    int sy;

    /** a loaded chunk, never one loaded for the asking; null when absent */
    static @Nullable Chunk loaded(WorldServer level, int cx, int cz) {
        return level.theChunkProviderServer.chunkExists(cx, cz) ? level.getChunkFromChunkCoords(cx, cz) : null;
    }

    ChunkSection at(Chunk chunk, int sy) {
        this.chunk = chunk;
        this.sy = sy;
        storage = sy < 0 || sy > 15 ? null : chunk.getBlockStorageArray()[sy];
        return this;
    }

    boolean onlyAir() {
        return storage == null || storage.isEmpty();
    }

    /** the state at x, y, z within the section (0..15) */
    int state(int x, int y, int z) {
        if (storage == null) return BlockStates.number(net.minecraft.init.Blocks.air, 0);
        Block b = storage.getBlockByExtId(x, y, z);
        int meta = storage.getExtBlockMetadata(x, y, z);
        if (b instanceof BlockDoor && (meta & 8) != 0) meta = BlockClasses.doorMeta(meta, lowerMeta(x, y, z));
        return BlockStates.number(b, meta);
    }

    private int lowerMeta(int x, int y, int z) {
        if (y > 0) return storage.getExtBlockMetadata(x, y - 1, z);
        int wy = (sy << 4) - 1;
        return wy < 0 ? 0 : chunk.getBlockMetadata(x, wy, z);
    }
}
