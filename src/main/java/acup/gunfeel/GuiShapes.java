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
    // the rectangle ShapeMesh.cover gives, made once
    private final int[] box = new int[4];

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
        cover(pose.m00(), pose.m01(), pose.m10(), pose.m11(), pose.m20(), pose.m21(), box);
        int x = box[0], y = box[1], w = box[2], h = box[3];
        if (rectangle == null || x != bx || y != by || w != bw || h != bh) {
            rectangle = new ScreenRectangle(x, y, w, h);
            bx = x;
            by = y;
            bw = w;
            bh = h;
        }
        return rectangle;
    }
}
