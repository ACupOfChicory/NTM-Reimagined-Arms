package acup.ntmarms;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;

/**
 * 1.21.1: the depths by which the ribbons (RibbonPasses) and NTM's clouds (CloudsOver) find their place among water,
 * glass and clouds (CoverOrder): the frame's before the first of these is drawn, and the near edge of NTM's clouds,
 * which NtmClouds keeps out of the frame and which their own pass writes here ({@link #cloudFront}). Kept in a frame
 * with ribbons or clouds only.
 */
public final class CoverDepths {
    private static final int FRAMEBUFFER = GL30.GL_FRAMEBUFFER, TEXTURE = GL11.GL_TEXTURE_2D;

    private static final Depth BEFORE = new Depth(), CLOUD = new Depth(), AFTER = new Depth(), WATER = new Depth(), GLASS = new Depth();
    // this frame: the depth is copied; NTM's clouds have left their near edge
    private static boolean copied, clouds;
    // the main target's depth and no colour
    private static int depthAlone;

    private CoverDepths() {
    }

    // a depth texture as large as the main target, and a framebuffer with it
    private static final class Depth {
        int texture, buffer, w, h;
        boolean stencil;

        // of the same format as the target's own (RenderTarget.createBuffers): depth is copied between equal ones only
        void ensure(RenderTarget main, boolean withStencil) {
            if (texture != 0 && w == main.width && h == main.height && stencil == withStencil) return;
            close();
            w = main.width;
            h = main.height;
            stencil = withStencil;
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(TEXTURE, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(TEXTURE, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(TEXTURE, GL14.GL_TEXTURE_COMPARE_MODE, 0);
            if (stencil) GlStateManager._texImage2D(TEXTURE, 0, GL30.GL_DEPTH32F_STENCIL8, w, h, 0, GL30.GL_DEPTH_STENCIL,
                    GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV, null);
            else GlStateManager._texImage2D(TEXTURE, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);
            GlStateManager._bindTexture(0);
            buffer = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(FRAMEBUFFER, buffer);
            GlStateManager._glFramebufferTexture2D(FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT, TEXTURE, texture, 0);
        }

        void close() {
            if (buffer != 0) GlStateManager._glDeleteFramebuffers(buffer);
            if (texture != 0) GlStateManager._deleteTexture(texture);
            texture = buffer = w = h = 0;
        }
    }

    /** the level begins to be drawn */
    public static void begin() {
        copied = clouds = false;
    }

    /** not under Fabulous (a target of its own for each layer) nor a shader pack (another frame altogether) */
    public static boolean on() {
        return !RenderPort1211.chain() && !RenderPort1211.irisPack();
    }

    /** before the fire, NTM's clouds and the translucent terrain: the frame's depth as it is, copied once a frame */
    public static void before() {
        if (copied) return;
        copy(BEFORE);
        copied = true;
    }

    /**
     * After NTM's clouds: the depth as it is then, by which is told what is drawn over the clouds later. Once
     * more before the smoke, when that is done with: the ribbons read it while they write the frame's.
     */
    static void after() {
        copy(AFTER);
    }

    /** right before the water and the glass: the depth as it is then, for the smoke's slices (SlicePasses) */
    static int beforeWater() {
        copy(WATER);
        return WATER.texture;
    }

    /** the depth as it is now and, by {@code glass}, what it will be with water and glass in it: the frame keeps its own */
    static int withGlass(Runnable glass) {
        copy(GLASS);
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, GLASS.buffer);
        try {
            glass.run();
        } finally {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        }
        return GLASS.texture;
    }

    private static void copy(Depth to) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        to.ensure(main, main.isStencilEnabled());
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, to.buffer);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    /**
     * NTM's clouds are about to be laid over the frame, their near edge as the depth they write: into a texture of ours,
     * the colour into the frame as before. False when nothing asks for it: the depth is then to be written nowhere.
     */
    public static boolean cloudFront() {
        if (!copied) return false;
        try {
            bindCloud(Minecraft.getInstance().getMainRenderTarget().getColorTextureId());
            if (!clouds) {
                RenderSystem.clearDepth(1.0);
                RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
            }
            clouds = true;
            return true;
        } catch (RuntimeException | LinkageError e) {
            clouds = false;
            NtmArms.LOGGER.debug("The clouds' near edge was not kept", e);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            return false;
        }
    }

    /** the same with the colour into {@code picture}, a texture as large as the frame, both cleared */
    static void cloudPicture(int picture) {
        bindCloud(picture);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, false);
        clouds = true;
    }

    private static void bindCloud(int colour) {
        CLOUD.ensure(Minecraft.getInstance().getMainRenderTarget(), false);
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, CLOUD.buffer);
        colourOf(colour);
        RenderSystem.depthMask(true);
    }

    /** whether NTM's clouds have left their near edge this frame */
    public static boolean clouded() {
        return clouds;
    }

    public static int beforeTexture() {
        return BEFORE.texture;
    }

    static int afterTexture() {
        return AFTER.texture;
    }

    /** the clouds' near edge; without a cloud the depth {@code none}, by which CoverOrder takes it for none */
    public static int cloudTexture(int none) {
        return clouds ? CLOUD.texture : none;
    }

    // each time: the main target's texture is another after a resize, and may have the old one's number
    static void colourOf(int colour) {
        GlStateManager._glFramebufferTexture2D(FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, TEXTURE, colour, 0);
        complete();
    }

    private static void complete() {
        int status = GlStateManager.glCheckFramebufferStatus(FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("framebuffer incomplete: " + status);
    }

    /** the main frame's depth to be written, its colour free to be read; the main frame is to be bound after it */
    static void bindDepthAlone() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (depthAlone == 0) depthAlone = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, depthAlone);
        GlStateManager._glFramebufferTexture2D(FRAMEBUFFER, main.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT,
                TEXTURE, main.getDepthTextureId(), 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        complete();
    }

    /** the level is left */
    static void leave() {
        begin();
        BEFORE.close();
        CLOUD.close();
        AFTER.close();
        WATER.close();
        GLASS.close();
        if (depthAlone != 0) GlStateManager._glDeleteFramebuffers(depthAlone);
        depthAlone = 0;
    }
}
