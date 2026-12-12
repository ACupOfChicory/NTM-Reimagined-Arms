package acup.gunfeel.gl54;

//? if >=26 {
import org.joml.Matrix3x2fStack;
//?} else {
/*import com.hbm.backport.client.gui.GuiPoseStack;
*///?}
import org.jspecify.annotations.Nullable;

import acup.gunfeel.ShapeMesh;
import acup.gunfeel.host.render.ScreenCanvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// 26.2's ScreenCanvas for the GL-54's screens (MagScreen, PressScreenExtras): one object, the extractor and font set for a
// call and cleared after it. Client's main thread only. The radial menu's meshes and choice icons are not drawn here.
final class Gl54ScreenCanvas implements ScreenCanvas {
    static final Gl54ScreenCanvas INSTANCE = new Gl54ScreenCanvas();
    @Nullable GuiGraphicsExtractor g;
    @Nullable Font font;

    private Gl54ScreenCanvas() {
    }

    Gl54ScreenCanvas on(GuiGraphicsExtractor g, Font font) {
        this.g = g;
        this.font = font;
        return this;
    }

    void off() {
        g = null;
        font = null;
    }

    @Override
    public void blit(Object texture, int x, int y, float u, float v, int w, int h, int texW, int texH, int argb) {
        // the call without a colour is this one with -1 (GuiGraphicsExtractor.blit's overloads)
        g.blit(RenderPipelines.GUI_TEXTURED, (Identifier) texture, x, y, u, v, w, h, texW, texH, argb);
    }

    @Override
    public void item(Object stack, int x, int y) {
        g.item((ItemStack) stack, x, y);
    }

    @Override
    public void count(Object stack, float x, float y, float scale, String text) {
        //? if >=26 {
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        //?} else {
        /*GuiPoseStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale, 1F);
        *///?}
        g.itemDecorations(font, (ItemStack) stack, 0, 0, text);
        pose.popMatrix();
    }

    @SuppressWarnings("unchecked")
    @Override
    public void tooltip(Object lines, int mx, int my) {
        g.setComponentTooltipForNextFrame(font, (java.util.List<Component>) lines, mx, my);
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    @Override
    public void text(String s, float x, float y, int argb, float scale, int left) {
        //? if >=26 {
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        //?} else {
        /*GuiPoseStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale, 1F);
        *///?}
        g.text(font, s, left, 0, argb, true);
        pose.popMatrix();
    }

    @Override
    public int width(String s) {
        return font.width(s);
    }

    @Override
    public String tr(String key) {
        return I18n.get(key);
    }

    @Override
    public void begin(float cx, float cy, float scale, boolean blur) {
        //? if >=26 {
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale, scale);
        //?} else {
        /*GuiPoseStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale, scale, 1F);
        *///?}
    }

    @Override
    public void end() {
        g.pose().popMatrix();
    }

    @Override
    public ShapeMesh mesh() {
        throw new UnsupportedOperationException("the GL-54's screens draw no meshes");
    }

    @Override
    public void shapes(ShapeMesh mesh) {
        throw new UnsupportedOperationException("the GL-54's screens draw no meshes");
    }

    @Override
    public void icon(int choice, float x, float y, float scale) {
        throw new UnsupportedOperationException("the GL-54's screens have no radial choices");
    }
}
