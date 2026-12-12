package acup.gunfeel;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.mixins.early.ActiveRenderInfoAccess;
import acup.gunfeel.render.SceneDepth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;

/**
 * Draws F3+B's outlines (26.2's ModelDebugRender): first every mob's shape with its owner's number into a target of the
 * mod's own (ModelDebugMask), then the lines over the finished world, each hidden by the solid world and by other mobs'
 * shapes in front of it (ModelDebugLines). Where the card or the world's depth does not allow it, plain lines tested
 * against the depth there is.
 */
final class ModelDebugRender {
    /** a pose's outline, a game box's (no pose), a head zone's */
    static final float[] POSE = {1F, .8F, 1 / 3F, 1F}, PLAIN = {1F, 1F, 1F, 128 / 255F}, HEAD = {.15F, 1F, .15F, .65F};

    /** what is drawn of mob {@code id}: boxes for the mask, an outline for the lines */
    record Shape(int id, List<ModelBox> boxes, ModelContours.@Nullable Outline outline, float[] colour) {
    }

    private static final SceneDepth DEPTH = new SceneDepth();
    private static final int STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_VIEWPORT_BIT
            | GL11.GL_TEXTURE_BIT | GL11.GL_POLYGON_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT;

    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    // the solid world's depth of this frame, 0: none
    private static int terrain;
    private static int fbo, owners, depth, width, height;
    private static boolean failed;

    private ModelDebugRender() {
    }

    /** before the entities are drawn, with the world's framebuffer bound */
    static void captureTerrain() {
        Minecraft mc = Minecraft.getMinecraft();
        terrain = failed || !GLContext.getCapabilities().OpenGL33 ? 0 : DEPTH.copy(mc.displayWidth, mc.displayHeight);
    }

    static void draw(List<Shape> shapes) {
        VIEW.set(0, ActiveRenderInfoAccess.gunfeel$modelview());
        PROJECTION.set(0, ActiveRenderInfoAccess.gunfeel$projection());
        double x = RenderManager.renderPosX, y = RenderManager.renderPosY, z = RenderManager.renderPosZ;
        if (terrain == 0) {
            ModelDebugLines.plain(shapes, x, y, z);
            return;
        }
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), into = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int array = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING), buffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL11.glPushAttrib(STATE);
        try {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            if (target()) {
                GL11.glViewport(0, 0, width, height);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
                GL11.glDepthMask(true);
                GL11.glColorMask(true, true, true, true);
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
                GL11.glClearColor(0F, 0F, 0F, 0F);
                GL11.glClearDepth(1.0);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, terrain);
                ModelDebugMask.draw(shapes, VIEW, PROJECTION, x, y, z);

                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, into);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                GL11.glEnable(GL11.GL_BLEND);
                OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                texture(1, owners);
                texture(2, depth);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                ModelDebugLines.draw(shapes, VIEW, PROJECTION, x, y, z, width, height);
                texture(2, 0);
                texture(1, 0);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
            }
        } catch (IOException | RuntimeException ex) {
            failed = true;
            GunFeel.LOGGER.error("F3+B's outlines cannot be drawn by shaders here, plain lines from now on", ex);
        } finally {
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(array);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, into);
            GL13.glActiveTexture(unit);
            GL11.glPopAttrib();
        }
        terrain = 0;
    }

    private static void texture(int unit, int texture) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }

    // the owners' numbers and the shapes' depth, of the screen's size
    private static boolean target() {
        Minecraft mc = Minecraft.getMinecraft();
        if (fbo != 0 && width == mc.displayWidth && height == mc.displayHeight) return true;
        release();
        width = mc.displayWidth;
        height = mc.displayHeight;
        owners = texture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
        depth = texture(GL14.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
        fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, owners, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status == GL30.GL_FRAMEBUFFER_COMPLETE) return true;
        GunFeel.LOGGER.warn("F3+B's outlines have no framebuffer here (status {}), plain lines from now on", status);
        failed = true;
        release();
        return false;
    }

    private static int texture(int internal, int format, int type) {
        int t = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, (ByteBuffer) null);
        return t;
    }

    private static void release() {
        if (fbo != 0) GL30.glDeleteFramebuffers(fbo);
        if (owners != 0) GL11.glDeleteTextures(owners);
        if (depth != 0) GL11.glDeleteTextures(depth);
        fbo = owners = depth = 0;
    }

    /** another world, other resources: all on the card let go, made again when asked for */
    static void clear() {
        terrain = 0;
        release();
        DEPTH.release();
        ModelDebugMask.clear();
        ModelDebugLines.clear();
    }
}
