package acup.gunfeel.ai;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.BlockStates;
import acup.gunfeel.ServerThread;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

/**
 * 26.2's tactical map of a level (TacticalMapBase in core): one a WorldServer, the block hook (MixinAiBlockChange),
 * a section's blocks copied from the level's chunk, the changes made off the server thread queued till the next tick.
 * A door's lower half changing changes how its upper half is read (BlockClasses.UPPER_OPEN): the cell over it is
 * marked too.
 */
public final class TacticalMap extends TacticalMapBase {
    private static final Map<WorldServer, TacticalMap> MAPS = new WeakHashMap<>();
    /** any map at all: the block hook leaves at once without one */
    public static volatile boolean active;
    /** the stands' count of what the block hook costs (MixinAiBlockChange): the map's part and the terrain layers' */
    public static boolean costOn;
    public static long hookNanos, hookCalls;

    final WorldServer level;
    private final ConcurrentLinkedQueue<long[]> offThread = new ConcurrentLinkedQueue<>();
    private final ChunkSection section = new ChunkSection();

    private TacticalMap(WorldServer level) {
        super(0, 15);
        this.level = level;
    }

    public static synchronized TacticalMap of(WorldServer level) {
        TacticalMap map = MAPS.get(level);
        if (map == null) {
            map = new TacticalMap(level);
            MAPS.put(level, map);
            active = true;
        }
        return map;
    }

    public static synchronized @Nullable TacticalMap peek(WorldServer level) {
        return active ? MAPS.get(level) : null;
    }

    public static synchronized void forget(WorldServer level) {
        MAPS.remove(level);
        active = !MAPS.isEmpty();
    }

    public static synchronized void forgetAll() {
        MAPS.clear();
        active = false;
        AiThreads.stop();
    }

    // ------------------------------------------------------------------ block changes

    /**
     * Chunk's two setters, before the change: the block and meta it gets there (an upper door half as it is, not read
     * against its lower one: its cell is read again from the chunk). Any thread.
     */
    public static void blockChanging(WorldServer level, int x, int y, int z, Block block, int meta) {
        TacticalMap map = peek(level);
        if (map == null) return;
        if (!ServerThread.is()) {
            map.offThread.add(new long[] {x, y, z});
            if (block instanceof BlockDoor) map.offThread.add(new long[] {x, y + 1, z});
            return;
        }
        if (block instanceof BlockDoor) {
            // either half: the upper one's reading hangs on the lower one's OPEN, read again from the chunk
            map.changed(x, y, z, 0, 0, true);
            map.changed(x, y + 1, z, 0, 0, true);
            return;
        }
        int state = BlockStates.number(block, meta);
        map.changed(x, y, z, BlockClasses.of(state), AiBlockKinds.of(state), false);
    }

    // ------------------------------------------------------------------ tick

    public static void tickLevel(WorldServer level) {
        ServerThread.here();
        TacticalMap map = peek(level);
        if (map != null) map.tick();
    }

    @Override
    protected void drainOffThread() {
        for (long[] p; (p = offThread.poll()) != null; ) changed((int) p[0], (int) p[1], (int) p[2], 0, 0, true);
    }

    @Override
    protected @Nullable SectionSnapshot copy(long key, int sx, int sy, int sz, int version) {
        Chunk chunk = ChunkSection.loaded(level, sx, sz);
        if (chunk == null) return null;
        long t0 = System.nanoTime();
        SectionSnapshot snap = TacticalSnapshots.copy(key, version, section.at(chunk, sy), SNAPSHOTS);
        snapshots++;
        snapshotNanos += System.nanoTime() - t0;
        return snap;
    }

    // states by reference: one State object a state (BlockStates.state)
    private static final TacticalSnapshots.Section<BlockStates.State> SNAPSHOTS = new TacticalSnapshots.Section<BlockStates.State>() {
        public boolean hasOnlyAir(Object s) { return ((ChunkSection) s).onlyAir(); }
        public void refresh() { AiBlockKinds.refresh(); }
        public BlockStates.State state(Object s, int x, int y, int z) { return BlockStates.state(((ChunkSection) s).state(x, y, z)); }
        public byte voxel(BlockStates.State state) { return BlockClasses.of(BlockStates.number(state.block(), state.meta())); }
        public byte kind(BlockStates.State state) { return AiBlockKinds.of(BlockStates.number(state.block(), state.meta())); }
    };
}
