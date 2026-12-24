package acup.gunfeel.fire;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import acup.gunfeel.CoverDepths;
import acup.gunfeel.FrameCover;
import acup.gunfeel.GunFeel;
import acup.gunfeel.smoke.client.SmokeRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.21.1's copy of FireDraw (26.2's draws through its pipelines and render passes, which 1.21.1 has not): the same
 * draw in GL. One instanced draw of a frame's {@link FireCubeSim.Batch} (fire_cubes, 1.21.1's own shaders: each
 * instance a cube of 36 vertices, indexed into its eight corners ({@link #indices()}), the back faces culled), no
 * sorting, into the main target. The colour, its depth not written: the glowing ones premultiplied (one, one less the
 * source's alpha), black fire's laid over the frame by their alpha, the frame's own alpha left as it is (the smoke reads
 * the cover of what is drawn after its copy from there: SmokeRender). Then the cubes' own depth ({@link #standNoDepth}
 * leaves it out), no colour. 26.2's reversed depth (GREATER_THAN_OR_EQUAL) is LEQUAL here.
 *
 * All of it after NTM's clouds, water and glass ({@link #defer}, {@link #late}), not before them as 26.2's: the cubes' depth
 * would keep what is behind a half gone cube out of the frame, and without the depth what is behind would come over the
 * cubes. A cube nearer than all of these is laid down whole, one behind them in the part they let through (CoverOrder.share).
 * Still two draws of the cubes in all. The particles, the sky's clouds and the rain come after, by the cubes' depth, as
 * ever. Under Fabulous, a shader pack, with the smoke in slices (no depth of theirs) or without the program: at once, as
 * 26.2's.
 */
public final class FireDraw {
    /** The instance: its centre from the camera (3 floats), its colour (RGBA8); bound by name to fire_cubes' inputs. */
    static final VertexFormat FORMAT = VertexFormat.builder().add("Center", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR).build();

    private static final int[] FACES = {0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3, 0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6};

    private static ShaderInstance colour, depth, over;
    // a frame's cubes waiting for the water, the glass and the clouds, and the matrices they are drawn with
    private static FireCubeSim.Batch waiting;
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static boolean broken;
    // the alpha was cleared for the fire alone (FrameCover), no smoke reads it later
    private static boolean own;
    // the frame before the fire, its alpha the cover of all that is see-through so far; the same after NTM's clouds
    private static final Copy FRAME = new Copy(), CLOUDS = new Copy();
    private static boolean cloudsCopied;
    // the instances' vertex array (the index buffer its own) and its index buffer
    private static int vao, indices;

    /** The stand's: the depth pass left out (what it costs: fire-dc-*nd, fire-lu-costnd). */
    static volatile boolean standNoDepth;

    private FireDraw() {
    }

    /** fire_cubes and fire_cubes_depth, 1.21.1's (26.2: its pipelines, VoxelFire.init). */
    static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "fire_cubes"), FORMAT),
                        s -> colour = s);
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "fire_cubes_depth"), FORMAT),
                        s -> depth = s);
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "fire_cubes_over"), FORMAT),
                        s -> over = s);
            } catch (Exception x) {
                over = null;
                GunFeel.LOGGER.warn("[fire] fire_cubes_over did not load, the fire is drawn before the water: {}", x.toString());
            }
        });
    }

    /** the level begins to be drawn */
    public static void begin() {
        waiting = null;
        cloudsCopied = false;
    }

    /**
     * Before NTM's clouds and the translucent terrain: whether the cubes wait for {@link #late}; if not, they are to be
     * drawn now. The stand's fire without depth does not wait: it shows what the depth is for.
     */
    static boolean defer(FireCubeSim.Batch b, Matrix4f view) {
        if (b.total() == 0 || colour == null || depth == null || over == null || broken || standNoDepth || !CoverDepths.on() || SmokeRender.slicesWanted())
            return false;
        own = false;
        try {
            CoverDepths.before();
            own = FrameCover.begin();
        } catch (RuntimeException | LinkageError x) {
            fail(x);
            return false;
        }
        VIEW.set(view);
        PROJECTION.set(RenderSystem.getProjectionMatrix());
        waiting = b;
        return true;
    }

    static boolean waits() {
        return waiting != null;
    }

    /** After NTM's clouds: their cover, and what was in the alpha before (the smoke's), kept apart from the water's. */
    public static void clouds() {
        if (waiting == null || own && !CoverDepths.clouded()) return;
        try {
            CLOUDS.take();
            cloudsCopied = true;
        } catch (RuntimeException | LinkageError x) {
            FireCubeSim.Batch b = waiting;
            fail(x);
            draw(b, VIEW);
        }
    }

    /** After water and glass, before the particles. */
    static void late() {
        FireCubeSim.Batch b = waiting;
        waiting = null;
        if (b == null) return;
        try {
            FRAME.take();
            over.setSampler("Now", main().getDepthTextureId());
            over.setSampler("Cloud", CoverDepths.cloudTexture(main().getDepthTextureId()));
            over.setSampler("Cover", FRAME.texture);
            over.setSampler("CloudCover", cloudsCopied ? CLOUDS.texture : FRAME.texture);
            over.safeGetUniform("Clouds").set(CoverDepths.clouded() ? 1F : 0F, cloudsCopied ? 1F : 0F);
            draw(b, VIEW, PROJECTION, over);
            if (own) FrameCover.end();
            else SmokeRender.fireDrawn(FRAME.texture);
        } catch (RuntimeException | LinkageError x) {
            fail(x);
        }
    }

    // the main frame's colour and alpha copied: they cannot be read while it is drawn into
    private static final class Copy {
        int texture, buffer, w, h;

        void take() {
            RenderTarget main = main();
            if (texture == 0 || w != main.width || h != main.height) {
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
            GlStateManager._disableScissorTest();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, buffer);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(false);
        }

        void close() {
            if (buffer != 0) GlStateManager._glDeleteFramebuffers(buffer);
            if (texture != 0) GlStateManager._deleteTexture(texture);
            texture = buffer = w = h = 0;
        }
    }

    private static RenderTarget main() {
        return Minecraft.getInstance().getMainRenderTarget();
    }

    private static void fail(Throwable x) {
        broken = true;
        waiting = null;
        GunFeel.LOGGER.error("[fire] could not be drawn after the water, from now on it is drawn before it", x);
        if (own) FrameCover.end();
        main().bindWrite(false);
    }

    /** the level is left */
    public static void leave() {
        FRAME.close();
        CLOUDS.close();
    }

    /** As 26.2's: a cube's 36 corners as indices into its first eight, the same 12 triangles in the same order. */
    static short[] indices() {
        short[] first = new short[8], out = new short[FACES.length];
        java.util.Arrays.fill(first, (short) -1);
        for (int v = 0; v < FACES.length; v++) if (first[FACES[v]] < 0) first[FACES[v]] = (short) v;
        for (int v = 0; v < FACES.length; v++) out[v] = first[FACES[v]];
        return out;
    }

    // the vertex array with its index buffer, made once
    private static void arrays() {
        if (vao != 0) return;
        vao = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindVertexArray(vao);
        indices = GlStateManager._glGenBuffers();
        short[] s = indices();
        ByteBuffer b = MemoryUtil.memAlloc(s.length * 2).order(ByteOrder.nativeOrder());
        try {
            for (short v : s) b.putShort(v);
            b.flip();
            GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, indices);
            GlStateManager._glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, b, GL15.GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(b);
        }
        GL20.glEnableVertexAttribArray(0);
        GL20.glEnableVertexAttribArray(1);
        GL33.glVertexAttribDivisor(0, 1);
        GL33.glVertexAttribDivisor(1, 1);
    }

    static void draw(FireCubeSim.Batch b, Matrix4f view) {
        if (b.total() == 0 || colour == null || depth == null) return;
        draw(b, view, RenderSystem.getProjectionMatrix(), colour);
    }

    // the colour with program {@code colour}: fire_cubes into the frame as it is, or fire_cubes_over ({@link #late})
    private static void draw(FireCubeSim.Batch b, Matrix4f view, Matrix4f projection, ShaderInstance colour) {
        RenderSystem.assertOnRenderThread();
        boolean late = colour == over;
        RenderTarget main = main();
        int before = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        arrays();
        // late: hidden by the opaque world only, whose depth is no more the frame's
        if (late) CoverDepths.bindBefore();
        else main.bindWrite(false);
        GlStateManager._glBindVertexArray(vao);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.colorMask(true, true, true, false);
        try {
            colour.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, projection, Minecraft.getInstance().getWindow());
            if (late) over.safeGetUniform("Times").set(1F);
            colour.apply();
            if (b.glow() > 0) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                cubes(b.buffer(), b.glowAt(), b.glow());
            }
            if (b.dark() > 0) {
                // its colour is not yet times its alpha: the blend does it, the share is in the alpha alone
                if (late) {
                    over.safeGetUniform("Times").set(0F);
                    colour.apply();
                }
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                cubes(b.buffer(), b.darkAt(), b.dark());
            }
            colour.clear();
            if (late) CoverDepths.leaveBefore();
            if (!standNoDepth) {
                RenderSystem.disableBlend();
                // late: the cover behind the cubes is behind them for whoever reads it next (the smoke): none, as when what is
                // behind them was not drawn at all
                RenderSystem.colorMask(false, false, false, late);
                RenderSystem.depthMask(true);
                depth.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, projection, Minecraft.getInstance().getWindow());
                depth.apply();
                if (b.glow() > 0) cubes(b.buffer(), b.glowAt(), b.glow());
                if (b.dark() > 0) cubes(b.buffer(), b.darkAt(), b.dark());
                depth.clear();
            }
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            // also the game's cache of the vertex array it bound last (BufferUploader)
            com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, before);
        }
    }

    // n cubes from byte {@code at} of the instance buffer, indexed (the attributes' places as ShaderInstance binds
    // the format's names: Center 0, Color 1)
    private static void cubes(int buffer, long at, int n) {
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, FireCubeSim.STRIDE, at);
        GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, FireCubeSim.STRIDE, at + 12);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL31.glDrawElementsInstanced(GL11.GL_TRIANGLES, 36, GL11.GL_UNSIGNED_SHORT, 0L, n);
    }
}
