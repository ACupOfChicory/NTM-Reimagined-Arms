package acup.gunfeel.water;

import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;

// The water's surface where effects sit on it, as the game draws it (RenderBlocks.getLiquidHeight's corners): what every
// particle and ring of the splashes asks. Falling water is no surface; a cell under a waterfall is a surface at its
// own height (without that, foam dropped to the bottom). The client's thread only, one call at a time: the cells core
// reads are the statics here.
public final class WaterSurface {
    private WaterSurface() {
    }

    // water for the effects: any liquid but lava
    public static boolean wet(World level, int x, int y, int z) {
        return wet(level.getBlock(x, y, z).getMaterial());
    }

    private static boolean wet(Material m) {
        return m.isLiquid() && m != Material.lava;
    }

    public static boolean falling(World level, int x, int y, int z) {
        return LevelFluids.falling(level.getBlock(x, y, z), level.getBlockMetadata(x, y, z));
    }

    // the height of the cell's liquid in it (26.2: FluidState.getHeight), 0 without one
    static float height(World level, int x, int y, int z) {
        Block b = level.getBlock(x, y, z);
        Material m = b.getMaterial();
        if (!m.isLiquid()) return 0F;
        if (level.getBlock(x, y + 1, z).getMaterial() == m) return 1F;
        return LevelFluids.ownHeight(level, b, level.getBlockMetadata(x, y, z), x, y, z);
    }

    // the top water cell of the column (bx, bz) near height y and its corners' world heights {NW, SW, SE, NE}; null:
    // no surface there (no water, falling water, or water on top of it) (core's WaterSurfaceBase.top)
    public static double @Nullable [] top(World level, int bx, int bz, double y, int below) {
        LevelCells cells = CELLS;
        World was = cells.level;
        cells.level = level;
        try {
            return WaterSurfaceBase.top(cells, bx, bz, y, below);
        } finally {
            cells.level = was;
        }
    }

    // the surface under (x, z) near height y, searched from floor(y)+1 down to floor(y)-3 (the demo's surfaceAt)
    public static WaterSurfaceBase.@Nullable Info at(World level, double x, double y, double z) {
        return at(level, x, y, z, true);
    }

    // depth = false: the particles' and rings' every-tick ask, without the walk down the column (depth is NaN then)
    public static WaterSurfaceBase.@Nullable Info at(World level, double x, double y, double z, boolean depth) {
        LevelCells cells = CELLS;
        World was = cells.level;
        cells.level = level;
        try {
            return WaterSurfaceBase.at(cells, x, y, z, depth);
        } finally {
            cells.level = was;
        }
    }

    // a ring's reach in cells around its own: as far as it grows and drifts, at most MAX_SPAN
    public static final int MAX_SPAN = WaterSurfaceBase.MAX_SPAN;

    // The cells of the surface connected to (cx, cz) within span cells (WaterSurfaceBase.connected). Returns how many.
    public static int connected(World level, int cx, int cz, double y, double[][] allow, int span) {
        COLUMNS.level = level;
        try {
            return WaterSurfaceBase.connected(COLUMNS, cx, cz, y, allow, span);
        } finally {
            COLUMNS.level = null;
        }
    }

    private static final Columns COLUMNS = new Columns();

    private static final class Columns implements WaterSurfaceBase.Top {
        @Nullable World level;

        @Override
        public double @Nullable [] top(int x, int z, double y, int below) {
            return WaterSurface.top(level, x, z, y, below);
        }
    }

    // The corner at (x, z) of the cells around it, 0..1 over their floor, as RenderBlocks.getLiquidHeight draws it: full
    // under the same liquid, else the mean of the cells' heights, a source's and a stream's counting ten times more
    // (a Forge fluid's cell by its filled share in place of the metadata's); NaN without one
    private static float corner(World level, int x, int y, int z, Material m) {
        int n = 0;
        float air = 0F;
        for (int i = 0; i < 4; i++) {
            int cx = x - (i & 1), cz = z - (i >> 1 & 1);
            if (level.getBlock(cx, y + 1, cz).getMaterial() == m) return 1F;
            Block b = level.getBlock(cx, y, cz);
            if (b.getMaterial() == m) {
                int meta = level.getBlockMetadata(cx, y, cz);
                boolean forge = b instanceof BlockFluidBase;
                float over = forge ? 1F - LevelFluids.ownHeight(level, b, meta, cx, y, cz) : BlockLiquid.getLiquidHeightPercent(meta);
                int weight = (forge ? over <= 1F / 9F + 1e-4F : meta >= 8 || meta == 0) ? 11 : 1;
                air += over * weight;
                n += weight;
            } else if (!b.getMaterial().isSolid()) {
                air++;
                n++;
            }
        }
        return n == 0 ? Float.NaN : 1F - air / n;
    }

    // What a cell's block and metadata say of its liquid, one object for each pair met: core keeps two at a time and the
    // effects ask some thousand cells a tick
    private static final class Cell {
        static final Cell NONE = new Cell(Material.air, false, false, 0F);

        final Material material;
        final boolean wet, falling;
        final float own;

        Cell(Material material, boolean wet, boolean falling, float own) {
            this.material = material;
            this.wet = wet;
            this.falling = falling;
            this.own = own;
        }
    }

    private static final Map<Block, Cell[]> MET = new IdentityHashMap<>();

    private static final LevelCells CELLS = new LevelCells();

    private static final class LevelCells implements WaterSurfaceBase.Cells<Cell> {
        @Nullable World level;
        private final Vec3 flow = Vec3.createVectorHelper(0, 0, 0);

        @Override
        public Cell fluid(int x, int y, int z) {
            Block b = level.getBlock(x, y, z);
            Material m = b.getMaterial();
            if (!m.isLiquid()) return Cell.NONE;
            int meta = level.getBlockMetadata(x, y, z);
            Cell[] of = MET.computeIfAbsent(b, k -> new Cell[16]);
            Cell c = of[meta & 15];
            if (c == null) of[meta & 15] = c = new Cell(m, WaterSurface.wet(m), LevelFluids.falling(b, meta), LevelFluids.ownHeight(level, b, meta, x, y, z));
            return c;
        }

        @Override
        public boolean wet(Cell c) {
            return c.wet;
        }

        @Override
        public boolean falling(Cell c) {
            return c.falling;
        }

        // still and flowing water are two blocks of one material
        @Override
        public boolean same(Cell a, Cell b) {
            return a.material == b.material;
        }

        @Override
        public float ownHeight(Cell c) {
            return c.own;
        }

        @Override
        public void flow(int x, int y, int z, Cell c, double[] out) {
            LevelFluids.flow(level, x, y, z, flow);
            out[0] = flow.xCoord;
            out[1] = flow.zCoord;
        }

        @Override
        public void corners(int x, int y, int z, Cell c, double[] out) {
            for (int i = 0; i < 4; i++) {
                float h = corner(level, i >= 2 ? x + 1 : x, y, i == 1 || i == 2 ? z + 1 : z, c.material);
                out[i] = Float.isNaN(h) ? c.own : h;
            }
        }
    }
}
