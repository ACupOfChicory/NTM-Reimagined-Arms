package acup.gunfeel;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.Tessellator;

// Client: the shapes of ShapeMesh for the GUI (RadialMenu, ShockArcs), drawn at once with a colour per corner under the
// GL matrix as it is (26.2: an element of the GUI's render state). Between GuiDraw.begin and end.
public final class GuiShapes extends ShapeMesh {
    public void submit() {
        if (n == 0) return;
        GuiDraw.flat();
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int i = 0; i < n; i++) {
            GuiDraw.color(t, col[i]);
            t.addVertex(xy[i * 2], xy[i * 2 + 1], 0);
        }
        t.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
    }
}
