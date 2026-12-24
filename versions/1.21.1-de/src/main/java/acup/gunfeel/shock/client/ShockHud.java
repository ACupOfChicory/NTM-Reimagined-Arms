package acup.gunfeel.shock.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;

import acup.gunfeel.BlendCover;
import acup.gunfeel.GunFeel;
import acup.gunfeel.RenderPort1211;
import acup.gunfeel.mixin.mc.GuiLayerManagerAccess;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 1.21.1's copy of the root's ShockHud: the HUD glitched while shocked (ShockClient.glitch() above 0), the HUDs of other
 * mods too. 1.21.1 draws the GUI as it goes (no GUI render state, no second GuiRenderer), so here the HUD's layers
 * themselves (MixinShockHud: Gui.render's GuiLayerManager.render) draw into a texture of the screen's size, cleared to
 * nothing, which is then laid over the frame through the root's {@code shock_glitch.fsh}; the layers not glitched (the
 * chat, the subtitles, the camera's overlays, the sleep's dark, the mod's own over them) are drawn after it, over it,
 * as the root's GUI draws them after it. What mods draw at RenderGuiEvent goes into the texture, as the root's. While
 * they draw into it the default blend adds the cover up in its alpha ({@link BlendCover}), as 26.2's does.
 */
public final class ShockHud {
    private ShockHud() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("ntmgunfeel", path);
    }

    /** the layers drawn as ever, not glitched */
    private static final Set<ResourceLocation> KEEP = Set.of(VanillaGuiLayers.CHAT, VanillaGuiLayers.SUBTITLE_OVERLAY, VanillaGuiLayers.CAMERA_OVERLAYS,
            VanillaGuiLayers.SLEEP_OVERLAY, id("suppression"), id("gas_hud"), id("smoke"), id("shock_arcs"));
    private static final int UBO_SIZE = 32;
    // the uniform buffer binding point ShockInfo is bound to while the glitch draws (RenderPort1211's, given back as 0)
    private static final int BINDING = 7;

    private static TextureTarget target;
    private static int params = acup.gunfeel.host.render.RenderPort.NONE;
    private static int program, uHud, vao;
    private static boolean failed;
    // the glitch's numbers (ShockGlitch), this frame's for the shader
    private static final ShockGlitch GLITCH_FRAME = new ShockGlitch();
    private static final float[] INFO = new float[ShockGlitch.FLOATS];
    // the discharges' canvas: one mesh, made again each frame
    private static final ShockCanvas CANVAS = new ShockCanvas();
    // the stand: frames glitched
    public static int frames;

    /** The program is built on first use, from the resources as they are then. */
    static void init(IEventBus modBus) {
    }

    /** Gui.render's layers (MixinShockHud): glitched while shocked, else as ever */
    public static void extract(GuiLayerManager layers, GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float s = failed ? 0F : ShockClient.glitch();
        if (s <= 0.001F || mc.screen != null && !(mc.screen instanceof ChatScreen)) {
            layers.render(graphics, delta);
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        var all = ((GuiLayerManagerAccess) layers).gunfeel$layers();
        boolean into = false;
        try {
            graphics.flush();
            into(main);
            into = true;
            BlendCover.set(true);
            // GuiLayerManager.render, the HUD's own layers (and what mods draw at its events) into the texture
            if (NeoForge.EVENT_BUS.post(new RenderGuiEvent.Pre(graphics, delta)).isCanceled()) return;
            draw(all, graphics, delta, false);
            NeoForge.EVENT_BUS.post(new RenderGuiEvent.Post(graphics, delta));
            graphics.flush();
            BlendCover.set(false);
            main.bindWrite(false);
            into = false;
            lay(main, s);
        } catch (RuntimeException e) {
            // never twice: the HUD goes back to the game's own drawing
            failed = true;
            GunFeel.LOGGER.error("The shock's HUD glitch failed; the HUD is drawn as ever from now on", e);
            return;
        } finally {
            if (into) {
                BlendCover.set(false);
                main.bindWrite(false);
            }
        }
        draw(all, graphics, delta, true);
    }

    // the layers glitched (into the texture) or kept (over the frame), each at its own depth as GuiLayerManager puts them
    private static void draw(java.util.List<GuiLayerManager.NamedLayer> all, GuiGraphics graphics, DeltaTracker delta, boolean kept) {
        graphics.pose().pushPose();
        for (GuiLayerManager.NamedLayer layer : all) {
            if (KEEP.contains(layer.name()) == kept
                    && !NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(graphics, delta, layer.name(), layer.layer())).isCanceled()) {
                layer.layer().render(graphics, delta);
                NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(graphics, delta, layer.name(), layer.layer()));
            }
            graphics.pose().translate(0F, 0F, GuiLayerManager.Z_SEPARATION);
        }
        graphics.pose().popPose();
        graphics.flush();
    }

    // the texture of the screen's size bound and cleared to nothing (its depth too)
    private static void into(RenderTarget main) {
        if (target == null) {
            target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            target.setClearColor(0F, 0F, 0F, 0F);
        } else if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height, Minecraft.ON_OSX);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(false);
    }

    // the texture laid over the frame through the glitch (premultiplied)
    private static void lay(RenderTarget main, float strength) {
        if (!program()) return;
        float[] info = INFO;
        GLITCH_FRAME.frame(System.nanoTime(), strength, main.width, main.height, info);
        var port = RenderPort1211.INSTANCE;
        if (params == acup.gunfeel.host.render.RenderPort.NONE) params = port.params("Shock info");
        port.map(params, UBO_SIZE).vec4(info[0], info[1], info[2], info[3]).vec4(info[4], info[5], info[6], info[7]).done();
        int was = GlStateManager._getInteger(GL20.GL_CURRENT_PROGRAM), active = GlStateManager._getActiveTexture();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        try {
            GlStateManager._viewport(0, 0, main.width, main.height);
            GlStateManager._disableDepthTest();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._glUseProgram(program);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, port.mapped(params));
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(target.getColorTextureId());
            // nearest, as the root's sampler
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._glUniform1i(uHud, 0);
            GlStateManager._glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            port.rotate(params);
            frames++;
        } finally {
            GlStateManager._bindTexture(0);
            GlStateManager._activeTexture(active);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BINDING, 0);
            VertexBuffer.unbind();
            GlStateManager._glUseProgram(was);
            RenderSystem.defaultBlendFunc();
            if (blend) GlStateManager._enableBlend();
            else GlStateManager._disableBlend();
            if (depth) GlStateManager._enableDepthTest();
            else GlStateManager._disableDepthTest();
        }
    }

    private static boolean program() {
        if (program != 0) return true;
        try {
            String fsh;
            var res = Minecraft.getInstance().getResourceManager().getResourceOrThrow(id("shaders/core/shock_glitch.fsh"));
            try (InputStream in = res.open()) {
                fsh = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            }
            if (fsh.contains("#moj_import")) throw new IllegalStateException("shock_glitch.fsh imports: put them in here");
            int v = compile(GL20.GL_VERTEX_SHADER, SCREEN_VSH), f = compile(GL20.GL_FRAGMENT_SHADER, fsh);
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, v);
            GL20.glAttachShader(p, f);
            GL20.glLinkProgram(p);
            GL20.glDeleteShader(v);
            GL20.glDeleteShader(f);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                String log = GL20.glGetProgramInfoLog(p);
                GL20.glDeleteProgram(p);
                throw new IllegalStateException("shock_glitch does not link: " + log);
            }
            int block = GL31.glGetUniformBlockIndex(p, "ShockInfo");
            if (block != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(p, block, BINDING);
            uHud = GlStateManager._glGetUniformLocation(p, "HudSampler");
            vao = GL30.glGenVertexArrays();
            program = p;
            return true;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int compile(int type, String text) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, text);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(s);
            GL20.glDeleteShader(s);
            throw new IllegalStateException("shock_glitch does not compile: " + log);
        }
        return s;
    }

    // 26.2's screenquad: a triangle over the screen, texCoord 0..1 on it
    private static final String SCREEN_VSH = """
            #version 330
            out vec2 texCoord;
            void main() {
                vec2 uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                texCoord = uv;
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;

    /** lets go of the glitch's texture, program and buffer (logging out): made anew at the next shock */
    public static void release() {
        try {
            if (target != null) target.destroyBuffers();
            if (program != 0) GL20.glDeleteProgram(program);
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
            if (params != acup.gunfeel.host.render.RenderPort.NONE) RenderPort1211.INSTANCE.free(params);
        } catch (RuntimeException e) {
            GunFeel.LOGGER.warn("The shock's HUD glitch: letting go of its texture", e);
        }
        target = null;
        program = vao = 0;
        params = acup.gunfeel.host.render.RenderPort.NONE;
    }

    /** the discharges and the vignette at the screen's edges (ShockArcs: their look and drawing), a layer (ShockClient.init) */
    static void arcs(com.hbm.backport.client.gui.GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        float k = ShockClient.glitch();
        if (k <= 0.001F) return;
        ShockArcs.draw(CANVAS.on(g), g.guiWidth(), g.guiHeight(), k, ShockClient.ticks(), ShockClient.started());
    }
}
