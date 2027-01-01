package acup.ntmarms.gl54;

import java.util.ArrayList;
import java.util.List;

// The little screen on the GL-54's left side: the distance the reflex sight shows, without the burst's shift
// (ReflexMarks.number), in the sight's font.
// Its figures are flat rectangles laid on the screen's face of the model, in the colour of one pixel of the gun's own texture,
// so they are lit as the gun is. Three figures have the size of the texture's pixels; a longer text is narrowed to fit.
public final class Gl54Screen {
    /** the part of the model the screen is on, and its face's side: to the gun's left */
    public static final String PART = "Body";
    // the face lies at x = 0.489; the figures are a hair before it
    public static final float X = 0.489F + 0.004F;
    // the model's units in a pixel of the texture there, along the gun and up it; the text reads from the muzzle to the stock
    static final float ACROSS = 0.0315F, UP = 0.0312F;
    // the texture's pixels the figures have: 11 from U, 5 rows from V (TEXTURE_W x TEXTURE_H)
    public static final int TEXTURE_W = 512, TEXTURE_H = 256, U = 200, V = 80, WIDTH = 11, HEIGHT = 5;
    // where that is on the model: the left edge and the top, as the face's corners put the texture on it
    static final float LEFT = -0.11F - (U - 199) * ACROSS, TOP = 1.485F - (V - 76) * UP;
    /** the pixel of the texture the figures take their colour from (the screen's amber) */
    public static final int INK_U = 319, INK_V = 253;

    /** a rectangle of a figure on the face: from z0 (nearer the muzzle) to z1, from the bottom to the top */
    public record Strip(float z0, float z1, float bottom, float top) {
    }

    private static String last = "";
    private static List<Strip> strips = List.of();

    private Gl54Screen() {
    }

    /** the text's figures, right aligned; made again only when the text changes */
    public static List<Strip> strips(String text) {
        if (text.equals(last)) return strips;
        int width = ReflexMath.textWidth(text);
        float column = ACROSS * Math.min(1F, (float) WIDTH / width), right = LEFT - WIDTH * ACROSS, left = right + width * column;
        List<Strip> out = new ArrayList<>();
        for (int[] r : rectangles(text))
            out.add(new Strip(left - r[0] * column, left - r[2] * column, TOP - r[3] * UP, TOP - r[1] * UP));
        last = text;
        return strips = List.copyOf(out);
    }

    // the lit pixels joined into rectangles {column, row, column after, row after}, none over another: along a row first, or
    // down a column where that is longer
    static List<int[]> rectangles(String text) {
        boolean[][] lit = new boolean[ReflexMath.GLYPH_H][ReflexMath.textWidth(text)];
        for (int[] p : ReflexMath.pixels(text)) lit[p[1]][p[0]] = true;
        List<int[]> out = new ArrayList<>();
        for (int row = 0; row < lit.length; row++) {
            for (int col = 0; col < lit[row].length; col++) {
                if (!lit[row][col]) continue;
                int across = col, down = row;
                while (across < lit[row].length && lit[row][across]) across++;
                while (down < lit.length && lit[down][col]) down++;
                boolean along = across - col >= down - row;
                int c1 = along ? across : col + 1, r1 = along ? row + 1 : down;
                for (int r = row; r < r1; r++) for (int c = col; c < c1; c++) lit[r][c] = false;
                out.add(new int[] {col, row, c1, r1});
            }
        }
        return out;
    }
}
