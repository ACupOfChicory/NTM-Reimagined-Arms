package acup.gunfeel;

import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.client.Minecraft;

/**
 * 1.21.1: how much of the opaque world water, glass, clouds and particles hide, kept in the main frame's alpha: cleared
 * to 0 before them, added up by each as it is drawn (BlendCover), 1 again when it is read. The smoke reads it after the rain
 * (SmokeRender) and the fire after water and glass (fire.FireDraw); whichever comes first in a frame clears it, and that
 * one puts it back. Not under Fabulous: the layers have targets
 * of their own there.
 */
public final class FrameCover {
    private static boolean on;

    private FrameCover() {
    }

    /** from here on what is drawn leaves its cover in the frame's alpha; false: it did already */
    public static boolean begin() {
        if (on) return false;
        clear(0F);
        on = true;
        BlendCover.set(true);
        return true;
    }

    /** the frame's alpha is 1 again, as the game has it; nothing to do in a frame nobody began */
    public static void end() {
        if (!on) return;
        on = false;
        BlendCover.set(false);
        clear(1F);
    }

    // the alpha alone, in all of the frame
    private static void clear(float alpha) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(false);
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(false, false, false, true);
        GlStateManager._clearColor(0F, 0F, 0F, alpha);
        GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        GlStateManager._colorMask(true, true, true, true);
    }
}
