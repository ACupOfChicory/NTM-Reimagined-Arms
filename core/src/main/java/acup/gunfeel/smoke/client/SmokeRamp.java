package acup.gunfeel.smoke.client;

/**
 * The picture a shader pack takes the slices' opacity and colour from: a row a colour, across it the opacity from none to
 * full. A pack's program for coloured quads may hand a quad the colour of one corner (BSL, Complementary: the smoke comes
 * out in steps a block wide); a picture is read at every pixel whatever the pack does. The numbers only: which row, where
 * in it, what is painted there; the version's adapter keeps the texture.
 */
public final class SmokeRamp {
    // as wide as an atlas: narrower ones packs take for a particle's own picture, and guess from its colours what it is
    // (Complementary then draws grey smoke at half its opacity)
    public static final int WIDTH = 2048;
    public static final int ROWS = 64;

    private final int[] colours = new int[ROWS];
    private int used, painted;

    /** Before a frame's rows are asked for: with every row taken, the colours of clouds long gone are let go. */
    public void frame() {
        if (used == ROWS) used = painted = 0;
    }

    /** The row of a colour (0xRRGGBB); with every row taken in one frame, the row of the colour nearest to it. */
    public int row(int rgb) {
        rgb &= 0xFFFFFF;
        int best = 0, off = Integer.MAX_VALUE;
        for (int i = 0; i < used && off > 0; i++) {
            int r = (colours[i] >> 16) - (rgb >> 16), g = (colours[i] >> 8 & 255) - (rgb >> 8 & 255), b = (colours[i] & 255) - (rgb & 255);
            int d = r * r + g * g + b * b;
            if (d < off) {
                off = d;
                best = i;
            }
        }
        if (off == 0 || used == ROWS) return best;
        colours[used] = rgb;
        return used++;
    }

    /** The first row not painted yet; rows from it to {@link #used()} are to be painted, then {@link #painted}. */
    public int unpainted() {
        return painted;
    }

    public int used() {
        return used;
    }

    public void painted() {
        painted = used;
    }

    /** The colour (ARGB) of a point of a row. */
    public int pixel(int x, int row) {
        return Math.round(x * 255F / (WIDTH - 1)) << 24 | colours[row];
    }

    /** Where across the picture an opacity (0..255) is: the middle of its texel, and even in between. */
    public static float u(int alpha) {
        return (alpha * (WIDTH - 1) / 255F + 0.5F) / WIDTH;
    }

    public static float v(int row) {
        return (row + 0.5F) / ROWS;
    }
}
