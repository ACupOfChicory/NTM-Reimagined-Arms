package acup.gunfeel;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.client.Minecraft;

/**
 * 1.21.1: how much of the opaque world water, glass, clouds and particles hide, kept in the main frame's alpha: cleared
 * to 0 before them, added up by each as it is drawn (BlendCover), 1 again when it is read. The smoke reads it after the
 * rain (SmokeRender); NTM's clouds (CloudsOver) and the fire (fire.FireDraw) after water and glass. The smoke, when there
 * is any, clears it first and puts it back; without it the other two do ({@link #share}, {@link #finish}). Not under
 * Fabulous: the layers have targets of their own there.
 */
public final class FrameCover {
    private static boolean on;
    // cleared for the clouds and the fire alone, no smoke reads it later; what was in it already when they came is copied
    private static boolean own, firsts;
    private static final Copy FIRST = new Copy();

    private FrameCover() {
    }

    /** the main frame's colour and alpha copied: they cannot be read while it is drawn into */
    public static final class Copy {
        private int texture, buffer, w, h;

        public int texture() {
            return texture;
        }

        /** a texture as large as the frame; the framebuffer bound may be another after it */
        public void ensure() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (texture != 0 && w == main.width && h == main.height) return;
            close();
            w = main.width;
            h = main.height;
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
            GlStateManager._bindTexture(0);
            buffer = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, buffer);
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
        }

        /** the frame as it is now; the main frame is bound after it */
        public void take() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            ensure();
            GlStateManager._disableScissorTest();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, buffer);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(false);
        }

        public void close() {
            if (buffer != 0) GlStateManager._glDeleteFramebuffers(buffer);
            if (texture != 0) GlStateManager._deleteTexture(texture);
            texture = buffer = w = h = 0;
        }
    }

    /** from here on what is drawn leaves its cover in the frame's alpha; false: it did already */
    public static boolean begin() {
        if (on) return false;
        clear(0F);
        on = true;
        BlendCover.set(true);
        return true;
    }

    /**
     * Right before water and glass, by whoever is drawn after them: their cover will be in the frame's alpha, what is in
     * it already is kept apart ({@link #first}).
     *
     * @param world the picture without water and glass is asked for too: kept even when nothing is in the alpha
     */
    public static void share(boolean world) {
        if (begin()) own = true;
        if ((world || !own) && !firsts) {
            FIRST.take();
            firsts = true;
        }
    }

    /** the last of those is drawn: the alpha is left to the smoke, or is as the game has it */
    public static void finish() {
        if (own) end();
    }

    /** whether the alpha is being added up: after {@link #finish}, whether a smoke will read it */
    public static boolean on() {
        return on;
    }

    /** whether no smoke reads the alpha later */
    public static boolean own() {
        return own;
    }

    /** whether {@link #first} holds anything: if not, nothing was in the alpha before water and glass */
    public static boolean hasFirst() {
        return firsts;
    }

    /** the frame right before water and glass, or {@code none} */
    public static int first(int none) {
        return firsts ? FIRST.texture : none;
    }

    /** the frame's alpha is 1 again, as the game has it; nothing to do in a frame nobody began */
    public static void end() {
        own = firsts = false;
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

    /** the level is left */
    static void leave() {
        FIRST.close();
    }
}
