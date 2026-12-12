package acup.gunfeel.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.GunFeel;

/**
 * A copy of the world's depth as a texture, to be read by a pass of the mod's own (smoke). The game's own depth is a
 * renderbuffer in bare Forge (with a stencil when Forge was asked for one) and a texture under Angelica, so the copy is
 * a blit from whatever the world is drawn into now; a blit wants the very same depth format on both sides, which is
 * asked of the framebuffer.
 */
public final class SceneDepth {
    private int fbo, texture, width, height, format;
    // the framebuffer the format was asked of
    private int source = -1;
    private boolean failed;

    /** the world's depth copied, of the framebuffer bound now; the texture, 0 when it cannot be had here */
    public int copy(int w, int h) {
        if (failed || !GLContext.getCapabilities().OpenGL30) return 0;
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            if (draw != source || w != width || h != height) {
                int f = format(draw);
                if (f == 0) {
                    fail("a depth of no known format");
                    return 0;
                }
                source = draw;
                if (f != format || w != width || h != height) make(w, h, f);
                if (failed) {
                    release();
                    return 0;
                }
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
            GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            return texture;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    // the depth's internal format in the framebuffer bound for drawing; 0: none that can be copied
    private static int format(int framebuffer) {
        if (GL11.glGetInteger(GL13.GL_SAMPLES) > 0) return 0;
        if (framebuffer == 0) {
            int depth = GL11.glGetInteger(GL11.GL_DEPTH_BITS), stencil = GL11.glGetInteger(GL11.GL_STENCIL_BITS);
            return depth == 24 ? stencil > 0 ? GL30.GL_DEPTH24_STENCIL8 : GL14.GL_DEPTH_COMPONENT24 : depth == 16 ? GL14.GL_DEPTH_COMPONENT16 : 0;
        }
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        if (type != GL30.GL_RENDERBUFFER && type != GL11.GL_TEXTURE) return 0;
        int name = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        if (type == GL30.GL_RENDERBUFFER) {
            int was = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, name);
            int f = GL30.glGetRenderbufferParameteri(GL30.GL_RENDERBUFFER, GL30.GL_RENDERBUFFER_INTERNAL_FORMAT);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, was);
            return f;
        }
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
        int f = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        return f;
    }

    private void make(int w, int h, int f) {
        release();
        width = w;
        height = h;
        format = f;
        boolean stencil = f == GL30.GL_DEPTH24_STENCIL8 || f == GL30.GL_DEPTH32F_STENCIL8;
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, f, w, h, 0, stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT,
                f == GL30.GL_DEPTH24_STENCIL8 ? GL30.GL_UNSIGNED_INT_24_8 : stencil ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL11.GL_FLOAT,
                (java.nio.ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT,
                GL11.GL_TEXTURE_2D, texture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) fail("framebuffer status " + status);
    }

    private void fail(String why) {
        failed = true;
        GunFeel.LOGGER.warn("The world's depth cannot be copied here ({}); what needs it is drawn without", why);
    }

    /** the framebuffer of the copy, with no colour: to draw into the copy's depth (the smoke; 0 without a copy) */
    public int framebuffer() {
        return fbo;
    }

    /** the texture let go; made again by the next copy */
    public void release() {
        if (fbo != 0) GL30.glDeleteFramebuffers(fbo);
        if (texture != 0) GL11.glDeleteTextures(texture);
        fbo = texture = width = height = format = 0;
        source = -1;
    }
}
