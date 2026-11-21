package acup.gunfeel.gl54;

import acup.gunfeel.host.render.ScreenCanvas;

// The magazine window's picture, glued from pieces of NTM's own dark crate GUI (gui_crate_tungsten.png, 176 x 168 on a 256
// sheet), so none of NTM's pixels are in this mod: 176 x 136, one row of 8 cells, centred, and a small "<" at the left,
// marking the magazine's mouth. The host draws the window's frame and labels; this is its background.
public final class MagScreenLayout {
    public static final int W = 176, H = 136, LIGHT = 0xFFE0E0E0, MOUTH = 0xFFA0A0A0, LABEL_X = 8, TITLE_Y = 6;
    // the "<" out of the mouth (x, y in the window)
    static final int[][] ARROW = {{10, 26}, {11, 25}, {11, 26}, {11, 27}, {12, 24}, {12, 26}, {12, 28}, {13, 26}, {14, 26}};
    // the pieces: (source x, y, w, h) -> (x, y) in the window
    static final int[][] PIECES = {{0, 0, 176, 17, 0, 0}, {7, 17, 144, 18, 16, 17}, {0, 71, 176, 97, 0, 39}};
    // the rows under the title stretched from one row of the sheet: window y 17..38 from sheet row 71
    static final int ROW_V = 71, ROW_FROM = 17, ROW_TO = 38;

    private MagScreenLayout() {
    }

    // crate: the host's texture token; (left, top): the window's corner on the screen
    public static void draw(ScreenCanvas c, Object crate, int left, int top) {
        blit(c, crate, left, top, PIECES[0]);
        for (int y = ROW_FROM; y <= ROW_TO; y++) c.blit(crate, left, top + y, 0F, ROW_V, W, 1, 256, 256, -1);
        blit(c, crate, left, top, PIECES[1]);
        blit(c, crate, left, top, PIECES[2]);
        for (int[] p : ARROW) c.fill(left + p[0], top + p[1], left + p[0] + 1, top + p[1] + 1, MOUTH);
    }

    private static void blit(ScreenCanvas c, Object crate, int left, int top, int[] p) {
        c.blit(crate, left + p[4], top + p[5], p[0], p[1], p[2], p[3], 256, 256, -1);
    }
}
