package acup.gunfeel.shock.client;

import java.io.IOException;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.GuiDraw;
import acup.gunfeel.GunFeel;
import acup.gunfeel.RadialMenu;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.render.GlProgram;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

/**
 * 1.7.10's copy of the root's ShockHud: the HUD glitched while shocked (ShockClient.glitch() above 0), the HUDs of other
 * mods too. 1.7.10 draws the HUD as it goes, so its part from the crosshair to the scoreboard (MixinGuiIngameForge)
 * draws into a texture of the screen's size, cleared to nothing, which is then laid over the frame through the root's
 * {@code shock_glitch.fsh}. The vignette, the pumpkin and the portal come before it, the chat and the player list after
 * it, as ever. Not while the player sleeps: the sleep's dark is drawn in the middle of that part. What mods draw after
 * the whole HUD (RenderGameOverlayEvent.Post ALL) is not glitched. Unlike the root's: the game's blending keeps the last
 * alpha drawn instead of adding the cover up, so a translucent element over another lets a little of the frame through.
 */
public final class ShockHud {
    private ShockHud() {
    }

    private static final int UBO_SIZE = 32;
    // the uniform buffer binding point ShockInfo is bound to while the glitch draws (GlGpu's, given back as 0)
    private static final int BINDING = 7;

    private static Framebuffer target;
    private static int params = RenderPort.NONE;
    private static GlProgram program;
    private static int vao;
    private static boolean failed;
    // the HUD goes into the texture now; what it was drawn into before (Angelica keeps the HUD in a framebuffer of its own)
    private static boolean into;
    private static int before;
    private static float strength;
    // the glitch's numbers (ShockGlitch), this frame's for the shader
    private static final ShockGlitch GLITCH_FRAME = new ShockGlitch();
    private static final float[] INFO = new float[ShockGlitch.FLOATS];
    // the discharges' canvas: one mesh, made again each frame
    private static final ShockCanvas CANVAS = new ShockCanvas();
    // the stand: frames glitched
    public static int frames;

    /** the HUD's own part starts (MixinGuiIngameForge): while shocked into the texture */
    public static void begin() {
        // one the game left unfinished (another mod broke the HUD off)
        if (into) back();
        menuIn = false;
        Minecraft mc = Minecraft.getMinecraft();
        strength = failed ? 0F : ShockClient.glitch();
        if (strength <= 0.001F || mc.currentScreen != null && !(mc.currentScreen instanceof GuiChat) || mc.thePlayer.getSleepTimer() > 0) return;
        if (!OpenGlHelper.isFramebufferEnabled() || !GLContext.getCapabilities().OpenGL33) return;
        try {
            if (!program()) return;
            before = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
            into = true;
            int w = mc.displayWidth, h = mc.displayHeight;
            if (target == null) {
                target = new Framebuffer(w, h, true);
                target.setFramebufferColor(0F, 0F, 0F, 0F);
            } else if (target.framebufferWidth != w || target.framebufferHeight != h) target.createBindFramebuffer(w, h);
            // (the clear is under the masks)
            GL11.glColorMask(true, true, true, true);
            boolean depth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            GL11.glDepthMask(true);
            target.framebufferClear();
            GL11.glDepthMask(depth);
            target.bindFramebuffer(true);
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /**
     * the HUD's own part is over: it is laid over the frame, the ammo menu on it, the discharges over them
     * (MixinGuiIngameForge); the screen's size in GUI pixels
     */
    public static void end(int width, int height) {
        // the glitch is the menu's too
        if (into) {
            menuIn = true;
            RadialMenu.render(width, height);
            back();
            try {
                lay(strength);
            } catch (RuntimeException e) {
                fail(e);
            }
        }
        arcs(width, height);
    }

    // the menu is drawn already this frame, in the texture
    private static boolean menuIn;

    /** the ammo menu over the whole HUD, when the glitch did not have it (MixinGuiIngameForge) */
    public static void menu(int width, int height) {
        if (!menuIn) RadialMenu.render(width, height);
        menuIn = false;
    }

    private static void back() {
        into = false;
        OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, before);
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glViewport(0, 0, mc.displayWidth, mc.displayHeight);
    }

    // never twice: the HUD goes back to the game's own drawing
    private static void fail(Exception e) {
        if (into) back();
        failed = true;
        GunFeel.LOGGER.error("The shock's HUD glitch failed; the HUD is drawn as ever from now on", e);
    }

    // the texture laid over the frame through the glitch (premultiplied)
    private static void lay(float strength) {
        Minecraft mc = Minecraft.getMinecraft();
        float[] info = INFO;
        GLITCH_FRAME.frame(System.nanoTime(), strength, mc.displayWidth, mc.displayHeight, info);
        var port = RenderFrame1710.PORT;
        if (params == RenderPort.NONE) params = port.params("Shock info");
        port.map(params, UBO_SIZE).vec4(info[0], info[1], info[2], info[3]).vec4(info[4], info[5], info[6], info[7]).done();
        int was = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        try {
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            // nearest, as the root's sampler (Framebuffer's own filter)
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, target.framebufferTexture);
            GL20.glUseProgram(program.id);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, port.paramsBuffer(params));
            GL20.glUniform1i(program.uniform("HudSampler"), 0);
            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            frames++;
        } finally {
            GL30.glBindVertexArray(0);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, 0);
            GL20.glUseProgram(was);
            GL11.glPopAttrib();
        }
    }

    private static boolean program() {
        if (program != null) return true;
        try {
            GlProgram p = new GlProgram("shock_glitch", "core/screen.vsh", "core/shock_glitch.fsh", null);
            p.block("ShockInfo", BINDING);
            vao = GL30.glGenVertexArrays();
            program = p;
            return true;
        } catch (IOException e) {
            fail(e);
            return false;
        }
    }

    /** lets go of the glitch's texture, program and buffer (logged out, the game's thread): made anew at the next shock */
    static void release() {
        if (target == null && program == null && params == RenderPort.NONE) return;
        try {
            if (target != null) target.deleteFramebuffer();
            if (program != null) program.delete();
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
            if (params != RenderPort.NONE) RenderFrame1710.PORT.free(params);
        } catch (RuntimeException e) {
            GunFeel.LOGGER.warn("The shock's HUD glitch: letting go of its texture", e);
        }
        target = null;
        program = null;
        vao = 0;
        params = RenderPort.NONE;
    }

    // the discharges and the vignette at the screen's edges (ShockArcs: their look and drawing)
    private static void arcs(int width, int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.gameSettings.hideGUI) return;
        float k = ShockClient.glitch();
        if (k <= 0.001F) return;
        GuiDraw.begin();
        try {
            ShockArcs.draw(CANVAS, width, height, k, ShockClient.ticks(), ShockClient.started());
        } finally {
            GuiDraw.end();
        }
    }
}
