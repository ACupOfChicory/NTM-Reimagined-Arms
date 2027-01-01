package acup.ntmarms.fire;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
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
 * leaves it out), no colour. 26.2's reversed depth (GREATER_THAN_OR_EQUAL) is LEQUAL here. Over a shader pack's picture as
 * 26.2's ({@link #keepDepth}, {@link #overPack}).
 */
final class FireDraw {
    /** The instance: its centre from the camera (3 floats), its colour (RGBA8); bound by name to fire_cubes' inputs. */
    static final VertexFormat FORMAT = VertexFormat.builder().add("Center", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR).build();

    private static final int[] FACES = {0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3, 0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6};

    private static ShaderInstance colour, depth;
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
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmarms", "fire_cubes"), FORMAT),
                        s -> colour = s);
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmarms", "fire_cubes_depth"), FORMAT),
                        s -> depth = s);
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
        });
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

    // with a shader pack: the depth the cubes are drawn by, a framebuffer with it and the frame's colour, the two passes that
    // write it (fire_over_pack.fsh) and their vertex array, which has nothing in it
    private static int packDepth, packBuffer, packW, packH, copyAll, copyHand, empty;

    /** With a shader pack, where the cubes are drawn without one: the world's depth as it is, before the translucent terrain. */
    static boolean keepDepth() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (packDepth == 0 || packW != main.width || packH != main.height) {
            int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            if (packDepth != 0) GL11.glDeleteTextures(packDepth);
            packDepth = GL11.glGenTextures();
            packW = main.width;
            packH = main.height;
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, packDepth);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, packW, packH, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
        }
        if (copyAll == 0) {
            try {
                copyAll = acup.ntmarms.smoke.client.SmokeRender.screenProgram("fire_over_pack", "DEPTH_FORWARD");
                copyHand = acup.ntmarms.smoke.client.SmokeRender.screenProgram("fire_over_pack", "DEPTH_FORWARD HAND_ONLY");
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
        }
        write(copyAll, main);
        return true;
    }

    // The frame's depth, or the hand's part of it, into ours. Past the game's own record of the GL's state, and all put
    // back: amid a pack's level Iris holds the masks by that record
    private static void write(int program, RenderTarget main) {
        int by = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), array = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING), func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), test = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE),
                scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] view = new int[4], mask = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, view);
        GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, mask);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), sampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        try {
            if (empty == 0) empty = GL30.glGenVertexArrays();
            if (packBuffer == 0) packBuffer = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, packBuffer);
            // each time: after a resize both are others, and may have the old ones' numbers
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, main.getColorTextureId(), 0);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, packDepth, 0);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("the fire's framebuffer is incomplete: " + status);
            GL11.glViewport(0, 0, packW, packH);
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL33.glBindSampler(0, 0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, main.getDepthTextureId());
            GL20.glUseProgram(program);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "Depth"), 0);
            GL30.glBindVertexArray(empty);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } finally {
            GL30.glBindVertexArray(array);
            GL20.glUseProgram(by);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL33.glBindSampler(0, sampler);
            GL13.glActiveTexture(unit);
            set(GL11.GL_SCISSOR_TEST, scissor);
            set(GL11.GL_CULL_FACE, cull);
            set(GL11.GL_DEPTH_TEST, test);
            GL11.glDepthFunc(func);
            GL11.glDepthMask(depthMask);
            GL11.glColorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
            GL11.glViewport(view[0], view[1], view[2], view[3]);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    private static void set(int what, boolean on) {
        if (on) GL11.glEnable(what);
        else GL11.glDisable(what);
    }

    /** The cubes over the pack's picture. Returns the depth texture they were drawn by, theirs and the hand's in it. */
    static int overPack(FireCubeSim.Batch b, Matrix4f view, Matrix4f projection) {
        write(copyHand, Minecraft.getInstance().getMainRenderTarget());
        draw(b, view, projection, packBuffer);
        return packDepth;
    }

    /** Leaving a world. */
    static void release() {
        if (packBuffer != 0) GL30.glDeleteFramebuffers(packBuffer);
        if (packDepth != 0) GL11.glDeleteTextures(packDepth);
        packBuffer = packDepth = 0;
    }

    static void draw(FireCubeSim.Batch b, Matrix4f view) {
        draw(b, view, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getMainRenderTarget().frameBufferId);
    }

    private static void draw(FireCubeSim.Batch b, Matrix4f view, Matrix4f projection, int into) {
        if (b.total() == 0 || colour == null || depth == null) return;
        RenderSystem.assertOnRenderThread();
        int before = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        arrays();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, into);
        GlStateManager._glBindVertexArray(vao);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.colorMask(true, true, true, false);
        try {
            colour.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, projection, Minecraft.getInstance().getWindow());
            colour.apply();
            if (b.glow() > 0) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                cubes(b.buffer(), b.glowAt(), b.glow());
            }
            if (b.dark() > 0) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                cubes(b.buffer(), b.darkAt(), b.dark());
            }
            colour.clear();
            if (!standNoDepth) {
                RenderSystem.disableBlend();
                RenderSystem.colorMask(false, false, false, false);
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
