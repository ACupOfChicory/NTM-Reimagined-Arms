package acup.gunfeel;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;

/**
 * The smoke's slices (SmokeSlices) among water and glass on 1.21.1: drawn right before these, and after them once more
 * where they are nearer than what was drawn since, by the ribbons' program (RibbonPasses). Under Fabulous (its chain
 * lays particles and the sky's clouds over all that was drawn before the water), with a shader pack, without the program
 * and after a failure: one pass after the water, which leaves out the smoke behind it.
 */
public final class SlicePasses {
    private static final int FRAMEBUFFER = GL30.GL_FRAMEBUFFER;

    private static boolean broken;
    private static int before, colour, bound;

    private SlicePasses() {
    }

    public static boolean on() {
        return !broken && RibbonPasses.shader() != null && !RenderPort1211.irisPack() && Minecraft.getInstance().levelRenderer.getTranslucentTarget() == null;
    }

    /** the depth before the water is kept; false: it could not be, one pass is left */
    public static boolean before() {
        try {
            before = CoverDepths.beforeWater();
            return true;
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            GunFeel.LOGGER.error("[smoke] the depth before the water was not kept, the slices are drawn once", e);
            return false;
        }
    }

    /** the second pass's layer, its depths given to the program */
    public static RenderType over() {
        var shader = RibbonPasses.shader();
        shader.setSampler("Before", before);
        shader.setSampler("Now", Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
        // no cloud of NTM's in between: those come later (CoverDepths.cloudTexture)
        shader.setSampler("Cloud", before);
        return HoleRender.slicesOver();
    }

    // the colour alone: the depth is read
    static void bind() {
        bound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (colour == 0) colour = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, colour);
        CoverDepths.colourOf(Minecraft.getInstance().getMainRenderTarget().getColorTextureId());
    }

    static void unbind() {
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, bound);
    }

    /** the level is left */
    static void leave() {
        if (colour != 0) GlStateManager._glDeleteFramebuffers(colour);
        colour = 0;
    }
}
