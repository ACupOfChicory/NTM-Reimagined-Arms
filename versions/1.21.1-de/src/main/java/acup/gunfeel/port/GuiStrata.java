package acup.gunfeel.port;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 26.2's GUI strata on 1.21.1, which draws the GUI as it goes, depth-tested by each element's z: what is drawn after
 * {@link #next} lies over all drawn before it (26.2's nextStratum), and {@link #blur} blurs what is drawn so far
 * under it (26.2's blurBeforeThisStratum, the menus' blur). Both draw what was batched first; the framebuffer drawn
 * into stays the same (the shock's HUD texture, ShockHud, as well as the screen).
 */
public final class GuiStrata {
    private GuiStrata() {
    }

    /** What comes next over everything drawn so far: the depth drawn so far forgotten. */
    public static void next(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** Everything drawn so far blurred, as a menu's background (the player's blur setting), then a new stratum. */
    public static void blur(GuiGraphics g) {
        g.flush();
        Minecraft mc = Minecraft.getInstance();
        int read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        var main = mc.getMainRenderTarget();
        if (draw == main.frameBufferId) {
            mc.gameRenderer.processBlurEffect(mc.getTimer().getGameTimeDeltaPartialTick(false));
        }
        // (the shock's texture: the blur is the main target's; what is under the HUD there is nothing to blur)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }
}
