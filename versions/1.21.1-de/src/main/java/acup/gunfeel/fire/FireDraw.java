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
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "fire_cubes"), FORMAT),
                        s -> colour = s);
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "fire_cubes_depth"), FORMAT),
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

    static void draw(FireCubeSim.Batch b, Matrix4f view) {
        if (b.total() == 0 || colour == null || depth == null) return;
        RenderSystem.assertOnRenderThread();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int before = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        arrays();
        main.bindWrite(false);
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
