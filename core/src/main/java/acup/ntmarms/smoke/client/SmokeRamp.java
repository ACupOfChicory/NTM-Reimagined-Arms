package acup.ntmarms.smoke.client;

/**
 * The picture a shader pack takes the slices' opacity and colour from: across it the opacity from none to full, down it a
 * few rows a colour, from black to the lightest a corner may be ({@link SmokeSliceMesh#SHADE_MAX}). A pack's program for coloured quads may hand a quad the colour of one corner (BSL, Complementary: the smoke comes
 * out in steps a block wide); a picture is read at every pixel whatever the pack does. The numbers only: which row, where
 * in it, what is painted there; the version's adapter keeps the texture.
 */
public final class SmokeRamp {
    // as wide as an atlas: narrower ones packs take for a particle's own picture, and guess from its colours what it is
    // (Complementary then draws grey smoke at half its opacity)
    public static final int WIDTH = 2048;
    /** Rows a colour: between two of them the picture is read in between, so its shades have no steps. */
    public static final int SHADES = 8;
    public static final int COLOURS = 16;
    public static final int ROWS = COLOURS * SHADES;

    private final int[] colours = new int[COLOURS];
    private int used, painted;

    /** Before a frame's colours are asked for: with every one taken, those of clouds long gone are let go. */
    public void frame() {
        if (used == COLOURS) used = painted = 0;
    }

    /** The number of a colour (0xRRGGBB, unlit); with every one taken in one frame, that of the colour nearest to it. */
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
        if (off == 0 || used == COLOURS) return best;
        colours[used] = rgb;
        return used++;
    }

    /** The first colour not painted yet; those from it to {@link #used()} are to be painted, then {@link #painted}. */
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
        int rgb = colours[row / SHADES];
        float shade = SmokeSliceMesh.SHADE_MAX * (row % SHADES) / (SHADES - 1);
        int r = Math.min(255, Math.round((rgb >> 16 & 255) * shade)), g = Math.min(255, Math.round((rgb >> 8 & 255) * shade));
        return Math.round(x * 255F / (WIDTH - 1)) << 24 | r << 16 | g << 8 | Math.min(255, Math.round((rgb & 255) * shade));
    }

    /** Where across the picture an opacity (0..255) is: the middle of its texel, and even in between. */
    public static float u(int alpha) {
        return (alpha * (WIDTH - 1) / 255F + 0.5F) / WIDTH;
    }

    /** Where down the picture a colour is at a shade of it. */
    public static float v(int colour, float shade) {
        return (colour * SHADES + 0.5F + Math.clamp(shade / SmokeSliceMesh.SHADE_MAX, 0F, 1F) * (SHADES - 1)) / ROWS;
    }
}
