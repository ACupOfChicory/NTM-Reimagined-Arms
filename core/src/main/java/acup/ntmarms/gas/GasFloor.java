package acup.ntmarms.gas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import acup.ntmarms.PosLong;

/**
 * The mustard left on the floor of a level: a contamination G for each floor cell (the air cell above it, by block
 * position as a long), which dries away in {@link GasRules#MUSTARD_FLOOR_DRY_SECONDS}. Not saved: a world loaded again
 * has a clean floor. At most {@link GasRules#MUSTARD_FLOOR_CELLS} cells; a cloud over more than that marks no more.
 * Common code, no game classes.
 */
public final class GasFloor {
    private final Map<Long, Float> cells = new HashMap<>();
    // boxes()' answer until a cell comes or goes
    private List<int[]> boxes = List.of();
    private boolean moved;
    private final int limit;

    public GasFloor() {
        this(GasRules.MUSTARD_FLOOR_CELLS);
    }

    public GasFloor(int limit) {
        this.limit = limit;
    }

    /** Marks a cell as contaminated to at least {@code g}; false if the table is full and the cell is a new one. */
    public boolean mark(long cell, float g) {
        Float old = cells.get(cell);
        if (old == null) {
            if (cells.size() >= limit) return false;
            cells.put(cell, g);
            moved = true;
        } else if (old < g) cells.put(cell, g);
        return true;
    }

    /**
     * A block's key in the table: the game's packing of a block position into a long (26.2: BlockPos.asLong, 26 bits
     * of x at 38, 26 of z at 12, 12 of y at 0; GasServerReads26Test holds it against BlockPos).
     */
    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) | ((long) z & 0x3FFFFFFL) << 12;
    }

    public float at(long cell) {
        Float g = cells.get(cell);
        return g == null ? 0F : g;
    }

    // feet at least this far up a block's cell stand on it as on a full one: farmland and a path are 15/16 high, soul
    // sand and mud 14/16. (Half a block is no floor of a cell: the mustard on a slab lies in the slab's own)
    private static final double NEARLY_FULL = 0.8;

    /**
     * What is under feet at the height {@code y}, in {@code cell}. The blocks a little lower than full hold the gas as
     * full ones do, so the mustard lies in the cell over them, while the feet on them are in theirs.
     */
    public float under(long cell, double y) {
        float g = at(cell);
        return g > 0F || y - Math.floor(y) < NEARLY_FULL ? g : at(above(cell));
    }

    /** The key of the cell over a cell. */
    static long above(long cell) {
        return key(PosLong.blockX(cell), PosLong.blockY(cell) + 1, PosLong.blockZ(cell));
    }

    public int size() {
        return cells.size();
    }

    /**
     * Where to look for the ones on the floor: the blocks round its cells {x0, y0, z0, x1, y1, z1}, the last ones in,
     * one box for each 16 by 16 by 16 of the world that has any (floors lie far apart, and the game finds its entities
     * by those).
     */
    List<int[]> boxes() {
        if (!moved) return boxes;
        moved = false;
        Map<Long, int[]> bySection = new HashMap<>();
        for (long cell : cells.keySet()) {
            int x = PosLong.blockX(cell), y = PosLong.blockY(cell), z = PosLong.blockZ(cell);
            int[] b = bySection.computeIfAbsent(PosLong.section(x >> 4, y >> 4, z >> 4), k -> new int[] {x, y, z, x, y, z});
            b[0] = Math.min(b[0], x);
            b[1] = Math.min(b[1], y);
            b[2] = Math.min(b[2], z);
            b[3] = Math.max(b[3], x);
            b[4] = Math.max(b[4], y);
            b[5] = Math.max(b[5], z);
        }
        return boxes = new ArrayList<>(bySection.values());
    }

    /** Dries the floor for that many ticks. */
    public void dry(int ticks) {
        float by = GasRules.MUSTARD_FLOOR_G / (GasRules.MUSTARD_FLOOR_DRY_SECONDS * 20F) * ticks;
        for (Iterator<Map.Entry<Long, Float>> it = cells.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Float> e = it.next();
            float g = e.getValue() - by;
            if (g > 0.0005F) {
                e.setValue(g);
                continue;
            }
            it.remove();
            moved = true;
        }
    }
}
