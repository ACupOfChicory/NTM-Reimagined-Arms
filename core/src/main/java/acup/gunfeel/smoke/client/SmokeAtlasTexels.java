package acup.gunfeel.smoke.client;

import java.nio.ByteBuffer;

import acup.gunfeel.smoke.SmokeGrid;

/**
 * The texels of the smoke's atlas, the numbers only: a cloud's layers (y) side by side in a row of tiles, one texel a
 * cell, a cloud a row ("slot"); each tile has a border texel of open, empty air, so a bilinear filter never reads the
 * next tile. The version's adapter makes the texture, looks the light up and sends the rows (26.2: {@code SmokeAtlas},
 * Blaze3D having no 3D textures).
 *
 * <p>A texel: R the density a tick ago and G now (the shader blends them by the partial tick, so the spreading is smooth
 * at 20 Hz), both times "open" and scaled by 1/{@link #SCALE}; B how lit the cell is; A 255 open, 0 closed. The shader
 * divides the filtered density by the filtered openness: a sample next to a wall takes only the open cells' smoke, so
 * there is no clear strip along a wall and no film through one.
 */
public final class SmokeAtlasTexels {
    public static final int TILE_W = SmokeGrid.SX + 2, TILE_H = SmokeGrid.SZ + 2;
    public static final int WIDTH = TILE_W * SmokeGrid.SY;
    /** Densities up to this go in a byte. */
    public static final float SCALE = 1.25F;

    private SmokeAtlasTexels() {
    }

    /**
     * The atlas in bricks of BRICK cells a side (x and z five of them, y three), for the march to pass by empty ones
     * without reading the atlas: a brick is marked when a cell within one cell of it (what a sample in it is filtered
     * from) has smoke, a tick ago or now, in the texels sent. The bits {@code bx + 5 * (bz + 5 * by)}, BITS of them in
     * each of the four ints; the shader (smoke_march.fsh) reads them as a vec4 of whole numbers.
     */
    public static final int BRICK = 5, BRICKS_X = 5, BRICKS_Y = 3, BRICKS_Z = 5, BITS = 24;

    /** Which cells of a slot have smoke in the texels sent: tile rows {@code lo} to {@code hi} of {@code sent}, as {@link #fill} wrote them. */
    public static void sent(ByteBuffer sent, int lo, int hi, boolean[] smoke) {
        for (int ty = Math.max(1, lo); ty <= Math.min(SmokeGrid.SZ, hi); ty++) {
            int z = ty - 1;
            for (int y = 0; y < SmokeGrid.SY; y++) for (int x = 0; x < SmokeGrid.SX; x++) {
                int at = (ty * WIDTH + y * TILE_W + x + 1) * 4;
                smoke[SmokeGrid.index(x, y, z)] = sent.get(at) != 0 || sent.get(at + 1) != 0;
            }
        }
    }

    /** The marked bricks (see {@link #BRICK}) of a slot whose cells with smoke are {@code smoke}, into {@code out} (4 long). */
    public static int[] bricks(boolean[] smoke, int[] out) {
        java.util.Arrays.fill(out, 0);
        for (int y = 0; y < SmokeGrid.SY; y++) for (int z = 0; z < SmokeGrid.SZ; z++) for (int x = 0; x < SmokeGrid.SX; x++) {
            if (!smoke[SmokeGrid.index(x, y, z)]) continue;
            // the bricks b with b * BRICK - 1 <= cell <= b * BRICK + BRICK
            for (int by = near(y, BRICKS_Y), byEnd = far(y, BRICKS_Y); by <= byEnd; by++)
                for (int bz = near(z, BRICKS_Z), bzEnd = far(z, BRICKS_Z); bz <= bzEnd; bz++)
                    for (int bx = near(x, BRICKS_X), bxEnd = far(x, BRICKS_X); bx <= bxEnd; bx++) {
                        int bit = bx + BRICKS_X * (bz + BRICKS_Z * by);
                        out[bit / BITS] |= 1 << (bit % BITS);
                    }
        }
        return out;
    }

    private static int near(int cell, int bricks) {
        return Math.min(bricks - 1, Math.max(0, Math.floorDiv(cell - 1, BRICK)));
    }

    private static int far(int cell, int bricks) {
        return Math.min(bricks - 1, Math.max(0, Math.floorDiv(cell + 1, BRICK)));
    }

    /** A cell's bytes dx, dz cells back (the box went dx, dz on); the cells that came in get {@code empty}. */
    public static void move(byte[] a, int dx, int dz, byte empty) {
        byte[] was = a.clone();
        for (int y = 0; y < SmokeGrid.SY; y++) for (int z = 0; z < SmokeGrid.SZ; z++) for (int x = 0; x < SmokeGrid.SX; x++) {
            int fx = x + dx, fz = z + dz;
            a[SmokeGrid.index(x, y, z)] = SmokeGrid.inside(fx, y, fz) ? was[SmokeGrid.index(fx, y, fz)] : empty;
        }
    }

    /**
     * A slot's tile rows {@code lo} to {@code hi} into {@code out} (cleared first; texel bytes at their place in the
     * slot): {@code now}, the densities last sent, becomes "a tick ago" and takes the grid's; {@code light} by cell.
     */
    public static void fill(SmokeGrid g, byte[] now, byte[] light, boolean first, int lo, int hi, ByteBuffer out) {
        out.clear();
        for (int ty = lo; ty <= hi; ty++) {
            int z = ty - 1;
            for (int y = 0; y < SmokeGrid.SY; y++) {
                for (int tx = 0; tx < TILE_W; tx++) {
                    int x = tx - 1, at = (ty * WIDTH + y * TILE_W + tx) * 4;
                    if (x < 0 || z < 0 || x >= SmokeGrid.SX || z >= SmokeGrid.SZ) {
                        out.put(at, (byte) 0).put(at + 1, (byte) 0).put(at + 2, (byte) 255).put(at + 3, (byte) 255);
                        continue;
                    }
                    int i = SmokeGrid.index(x, y, z);
                    boolean closed = g.closedAt(i);
                    int v = closed ? 0 : Math.min(255, Math.round(g.density(i) / SCALE * 255F));
                    byte before = first ? (byte) v : now[i];
                    now[i] = (byte) v;
                    out.put(at, closed ? 0 : before).put(at + 1, (byte) v).put(at + 2, light[i]).put(at + 3, closed ? 0 : (byte) 255);
                }
            }
        }
    }
}
