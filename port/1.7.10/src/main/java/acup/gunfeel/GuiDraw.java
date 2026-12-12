package acup.gunfeel;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;

/**
 * Client: what the mod's HUD asks of 26.2's GuiGraphicsExtractor, drawn at once on 1.7.10's GL. All of it between
 * {@link #begin} and {@link #end}, which give the game its state back. Nothing here tests the depth (an item does, its
 * own parts), so what is drawn later lies above what is there already: 26.2's strata are the order of the calls.
 */
public final class GuiDraw {
    private static final int STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT
            | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT;
    private static final RenderItem ITEMS = new RenderItem();

    private GuiDraw() {
    }

    public static void begin() {
        GL11.glPushAttrib(STATE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        blend();
    }

    public static void end() {
        GL11.glPopAttrib();
    }

    // the cover adds up in the alpha, which the shock's glitch lays the HUD over the frame by (ShockHud)
    private static void blend() {
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** colours alone from here on */
    static void flat() {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
    }

    private static void textured() {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    static void color(Tessellator t, int argb) {
        t.setColorRGBA(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    public static void fill(int x0, int y0, int x1, int y1, int argb) {
        flat();
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        color(t, argb);
        t.addVertex(x0, y1, 0);
        t.addVertex(x1, y1, 0);
        t.addVertex(x1, y0, 0);
        t.addVertex(x0, y0, 0);
        t.draw();
    }

    public static int width(String text) {
        return Minecraft.getMinecraft().fontRenderer.getStringWidth(text);
    }

    public static void text(String text, int x, int y, int argb, boolean shadow) {
        textured();
        Minecraft.getMinecraft().fontRenderer.drawString(text, x, y, argb, shadow);
    }

    /** an item as in a slot, without its count and wear */
    public static void item(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        textured();
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        ITEMS.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        blend();
    }

    /** a whole texture into the rectangle */
    public static void blit(int texture, int x, int y, int w, int h) {
        textured();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, 0, 0, 1);
        t.addVertexWithUV(x + w, y + h, 0, 1, 1);
        t.addVertexWithUV(x + w, y, 0, 1, 0);
        t.addVertexWithUV(x, y, 0, 0, 0);
        t.draw();
    }
}
