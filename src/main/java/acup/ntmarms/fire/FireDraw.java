package acup.ntmarms.fire;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * The cubes' draw: one instanced draw of a frame's {@link FireCubeSim.Batch} (fire_cubes: each instance a cube of 36
 * vertices, indexed into its eight corners ({@link #indices()}), the back faces culled), no sorting. The colour, its depth not written (a far fire is seen through a near
 * one: its depth put back before the colour, to hide it, cost a fire's draw again, the owner 11-20 would have it only
 * free): the glowing ones premultiplied (source + frame times one less its alpha): with alpha 0, in the dark, added to
 * the frame; by day laid over it. Black fire's laid over it by their alpha. Then the cubes' own depth
 * ({@link #DEPTH}), so that translucent things drawn after the fire are hidden behind it (the owner 11-20: under
 * CrankShaft a slime's outer layer, drawn late in its OIT, was seen through the fire however far behind it); no
 * colour, all cubes but those nearly out (left out whole in fire_cubes_depth.vsh, which keeps the early depth test): a
 * bright pixel of the fire at night is many faint cubes.
 * <p>With an Iris shader pack the cubes go over its finished picture ({@link #overPack}), as the smoke does, by a depth of
 * their own: the world's where they are drawn without a pack ({@link #keepDepth}), and the hand's, which Iris draws with the
 * level. What is translucent (water, glass) does not hide them.
 */
final class FireDraw {
    static final VertexFormat FORMAT = VertexFormat.builder(1).addAttribute("Center", GpuFormat.RGB32_FLOAT).addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .build();
    static final RenderPipeline GLOW = RenderPipeline.builder().withLocation(id("pipeline/fire_cubes")).withVertexShader(id("core/fire_cubes"))
            .withFragmentShader(id("core/fire_cubes")).withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM,
                    ColorTargetState.WRITE_COLOR))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).withCull(true).withVertexBinding(0, FORMAT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    static final RenderPipeline DARK = GLOW.toBuilder().withLocation(id("pipeline/fire_cubes_dark"))
            .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR)).build();

    static final RenderPipeline DEPTH = GLOW.toBuilder().withLocation(id("pipeline/fire_cubes_depth")).withVertexShader(id("core/fire_cubes_depth"))
            .withFragmentShader(id("core/fire_cubes_depth"))
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true)).build();

    private static final BindGroupLayout ONE_DEPTH = BindGroupLayout.builder().withSampler("Depth").build();
    static final RenderPipeline HAND = RenderPipeline.builder().withLocation(id("pipeline/fire_over_pack_hand")).withVertexShader("core/screenquad")
            .withFragmentShader(id("core/fire_over_pack")).withShaderDefine("HAND_ONLY").withBindGroupLayout(ONE_DEPTH)
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true)).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();

    /**
     * A cube's 36 corners (fire_cubes.vsh's FACES, as gl_VertexID) as indices into its first eight: each the first of its
     * corner's ids, so the shader makes the same 12 triangles in the same order, a corner's work done once and kept by
     * the GPU instead of up to six times.
     */
    private static final int[] FACES = {0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3, 0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6};
    private static GpuBuffer indices;

    static short[] indices() {
        short[] first = new short[8], out = new short[FACES.length];
        java.util.Arrays.fill(first, (short) -1);
        for (int v = 0; v < FACES.length; v++) if (first[FACES[v]] < 0) first[FACES[v]] = (short) v;
        for (int v = 0; v < FACES.length; v++) out[v] = first[FACES[v]];
        return out;
    }

    private static GpuBuffer indexBuffer() {
        if (indices == null) {
            short[] s = indices();
            ByteBuffer b = MemoryUtil.memAlloc(s.length * 2).order(ByteOrder.nativeOrder());
            try {
                for (short v : s) b.putShort(v);
                b.flip();
                indices = RenderSystem.getDevice().createBuffer(() -> "NTM fire cube indices", GpuBuffer.USAGE_INDEX, b);
            } finally {
                MemoryUtil.memFree(b);
            }
        }
        return indices;
    }

    /** The stand's: the depth pass left out (what it costs: fire-dc-*nd, fire-lu-costnd). */
    static volatile boolean standNoDepth;

    private FireDraw() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmarms", path);
    }

    // with a shader pack: the depth the cubes are drawn by
    private static GpuTexture packDepth;
    private static GpuTextureView packDepthView;

    /** With a shader pack, where the cubes are drawn without one: the world's depth as it is, before the translucent terrain. */
    static boolean keepDepth() {
        GpuTexture now = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture();
        if (now == null) return false;
        int w = now.getWidth(0), h = now.getHeight(0);
        if (packDepth == null || packDepth.getWidth(0) != w || packDepth.getHeight(0) != h || packDepth.getFormat() != now.getFormat()) {
            release();
            packDepth = RenderSystem.getDevice().createTexture(() -> "NTM fire's depth", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                    now.getFormat(), w, h, 1, 1);
            packDepthView = RenderSystem.getDevice().createTextureView(packDepth);
        }
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(now, packDepth, 0, 0, 0, 0, 0, w, h);
        return true;
    }

    /** The cubes over the pack's picture. Returns the depth they were drawn by, theirs and the hand's in it. */
    static GpuTextureView overPack(FireCubeSim.Batch b, Matrix4f view) {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "NTM fire: the hand", main.getColorTextureView(),
                Optional.empty(), packDepthView, OptionalDouble.empty())) {
            pass.setPipeline(HAND);
            pass.bindTexture("Depth", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
        draw(b, view, packDepthView);
        return packDepthView;
    }

    /** Leaving a world, or a screen of another size. */
    static void release() {
        if (packDepthView != null) packDepthView.close();
        if (packDepth != null) packDepth.close();
        packDepthView = null;
        packDepth = null;
    }

    static void draw(FireCubeSim.Batch b, Matrix4f view) {
        draw(b, view, Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView());
    }

    private static void draw(FireCubeSim.Batch b, Matrix4f view, GpuTextureView depth) {
        if (b.total() == 0 || depth == null) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        var transforms = RenderSystem.getDynamicUniforms().writeTransform(view);
        // made before the pass: its upload is a copy, which may not be recorded inside a render pass
        GpuBuffer index = indexBuffer();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "NTM fire cubes", main.getColorTextureView(),
                Optional.empty(), depth, OptionalDouble.empty())) {
            if (b.glow() > 0) {
                pass.setPipeline(GLOW);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, b.buffer().slice(b.glowAt(), (long) b.glow() * FireCubeSim.STRIDE));
                cubes(pass, index, b.glow());
            }
            if (b.dark() > 0) {
                pass.setPipeline(DARK);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, b.buffer().slice(b.darkAt(), (long) b.dark() * FireCubeSim.STRIDE));
                cubes(pass, index, b.dark());
            }
            if (!standNoDepth) depth(pass, DEPTH, index, b, transforms);
        }
    }

    // the cubes' depth, glowing and black (DEPTH)
    private static void depth(RenderPass pass, RenderPipeline pipeline, GpuBuffer index, FireCubeSim.Batch b, com.mojang.blaze3d.buffers.GpuBufferSlice transforms) {
        pass.setPipeline(pipeline);
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        if (b.glow() > 0) {
            pass.setVertexBuffer(0, b.buffer().slice(b.glowAt(), (long) b.glow() * FireCubeSim.STRIDE));
            cubes(pass, index, b.glow());
        }
        if (b.dark() > 0) {
            pass.setVertexBuffer(0, b.buffer().slice(b.darkAt(), (long) b.dark() * FireCubeSim.STRIDE));
            cubes(pass, index, b.dark());
        }
    }

    // n cubes, indexed
    private static void cubes(RenderPass pass, GpuBuffer index, int n) {
        pass.setIndexBuffer(index, IndexType.SHORT);
        pass.drawIndexed(36, n, 0, 0, 0);
    }
}
