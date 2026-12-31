package acup.ntmarms.water;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

// The water's surface where effects sit on it, as the game draws it (FluidRenderer's corner heights): what every
// particle and ring of the splashes asks. Falling water is no surface; a cell under a waterfall is a surface at its
// own height (without that, foam dropped to the bottom).
public final class WaterSurface {
    private WaterSurface() {
    }

    // water for the effects: any liquid but lava
    public static boolean wet(FluidState fs) {
        return !fs.isEmpty() && !fs.is(FluidTags.LAVA);
    }

    public static boolean falling(FluidState fs) {
        return !fs.isSource() && fs.hasProperty(FlowingFluid.FALLING) && fs.getValue(FlowingFluid.FALLING);
    }

    // a point in such water: under its cell's liquid height. Nothing is kept meanwhile: asked from any thread (Flywheel's)
    public static boolean wetAt(BlockGetter level, double x, double y, double z) {
        BlockPos at = BlockPos.containing(x, y, z);
        FluidState fs = level.getFluidState(at);
        return wet(fs) && y < at.getY() + fs.getHeight(level, at);
    }

    public static boolean wet(BlockGetter level, int x, int y, int z) {
        return wet(level.getFluidState(new BlockPos(x, y, z)));
    }

    // the top water cell of the column (bx, bz) near height y and its corners' world heights {NW, SW, SE, NE}; null:
    // no surface there (no water, falling water, or water on top of it) (core's WaterSurfaceBase.top)
    public static @Nullable double[] top(BlockGetter level, int bx, int bz, double y, int below) {
        LevelCells cells = CELLS;
        BlockGetter was = cells.level;
        cells.level = level;
        try {
            return WaterSurfaceBase.top(cells, bx, bz, y, below);
        } finally {
            cells.level = was;
        }
    }

    // the surface under (x, z) near height y, searched from floor(y)+1 down to floor(y)-3 (the demo's surfaceAt)
    public static WaterSurfaceBase.@Nullable Info at(BlockGetter level, double x, double y, double z) {
        return at(level, x, y, z, true);
    }

    // depth = false: the particles' and rings' every-tick ask, without the walk down the column (depth is NaN then)
    public static WaterSurfaceBase.@Nullable Info at(BlockGetter level, double x, double y, double z, boolean depth) {
        LevelCells cells = CELLS;
        BlockGetter was = cells.level;
        cells.level = level;
        try {
            return WaterSurfaceBase.at(cells, x, y, z, depth);
        } finally {
            cells.level = was;
        }
    }

    // the surface height at (x, z) on a cell's corners {NW, SW, SE, NE}
    public static double height(double[] c, double u, double v) {
        return acup.ntmarms.WaterRingGeometry.height(c, u, v);
    }

    // FluidRenderer's corner heights of a cell, {NW, SW, SE, NE}, 0..1 above the cell's floor (core's
    // WaterSurfaceBase.corners over the cells' heights here, the liquid the cell's)
    private static void corners(BlockGetter level, int x, int y, int z, FluidState fs, double[] out) {
        LevelHeights h = HEIGHTS;
        BlockGetter was = h.level;
        Fluid wasType = h.type;
        h.level = level;
        h.type = fs.getType();
        try {
            WaterSurfaceBase.corners(h, x, y, z, out);
        } finally {
            h.level = was;
            h.type = wasType;
        }
    }

    // 26.2's cell heights for the corners: the same liquid above, its own height, solid or not (FluidRenderer's)
    static final class LevelHeights implements WaterSurfaceBase.Heights {
        @Nullable BlockGetter level;
        @Nullable Fluid type;

        @Override
        public float height(int x, int y, int z) {
            BlockPos pos = SIDE_POS.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            FluidState fs = state.getFluidState();
            if (type.isSame(fs.getType()))
                return type.isSame(level.getFluidState(ABOVE_POS.setWithOffset(pos, Direction.UP)).getType()) ? 1F : fs.getOwnHeight();
            return !state.isSolid() ? 0F : -1F;
        }
    }

    // one for every call, its level and liquid set for the call (the client's main thread, one call at a time)
    static final LevelHeights HEIGHTS = new LevelHeights();

    // Scratch cells, one per role, so a read nested in another never moves the outer one's cell: the cell core reads
    // (CELLS.fluid), the cell the corners' heights read (each side and diagonal in turn), its cell above, the flow's
    // cell. Like QUEUE and COLUMNS, shared statics: the surface is asked on the client's main thread only,
    // one call at a time (WaterEvents and the blast packet's enqueueWork keep it there).
    private static final BlockPos.MutableBlockPos SIDE_POS = new BlockPos.MutableBlockPos(),
            ABOVE_POS = new BlockPos.MutableBlockPos(), AT_POS = new BlockPos.MutableBlockPos(), CELL_POS = new BlockPos.MutableBlockPos();

    // a ring's reach in cells around its own: as far as it grows and drifts, at most MAX_SPAN
    public static final int MAX_SPAN = WaterSurfaceBase.MAX_SPAN;

    // The cells of the surface connected to (cx, cz) within span cells: neighbours whose shared corners agree within
    // 0.12 (WaterSurfaceBase.connected). allow[(dz+span)*side + dx+span] = that cell's corners (null: not connected).
    // Returns how many.
    public static int connected(BlockGetter level, int cx, int cz, double y, double[][] allow, int span) {
        Columns columns = COLUMNS;
        columns.level = level;
        try {
            return WaterSurfaceBase.connected(columns, cx, cz, y, allow, span);
        } finally {
            columns.level = null;
        }
    }

    // One Top for every call, no lambda capturing the level per call: like WaterSurfaceBase's queue, the surface is
    // asked on the client's render thread only, one call at a time.
    private static final Columns COLUMNS = new Columns();

    private static final class Columns implements WaterSurfaceBase.Top {
        @Nullable BlockGetter level;

        @Override
        public double @Nullable [] top(int x, int z, double y, int below) {
            return WaterSurface.top(level, x, z, y, below);
        }
    }

    // 26.2's liquids for core's surface: a cell's liquid is its FluidState, read once (getFluidState); what core asks
    // of it reads only the state, but the flow (FluidState.getFlow) and the corners (FluidRenderer's mean), which read
    // round the cell as the game does. One for every call, its level set for the call and put back after it.
    private static final LevelCells CELLS = new LevelCells();

    private static final class LevelCells implements WaterSurfaceBase.Cells<FluidState> {
        @Nullable BlockGetter level;

        // 26.2: BlockGetter.getFluidState
        @Override public FluidState fluid(int x, int y, int z) {
            return level.getFluidState(CELL_POS.set(x, y, z));
        }

        // 26.2: not empty, not tagged lava
        @Override public boolean wet(FluidState s) {
            return WaterSurface.wet(s);
        }

        // 26.2: not a source, FlowingFluid.FALLING
        @Override public boolean falling(FluidState s) {
            return WaterSurface.falling(s);
        }

        // 26.2: Fluid.isSame of their types
        @Override public boolean same(FluidState a, FluidState b) {
            return a.getType().isSame(b.getType());
        }

        // 26.2: FluidState.getOwnHeight
        @Override public float ownHeight(FluidState s) {
            return s.getOwnHeight();
        }

        // 26.2: FluidState.getFlow
        @Override public void flow(int x, int y, int z, FluidState s, double[] out) {
            Vec3 flow = s.getFlow(level, AT_POS.set(x, y, z));
            out[0] = flow.x;
            out[1] = flow.z;
        }

        // 26.2: FluidRenderer's corner heights (corners, average, height above)
        @Override public void corners(int x, int y, int z, FluidState s, double[] out) {
            WaterSurface.corners(level, x, y, z, s, out);
        }
    }
}
