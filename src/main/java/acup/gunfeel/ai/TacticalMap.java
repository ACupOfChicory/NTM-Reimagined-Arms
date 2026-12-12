package acup.gunfeel.ai;

import acup.gunfeel.McApi;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * 26.2's tactical map of a level (TacticalMapBase in core): one a ServerLevel, the block hook (MixinAiBlockChange),
 * a section's blocks copied from the level's chunk, the changes made off the server thread queued till the next tick.
 */
public final class TacticalMap extends TacticalMapBase {
    private static final Map<ServerLevel, TacticalMap> MAPS = new WeakHashMap<>();
    /** any map at all: the block hook leaves at once without one */
    public static volatile boolean active;
    /** the stands' count of what the block hook costs (MixinAiBlockChange): the map's part and the terrain layers' */
    public static boolean costOn;
    public static long hookNanos, hookCalls;

    final ServerLevel level;
    private final ConcurrentLinkedQueue<BlockPos> offThread = new ConcurrentLinkedQueue<>();

    private TacticalMap(ServerLevel level) {
        super(McApi.minSectionY(level), McApi.maxSectionY(level));
        this.level = level;
    }

    public static synchronized TacticalMap of(ServerLevel level) {
        TacticalMap map = MAPS.get(level);
        if (map == null) {
            map = new TacticalMap(level);
            MAPS.put(level, map);
            active = true;
        }
        return map;
    }

    public static synchronized @Nullable TacticalMap peek(ServerLevel level) {
        return active ? MAPS.get(level) : null;
    }

    public static synchronized void forget(ServerLevel level) {
        MAPS.remove(level);
        active = !MAPS.isEmpty();
    }

    public static synchronized void forgetAll() {
        MAPS.clear();
        active = false;
        AiThreads.stop();
    }

    // ------------------------------------------------------------------ block changes

    /** LevelChunk.setBlockState, before the change: any thread */
    public static void blockChanging(ServerLevel level, BlockPos pos, BlockState state) {
        TacticalMap map = peek(level);
        if (map == null) return;
        if (!level.getServer().isSameThread()) {
            map.offThread.add(pos.immutable());
            return;
        }
        map.changed(pos.getX(), pos.getY(), pos.getZ(), BlockClasses.of(state), AiBlockKinds.of(state), false);
    }

    // ------------------------------------------------------------------ tick

    public static void tickLevel(ServerLevel level) {
        TacticalMap map = peek(level);
        if (map != null) map.tick();
    }

    @Override
    protected void drainOffThread() {
        for (BlockPos p; (p = offThread.poll()) != null; ) changed(p.getX(), p.getY(), p.getZ(), 0, 0, true);
    }

    @Override
    protected @Nullable SectionSnapshot copy(long key, int sx, int sy, int sz, int version) {
        if (!(level.getChunkSource().getChunkNow(sx, sz) instanceof LevelChunk chunk)) return null;
        long t0 = System.nanoTime();
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
        SectionSnapshot snap = TacticalSnapshots.copy(key, version, section, SNAPSHOTS);
        snapshots++;
        snapshotNanos += System.nanoTime() - t0;
        return snap;
    }

    private static final TacticalSnapshots.Section<BlockState> SNAPSHOTS = new TacticalSnapshots.Section<>() {
        public boolean hasOnlyAir(Object section) { return ((LevelChunkSection) section).hasOnlyAir(); }
        public void refresh() { AiBlockKinds.refresh(); }
        public BlockState state(Object section, int x, int y, int z) { return ((LevelChunkSection) section).getBlockState(x, y, z); }
        public byte voxel(BlockState state) { return BlockClasses.of(state); }
        public byte kind(BlockState state) { return AiBlockKinds.of(state); }
    };

}
