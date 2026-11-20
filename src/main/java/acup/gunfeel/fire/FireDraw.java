package acup.gunfeel.fire;

import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * The cubes' draw: one instanced draw of a frame's {@link FireCubeSim.Batch} (fire_cubes: each instance a cube of 36
 * vertices, the back faces culled), no sorting. First the stronger cubes' depth put back 1.5 blocks ({@link #BACK}): a
 * dense fire hides the fire further behind it, its own cubes, one behind another, still all add up (the owner 11-20: a
 * far fire was seen through a near one). Then the colour, its depth not written: the glowing ones premultiplied (source
 * + frame times one less its alpha): with alpha 0, in the dark, added to the frame; by day laid over it. Black fire's
 * laid over it by their alpha. Then the cubes' own depth ({@link #DEPTH}), so that translucent things drawn
 * after the fire are hidden behind it (the owner 11-20: under CrankShaft a slime's outer layer, drawn late in its OIT,
 * was seen through the fire however far behind it). The depth passes draw no colour; the one before it only
 * cubes of some strength (fire_cubes_back.fsh), the one after it all but those nearly out (fire_cubes_depth.fsh): a
 * bright pixel of the fire at night is many faint cubes.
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

    static final RenderPipeline DEPTH = GLOW.toBuilder().withLocation(id("pipeline/fire_cubes_depth")).withFragmentShader(id("core/fire_cubes_depth"))
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true)).build();

    static final RenderPipeline BACK = DEPTH.toBuilder().withLocation(id("pipeline/fire_cubes_back")).withVertexShader(id("core/fire_cubes_back"))
            .withFragmentShader(id("core/fire_cubes_back")).build();

    /** The stand's: the depth passes left out (what they cost: fire-dc-*nd, fire-lu-costnd). */
    static volatile boolean standNoDepth;

    private FireDraw() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    static void draw(FireCubeSim.Batch b, Matrix4f view) {
        if (b.total() == 0) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.getDepthTextureView() == null) return;
        var transforms = RenderSystem.getDynamicUniforms().writeTransform(view);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "NTM fire cubes", main.getColorTextureView(),
                Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
            if (!standNoDepth) depth(pass, BACK, b, transforms);
            if (b.glow() > 0) {
                pass.setPipeline(GLOW);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, b.buffer().slice(b.glowAt(), (long) b.glow() * FireCubeSim.STRIDE));
                pass.draw(36, b.glow(), 0, 0);
            }
            if (b.dark() > 0) {
                pass.setPipeline(DARK);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, b.buffer().slice(b.darkAt(), (long) b.dark() * FireCubeSim.STRIDE));
                pass.draw(36, b.dark(), 0, 0);
            }
            if (!standNoDepth) depth(pass, DEPTH, b, transforms);
        }
    }

    // the cubes' depth, glowing and black, by a depth pipeline (BACK, DEPTH)
    private static void depth(RenderPass pass, RenderPipeline pipeline, FireCubeSim.Batch b, com.mojang.blaze3d.buffers.GpuBufferSlice transforms) {
        pass.setPipeline(pipeline);
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transforms);
        if (b.glow() > 0) {
            pass.setVertexBuffer(0, b.buffer().slice(b.glowAt(), (long) b.glow() * FireCubeSim.STRIDE));
            pass.draw(36, b.glow(), 0, 0);
        }
        if (b.dark() > 0) {
            pass.setVertexBuffer(0, b.buffer().slice(b.darkAt(), (long) b.dark() * FireCubeSim.STRIDE));
            pass.draw(36, b.dark(), 0, 0);
        }
    }
}
