package acup.gunfeel.ai;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ServerThread;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.IFluidBlock;

/**
 * The lie of the land of one level for the mob AI, far past the cells of the tactical map: heights, water, the crowns
 * of trees, hills and hollows, how far one sees ({@link TerrainTile}, {@link TerrainDerived}). 26.2 reads them off the
 * game's heightmaps; 1.7.10 keeps none of the kinds needed, so a chunk's columns are gone down once each on the server
 * thread, from its highest filled section, by LevelWorld.height's rules (the three maps of 26.2 in one pass); the rest
 * is worked out on the AI's background threads. Kept round the AI's mobs ({@link #want}); {@link TerrainCore} has the
 * book-keeping.
 *
 * <p>The layers say what the sky sees: under a roof or in a cave they give the roof and the hill, not the floor.
 * There the cells and the rooms speak (TacticalMap, AiRooms).
 */
public final class AiTerrain implements Skyline.Tiles {
    /** the server thread's time for copying chunks, per tick */
    static final long BUDGET_NANOS = 150_000L;
    /** the deepest water counted, blocks */
    static final int MAX_WATER = TerrainColumns.MAX_WATER;
    /** no tile there, or no derived layers yet */
    public static final int NONE = Integer.MIN_VALUE;

    /** off only for the stands' "before": -Dntmgunfeel.aiTerrainOff=true */
    static final boolean ON = !Boolean.getBoolean("ntmgunfeel.aiTerrainOff");

    private static final Map<WorldServer, AiTerrain> LEVELS = new WeakHashMap<>();
    /** any level's layers at all: the block hook leaves at once without */
    public static volatile boolean active;

    private final WorldServer level;
    private final TerrainCore core;
    private final ConcurrentLinkedQueue<long[]> offThread = new ConcurrentLinkedQueue<>();

    private AiTerrain(WorldServer level) {
        this.level = level;
        this.core = new TerrainCore(this::read, AiThreads::submit);
    }

    public static synchronized AiTerrain of(WorldServer level) {
        AiTerrain t = LEVELS.get(level);
        if (t == null) {
            t = new AiTerrain(level);
            LEVELS.put(level, t);
            active = true;
        }
        return t;
    }

    public static synchronized @Nullable AiTerrain peek(WorldServer level) {
        return active ? LEVELS.get(level) : null;
    }

    public static synchronized void forget(WorldServer level) {
        LEVELS.remove(level);
        active = !LEVELS.isEmpty();
    }

    public static synchronized void forgetAll() {
        LEVELS.clear();
        active = false;
    }

    // ------------------------------------------------------------------ the game's side (server thread)

    /** keep the layers round a place for a while: an AI mob there, someone watching /armsai debug terrain */
    public void want(int x, int z) {
        core.want(x, z);
    }

    /** a block of the level changes (Chunk's two setters): any thread */
    public static void blockChanging(WorldServer level, int x, int y, int z) {
        AiTerrain t = peek(level);
        if (t == null) return;
        if (!ServerThread.is()) t.offThread.add(new long[] {x, y, z});
        else t.core.changed(x, y, z);
    }

    public static void chunk(WorldServer level, int cx, int cz, boolean loaded) {
        AiTerrain t = peek(level);
        if (t != null) t.core.chunk(cx, cz, loaded);
    }

    public static void tickLevel(WorldServer level) {
        ServerThread.here();
        AiTerrain t = peek(level);
        if (t == null) return;
        for (long[] p; (p = t.offThread.poll()) != null; ) t.core.changed((int) p[0], (int) p[1], (int) p[2]);
        t.core.tick(BUDGET_NANOS);
    }

    /**
     * A chunk's columns: one pass down each, from the top of its highest filled section, for 26.2's three maps (the
     * first free height over the top block that stops a mob or holds a fluid, without leaves and with them, and over
     * the top one that stops a mob: the sea bed). A loaded chunk only: never loads one.
     */
    private boolean read(int cx, int cz, short[] ground, byte[] canopy, byte[] under, byte[] water) {
        if (!level.getChunkProvider().chunkExists(cx, cz)) return false;
        Chunk chunk = level.getChunkFromChunkCoords(cx, cz);
        Maps m = new Maps(chunk);
        TerrainColumns.read(cx, cz, 0, chunk, m.noLeaves, m.all, m.bed, new int[3], ground, canopy, under, water, COLUMNS);
        return true;
    }

    /** the three heights of each of a chunk's 256 columns, 0 for none (26.2's heightmaps; index z * 16 + x) */
    static final class Maps {
        final int[] noLeaves = new int[256], all = new int[256], bed = new int[256];

        Maps(Chunk c) {
            int top = Math.min(255, c.getTopFilledSegment() + 15);
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    int i = z << 4 | x, left = 3;
                    for (int y = top; y >= 0 && left > 0; y--) {
                        Block b = c.getBlock(x, y, z);
                        Material mat = b.getMaterial();
                        if (mat == Material.air) continue;
                        boolean stops = mat.blocksMovement(), counts = stops || liquid(b), leaves = b instanceof BlockLeavesBase || mat == Material.leaves;
                        if (counts && all[i] == 0) { all[i] = y + 1; left--; }
                        if (counts && !leaves && noLeaves[i] == 0) { noLeaves[i] = y + 1; left--; }
                        if (stops && bed[i] == 0) { bed[i] = y + 1; left--; }
                    }
                }
        }

        // LevelWorld.height's (BlockStates.liquid)
        private static boolean liquid(Block b) {
            return b instanceof BlockLiquid || b instanceof IFluidBlock || b.getMaterial().isLiquid();
        }
    }

    private static final TerrainColumns.Staff COLUMNS = new TerrainColumns.Staff() {
        public int height(Object map, int x, int z) { return ((int[]) map)[z << 4 | x]; }
        public void set(Object at, int x, int y, int z) { int[] a = (int[]) at; a[0] = x; a[1] = y; a[2] = z; }
        public void setY(Object at, int y) { ((int[]) at)[1] = y; }
        public Object fluid(Object chunk, Object at) {
            int[] a = (int[]) at;
            return ((Chunk) chunk).getBlock(a[0] & 15, a[1], a[2] & 15).getMaterial();
        }
        public boolean empty(Object fluid) { return !((Material) fluid).isLiquid(); }
        public boolean water(Object fluid) { return fluid == Material.water; }
        public boolean leaves(Object chunk, Object at) {
            int[] a = (int[]) at;
            Block b = ((Chunk) chunk).getBlock(a[0] & 15, a[1], a[2] & 15);
            return b instanceof BlockLeavesBase || b.getMaterial() == Material.leaves;
        }
    };

    // ------------------------------------------------------------------ reading (any thread)

    @Override
    public @Nullable TerrainTile tile(int x, int z) {
        return core.tileAt(x, z);
    }

    public @Nullable TerrainDerived derived(int x, int z) {
        return core.derivedAt(x, z);
    }

    /** the block a mob's feet are in standing on the ground of the column (on the bed, under water), or {@link #NONE} */
    public int ground(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? NONE : t.ground(x, z);
    }

    /** blocks of water over the bed of the column; 0 where nothing is kept */
    public int water(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? 0 : t.water(x, z);
    }

    /** how high the leaves reach over the column's ground; 0: open sky, or nothing kept */
    public int canopy(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? 0 : t.canopy(x, z);
    }

    /** blocks of air between the column's ground and the lowest leaves over it; 0 with none, or nothing kept */
    public int under(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? 0 : t.under(x, z);
    }

    /**
     * the part of the columns round there (a coarse cell) with leaves in the way of a look standing: underwood, low
     * crowns (not those one sees under), 0..1
     */
    public float brushed(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? 0F : t.brushed(x, z);
    }

    /** the part of the columns round there (a coarse cell) under the crowns of trees, 0..1 */
    public float crowned(int x, int z) {
        TerrainTile t = core.tileAt(x, z);
        return t == null ? 0F : t.crowned(x, z);
    }

    /** how far one sees from there standing, the mean of all ways, blocks; or {@link #NONE} */
    public int open(int x, int z) {
        TerrainDerived d = core.derivedAt(x, z);
        return d == null ? NONE : d.open(x, z);
    }

    /** how far one sees from there towards a place, blocks; or {@link #NONE} */
    public int openTowards(int x, int z, double toX, double toZ) {
        TerrainDerived d = core.derivedAt(x, z);
        return d == null ? NONE : d.open(x, z, TerrainDerived.dir(x + 0.5, z + 0.5, toX, toZ));
    }

    /** blocks the place stands over (under: negative) the land within {@link TerrainDerived#FAR} blocks; or {@link #NONE} */
    public int height(int x, int z) {
        TerrainDerived d = core.derivedAt(x, z);
        return d == null ? NONE : d.far(x, z);
    }

    /** nothing changed is waiting to be copied or worked out */
    public boolean settled() {
        return offThread.isEmpty() && core.settled();
    }

    TerrainCore core() {
        return core;
    }

    public String info() {
        return core.info();
    }
}
