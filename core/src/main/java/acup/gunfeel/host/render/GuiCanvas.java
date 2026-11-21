package acup.gunfeel.host.render;

import acup.gunfeel.ShapeMesh;

// GUI drawing for the radial menu, supplied by the host version.
public interface GuiCanvas {
    // A fresh mesh under the current transform; 26.2: new GuiShapes(g).
    ShapeMesh mesh();

    // Submit a mesh; 26.2: GuiShapes.submit(g).
    void shapes(ShapeMesh mesh);

    // Start a centred, scaled layer; 26.2: nextStratum, optional blur, pose push/translate/scale.
    void begin(float cx, float cy, float scale, boolean blur);

    // Restore the GUI transform; 26.2: pose.popMatrix().
    void end();

    // Draw unless the stack is null/empty; 26.2: ammoStack() once, then g.item under its own pose.
    void icon(int choice, float x, float y, float scale);

    // Unscaled text at its left edge; 26.2: g.text with shadow under its own pose.
    default void text(String s, float x, float y, int argb) {
        text(s, x, y, argb, 1, 0);
    }

    // Translate to x/y, then scale; left is the text's local, unscaled offset.
    // 26.2: g.text with shadow under its own pose.
    void text(String s, float x, float y, int argb, float scale, int left);

    // Fill a rectangle; 26.2: g.fill.
    void fill(int x0, int y0, int x1, int y1, int argb);

    // Text width in unscaled GUI pixels; 26.2: font.width.
    int width(String s);

    // Translate a language key; 26.2: I18n.get.
    String tr(String key);
}
