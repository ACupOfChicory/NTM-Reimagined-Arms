package acup.gunfeel.ai;

/** A chunk's columns from its heightmaps (why: 26.2's {@code AiTerrain.read}); the cursor, the chunk and the heightmaps are the version's. */
public final class TerrainColumns {
    /** the deepest water counted, blocks */
    public static final int MAX_WATER = 32;
    public interface Staff {
        int height(Object map, int x, int z);
        void set(Object at, int x, int y, int z);
        void setY(Object at, int y);
        Object fluid(Object chunk, Object at);
        boolean empty(Object fluid);
        boolean water(Object fluid);
        boolean leaves(Object chunk, Object at);
    }
    private TerrainColumns() { }

    public static void read(int cx, int cz, int minY, Object chunk, Object noLeaves, Object all, Object bed,
            Object at, short[] ground, byte[] canopy, byte[] under, byte[] water, Staff staff) {
        int bx = cx << 4, bz = cz << 4;
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int i = z << 4 | x;
                // the first block over the top one that stops a mob or holds a fluid, leaves aside; and with leaves
                int over = staff.height(noLeaves, x, z), leaves = staff.height(all, x, z);
                int depth = 0;
                if (staff.height(bed, x, z) != over && over > minY) {
                    int top = over - 1;
                    staff.set(at, bx + x, top, bz + z);
                    Object fluid = staff.fluid(chunk, at);
                    if (!staff.empty(fluid) && staff.water(fluid)) {
                        depth = 1;
                        while (depth < MAX_WATER && top - depth >= minY) {
                            staff.setY(at, top - depth);
                            Object below = staff.fluid(chunk, at);
                            if (staff.empty(below) || !staff.water(below)) break;
                            depth++;
                        }
                    }
                }
                ground[i] = (short) (over - depth);
                water[i] = (byte) depth;
                canopy[i] = (byte) Math.max(0, Math.min(127, leaves - over));
                // the lowest leaves over the ground: a crown one looks under, or underwood in the way
                int u = 0;
                if (canopy[i] > 0) {
                    staff.set(at, bx + x, over, bz + z);
                    while (u < canopy[i] - 1 && !staff.leaves(chunk, at)) staff.setY(at, over + ++u);
                }
                under[i] = (byte) u;
            }
    }
}
