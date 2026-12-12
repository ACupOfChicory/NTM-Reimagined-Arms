package acup.gunfeel;

import org.joml.Matrix3x2f;

//? if >=26 {
import com.mojang.blaze3d.pipeline.RenderPipeline;
//?} else {
/*import com.hbm.backport.client.rendertype.RenderPipeline;
*///?}
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

// Client: the shapes of ShapeMesh for the GUI (RadialMenu, ShockArcs), drawn by the GUI's own colour pipeline in the
// current stratum, so items and text of that stratum stay above them. On 1.21.1 DE's GUI state draws the element as it
// is added (with the pose's depth), the vertices here moved by the pose's 2D matrix.
public final class GuiShapes extends ShapeMesh implements GuiElementRenderState {
    private final Matrix3x2f pose;
    private ScreenRectangle rectangle;
    private int bx, by, bw, bh;
    // the rectangle ShapeMesh.cover gives, made once
    private final int[] box = new int[4];

    public GuiShapes(GuiGraphicsExtractor g) {
        pose = new Matrix3x2f(matrix(g));
    }

    private static org.joml.Matrix3x2fc matrix(GuiGraphicsExtractor g) {
        //? if >=26 {
        return g.pose();
        //?} else {
        /*return g.pose().matrix2d();
        *///?}
    }

    public void reset(GuiGraphicsExtractor g) {
        reset();
        pose.set(matrix(g));
    }

    public void submit(GuiGraphicsExtractor g) {
        //? if >=26 {
        if (n > 0) ((acup.gunfeel.mixin.mc.GuiGraphicsAccess) g).gunfeel$state().addGuiElement(this);
        //?} else {
        /*if (n > 0) g.guiRenderState.addGuiElement(this);
        *///?}
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        //? if >=26 {
        for (int i = 0; i < n; i++) vc.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1]).setColor(col[i]);
        //?} else {
        /*for (int i = 0; i < n; i++) {
            float x = xy[i * 2], y = xy[i * 2 + 1];
            vc.addVertex(pose.m00() * x + pose.m10() * y + pose.m20(), pose.m01() * x + pose.m11() * y + pose.m21(), 0).setColor(col[i]);
        }
        *///?}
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
