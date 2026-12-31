package acup.ntmarms;

/**
 * Which of a model's parts the graphics card may keep on 1.7.10, and what it keeps: the corners as the game's Tessellator
 * holds them, less what a part never sets (the colour and the light come from the draw).
 */
public final class KeptCorners {
    /** GL's names of the two shapes a part is made of */
    public static final int TRIANGLES = 4, QUADS = 7;
    /** ints a corner: read from the Tessellator (place 3, texture 2, colour, normal, light) and kept (place 3, texture 2, normal) */
    public static final int RAW = 8, KEPT = 6;
    /** where a kept corner's texture point and normal begin, and its length, in bytes */
    public static final int TEXTURE = 12, NORMAL = 20, STRIDE = KEPT * 4;

    private KeptCorners() {
    }

    /** whole triangles or quads, coloured and lit by the draw alone */
    public static boolean fits(int mode, int corners, boolean colour, boolean light) {
        return !colour && !light && corners > 0 && (mode == TRIANGLES ? corners % 3 == 0 : mode == QUADS && corners % 4 == 0);
    }

    /** KEPT ints a corner from the first {@code corners} of the Tessellator's */
    public static int[] of(int[] raw, int corners) {
        int[] out = new int[corners * KEPT];
        for (int c = 0, from = 0, to = 0; c < corners; c++, from += RAW, to += KEPT) {
            System.arraycopy(raw, from, out, to, 5);
            out[to + 5] = raw[from + 6];
        }
        return out;
    }
}
