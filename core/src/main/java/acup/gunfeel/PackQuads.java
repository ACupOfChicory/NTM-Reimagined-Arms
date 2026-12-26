package acup.gunfeel;

/**
 * Coloured quads for a shader pack that has to be given them textured (26.2: {@code PackRibbons}): opacity and colour come
 * from a picture with every colour in it, two texels each, clear and full; the card's own even reading between the two
 * gives any opacity. A quad whose corners differ in colour is cut into pieces of one colour each, so fine that the steps do
 * not show; the opacity runs evenly through all of them. The numbers only; the version's adapter keeps the picture.
 */
public final class PackQuads {
    // 5, 6 and 5 bits of red, green and blue
    public static final int WIDTH = 2048, HEIGHT = 64;
    private static final int ACROSS = WIDTH / 2;
    // the most a piece's colour may be off the next one's (of 255), and the most pieces along a side
    private static final int STEP = 12, MOST = 16;

    public interface Out {
        void vertex(float x, float y, float z, float u, float v);
    }

    private final float[] at = new float[12];
    private final int[] argb = new int[4];
    private int corners;

    /** The colour (ARGB) of a point of the picture. */
    public static int pixel(int x, int y) {
        int i = y * ACROSS + x / 2;
        int r = i >> 11, g = i >> 5 & 63, b = i & 31;
        return (x & 1) * 255 << 24 | Math.round(r * 255F / 31) << 16 | Math.round(g * 255F / 63) << 8 | Math.round(b * 255F / 31);
    }

    // which of the picture's colours is the nearest
    private static int index(float r, float g, float b) {
        return Math.round(r * 31 / 255) << 11 | Math.round(g * 63 / 255) << 5 | Math.round(b * 31 / 255);
    }

    /**
     * A premultiplied colour (light: its opacity less than its brightness adds to what is behind) as the nearest one of plain
     * blending: at least as opaque as it is bright, since these quads have no other.
     */
    public static int straight(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, a = Math.max(argb >>> 24, Math.max(r, Math.max(g, b)));
        if (a == 0) return 0;
        return a << 24 | (r * 255 + a / 2) / a << 16 | (g * 255 + a / 2) / a << 8 | (b * 255 + a / 2) / a;
    }

    /** One corner more; with the fourth the quad goes out. */
    public void corner(float x, float y, float z, int colour, Out out) {
        at[corners * 3] = x;
        at[corners * 3 + 1] = y;
        at[corners * 3 + 2] = z;
        argb[corners++] = colour;
        if (corners < 4) return;
        corners = 0;
        // nothing at a corner has no colour either: another's, or the quad would darken towards it
        int some = argb[0] != 0 ? argb[0] : argb[1] != 0 ? argb[1] : argb[2] != 0 ? argb[2] : argb[3];
        for (int i = 0; i < 4; i++) if (argb[i] == 0) argb[i] = some & 0xFFFFFF;
        int n = pieces(0, 1, 3, 2), m = pieces(1, 2, 0, 3);
        for (int i = 0; i < n; i++)
            for (int j = 0; j < m; j++) {
                float s = (i + 0.5F) / n, t = (j + 0.5F) / m;
                int colourOf = index(channel(16, s, t), channel(8, s, t), channel(0, s, t));
                put(out, (float) i / n, (float) j / m, colourOf);
                put(out, (float) (i + 1) / n, (float) j / m, colourOf);
                put(out, (float) (i + 1) / n, (float) (j + 1) / m, colourOf);
                put(out, (float) i / n, (float) (j + 1) / m, colourOf);
            }
    }

    // along the sides a-b and c-d
    private int pieces(int a, int b, int c, int d) {
        int off = Math.max(off(argb[a], argb[b]), off(argb[c], argb[d]));
        return Math.clamp((off + STEP - 1) / STEP, 1, MOST);
    }

    private static int off(int a, int b) {
        int most = 0;
        for (int shift = 0; shift < 24; shift += 8) most = Math.max(most, Math.abs((a >> shift & 255) - (b >> shift & 255)));
        return most;
    }

    // evenly between the corners: s from 0 to 1, t from 1 to 2
    private static float mix(float a, float b, float c, float d, float s, float t) {
        return (a + (b - a) * s) * (1 - t) + (d + (c - d) * s) * t;
    }

    private float channel(int shift, float s, float t) {
        return mix(argb[0] >>> shift & 255, argb[1] >>> shift & 255, argb[2] >>> shift & 255, argb[3] >>> shift & 255, s, t);
    }

    private void put(Out out, float s, float t, int colourOf) {
        float u = (colourOf % ACROSS * 2 + 0.5F + channel(24, s, t) / 255F) / WIDTH, v = (colourOf / ACROSS + 0.5F) / HEIGHT;
        out.vertex(mix(at[0], at[3], at[6], at[9], s, t), mix(at[1], at[4], at[7], at[10], s, t), mix(at[2], at[5], at[8], at[11], s, t), u, v);
    }
}
