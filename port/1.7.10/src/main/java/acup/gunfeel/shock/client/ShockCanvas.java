package acup.gunfeel.shock.client;

import acup.gunfeel.GuiShapes;
import acup.gunfeel.ShapeMesh;
import acup.gunfeel.host.render.GuiCanvas;

// Client: the canvas ShockArcs draws on (ShockHud.arcs). One mesh, made again for each frame. Shapes only.
final class ShockCanvas implements GuiCanvas {
    private final GuiShapes mesh = new GuiShapes();

    @Override
    public ShapeMesh mesh() {
        mesh.reset();
        return mesh;
    }

    @Override
    public void shapes(ShapeMesh m) {
        ((GuiShapes) m).submit();
    }

    @Override
    public void begin(float cx, float cy, float scale, boolean blur) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void end() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void icon(int choice, float x, float y, float scale) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void text(String s, float x, float y, int argb, float scale, int left) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int width(String s) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String tr(String key) {
        throw new UnsupportedOperationException();
    }
}
