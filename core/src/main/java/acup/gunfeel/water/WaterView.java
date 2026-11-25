package acup.gunfeel.water;

/**
 * Client: the water of a level as the water's effects ask for it (WaterBit), what {@link acup.gunfeel.host.WorldView} does
 * not give: the liquid in a cell and the surface over a point (26.2: WaterSurface over the level's fluid states), and
 * whether a block stops a moving thing (the game's blocksMotion, which no table of block facts holds). Cells in block
 * coordinates; any liquid but lava is water here.
 */
public interface WaterView {
    /** a surface over a point: its height, the flow along it, still water */
    interface Surface extends acup.gunfeel.WaterRingGeometry.Surface {
        boolean still();
    }

    /** a surface with the depth of the water column under it, surface to bottom (the effects' ask at an event) */
    interface Column extends Surface {
        double depth();
    }

    /** the cell's liquid is water (any but lava) */
    boolean wet(int x, int y, int z);

    /** the cell's water falls (a stream) */
    boolean falling(int x, int y, int z);

    /** the height of the cell's liquid in it, 0 to 1 (a float, as the game's: the cell's y plus it is a float sum) */
    float fluidHeight(int x, int y, int z);

    /**
     * the block in the cell stops a moving thing (the game's blocksMotion). A block's, not the water's: here for its one
     * user; it moves to BlockFacts / BlockTable with a second one
     */
    boolean blocksMotion(int x, int y, int z);

    /** the surface under (x, z) near height y, searched from floor(y) + 1 down; null: none (the every-tick ask, no depth) */
    Surface surface(double x, double y, double z);

    /** whether a surface is in the column (bx, bz) from floor(y) + 1 down to floor(y) - 1 - below */
    boolean top(int bx, int bz, double y, int below);

    /** the surface over a point as {@link #surface}, with its column's depth; null: none */
    Column column(double x, double y, double z);

    /** the block in the cell gives crumbs when a bullet hits it: not air, not a liquid's block */
    boolean crumbles(int x, int y, int z);
}
