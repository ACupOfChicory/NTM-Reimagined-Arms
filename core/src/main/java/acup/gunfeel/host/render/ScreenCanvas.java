package acup.gunfeel.host.render;

// GUI drawing for a container screen's own layer (the GL-54's magazine window and the ammo press's remembered layouts),
// supplied by the host version: the radial menu's canvas plus textures, items and a tooltip. A stack or a tooltip is the
// host's token (26.2: an ItemStack, a List<Component>) that the core passes back without reading it.
public interface ScreenCanvas extends GuiCanvas {
    // A w x h region of a texture of texW x texH at (x, y), from (u, v); argb tints it, -1 not at all.
    // 26.2: g.blit(GUI_TEXTURED, texture, x, y, u, v, w, h, texW, texH, argb).
    void blit(Object texture, int x, int y, float u, float v, int w, int h, int texW, int texH, int argb);

    // An item at (x, y); 26.2: g.item(stack, x, y).
    void item(Object stack, int x, int y);

    // The stack's decorations with `text` for its count, in a layer moved to (x, y) and scaled; 26.2: pose push, translate,
    // scale, g.itemDecorations(font, stack, 0, 0, text), pop.
    void count(Object stack, float x, float y, float scale, String text);

    // A tooltip at the mouse for the next frame; 26.2: g.setComponentTooltipForNextFrame(font, lines, mx, my).
    void tooltip(Object lines, int mx, int my);
}
