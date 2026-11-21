package acup.gunfeel;

import org.joml.Matrix3x2f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.mixin.mc.GuiGraphicsAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

// Client: the shapes of ShapeMesh for the GUI (RadialMenu, ShockArcs), drawn by the GUI's own colour pipeline in the
// current stratum, so items and text of that stratum stay above them.
public final class GuiShapes extends ShapeMesh implements GuiElementRenderState {
    private final Matrix3x2f pose;
    private ScreenRectangle rectangle;
    private int bx, by, bw, bh;

    public GuiShapes(GuiGraphicsExtractor g) {
        pose = new Matrix3x2f(g.pose());
    }

    public void reset(GuiGraphicsExtractor g) {
        reset();
        pose.set(g.pose());
    }

    public void submit(GuiGraphicsExtractor g) {
        if (n > 0) ((GuiGraphicsAccess) g).gunfeel$state().addGuiElement(this);
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        for (int i = 0; i < n; i++) vc.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1]).setColor(col[i]);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        int x = 0, y = 0, w = 0, h = 0;
        if (n != 0) {
            // JOML 1.10.8 transformPosition: two multiplications, addition, addition (no FMA).
            float ax = tx(minX, minY), ay = ty(minX, minY), bx = tx(maxX, maxY), by = ty(maxX, maxY);
            float cx = tx(minX, maxY), cy = ty(minX, maxY), dx = tx(maxX, minY), dy = ty(maxX, minY);
            float x0 = Math.min(Math.min(ax, bx), Math.min(cx, dx)), y0 = Math.min(Math.min(ay, by), Math.min(cy, dy));
            float x1 = Math.max(Math.max(ax, bx), Math.max(cx, dx)), y1 = Math.max(Math.max(ay, by), Math.max(cy, dy));
            x = (int) Math.floor(x0);
            y = (int) Math.floor(y0);
            w = (int) Math.ceil(x1 - x0) + 1;
            h = (int) Math.ceil(y1 - y0) + 1;
        }
        if (rectangle == null || x != bx || y != by || w != bw || h != bh) {
            rectangle = new ScreenRectangle(x, y, w, h);
            bx = x;
            by = y;
            bw = w;
            bh = h;
        }
        return rectangle;
    }

    private float tx(float x, float y) {
        return pose.m00() * x + pose.m10() * y + pose.m20();
    }

    private float ty(float x, float y) {
        return pose.m01() * x + pose.m11() * y + pose.m21();
    }
}
