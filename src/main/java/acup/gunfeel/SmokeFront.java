package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import acup.gunfeel.smoke.client.SmokeRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What is drawn before the smoke and writes no depth (the ribbons of the tracers, the laser, the fragments and the
 * rounds in water, and the holes on glass) gives it its depth here, on 26.2. The smoke goes by the frame's depth
 * (SmokeRender.afterWeather): what has none in it is taken for a part of what is behind it, and the smoke between the
 * two lay over it. Clear glass is drawn with the opaque world and has no depth in its see-through part, so a hole on a
 * window was lost in the smoke behind the window.
 *
 * Their depth alone is drawn, once more by the vertices they were drawn by, after all of them and right before the
 * smoke. A pixel has one depth: where something see-through is behind them too, theirs goes in only where most of the
 * cover is their own (CoverOrder.leads). A frame without smoke, or without any of them, costs nothing and is the same.
 */
public final class SmokeFront {
    static final BindGroupLayout DEPTHS = BindGroupLayout.builder().withSampler("Opaque").withSampler("Now").withSampler("Frame").build();
    private static final Identifier SHADER = id("core/smoke_front");

    /** the ribbons (RibbonPasses26) */
    public static final RenderPipeline RIBBONS = depthAlone(RenderPipeline.builder()
            .withLocation(id("pipeline/smoke_front_ribbons"))
            .withVertexShader("core/position_color")
            .withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withBindGroupLayout(DEPTHS)
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS), 0F, 0F).build();
    /** the holes on glass, as HoleRender's two draw them */
    public static final RenderPipeline HOLES = holes("pipeline/smoke_front_holes", false);
    public static final RenderPipeline HOLES_CULL = holes("pipeline/smoke_front_holes_cull", true);

    private record Hole(PreparedRenderType type, PrimitiveTopology topology, GpuBuffer vertices, int first, int count) {
    }

    private static final List<Hole> HELD = new ArrayList<>();
    private static GpuBufferSlice ribbons, transforms;
    private static int ribbonIndices;
    private static boolean broken;

    private SmokeFront() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    // no colour is written: the frame's is bound all the same, a framebuffer without one is not complete everywhere
    private static RenderPipeline.Builder depthAlone(RenderPipeline.Builder b, float biasScale, float biasConstant) {
        return b.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, biasScale, biasConstant));
    }

    private static RenderPipeline holes(String location, boolean cull) {
        return depthAlone(HoleRender.builder(cull)
                .withLocation(id(location))
                .withFragmentShader(SHADER)
                .withShaderDefine("HOLE")
                .withBindGroupLayout(DEPTHS), HoleRender.BIAS_SCALE, HoleRender.BIAS_CONSTANT).build();
    }

    /** After the holes and the ribbons and before the smoke, all at AfterWeather: registered between them (GunFeelMod). */
    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(RIBBONS);
            e.registerPipeline(HOLES);
            e.registerPipeline(HOLES_CULL);
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.AfterWeather.class, e -> give());
    }

    private static boolean asked() {
        return !broken && SmokeRender.waits();
    }

    /** a hole on glass drawn just now, by this frame's buffers; first and count are indices */
    static void hole(PreparedRenderType type, PrimitiveTopology topology, GpuBuffer vertices, int first, int count) {
        if ((type.pipeline() == HoleRender.PIPELINE || type.pipeline() == HoleRender.PIPELINE_CULL) && asked())
            HELD.add(new Hole(type, topology, vertices, first, count));
    }

    /** the frame's ribbons drawn just now, all in one mesh of quads */
    static void ribbons(GpuBufferSlice vertices, GpuBufferSlice dynamicTransforms, int indices) {
        if (!asked()) return;
        ribbons = vertices;
        transforms = dynamicTransforms;
        ribbonIndices = indices;
    }

    private static void give() {
        if (HELD.isEmpty() && ribbons == null) return;
        try {
            if (asked()) draw();
        } catch (RuntimeException x) {
            broken = true;
            GunFeel.LOGGER.warn("[smoke] the depth of what is before the smoke failed, from now on the smoke lies over it", x);
        } finally {
            HELD.clear();
            ribbons = transforms = null;
        }
    }

    private static void draw() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        // read in the pass and bound in it: copies of both
        SmokeRender.copyNow();
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        // the index buffers got before the pass: they grow by being made anew
        int most = ribbons == null ? 0 : ribbonIndices;
        for (Hole h : HELD) {
            if (h.topology != PrimitiveTopology.QUADS) throw new IllegalStateException("holes of " + h.topology);
            most = Math.max(most, h.first + h.count);
        }
        var quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer index = quads.getBuffer(most);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "What is before the smoke",
                main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
            // the copies are only of the part of the screen the smoke can colour
            SmokeRender.scissor(pass);
            for (Hole h : HELD) {
                pass.setPipeline(h.type.pipeline() == HoleRender.PIPELINE_CULL ? HOLES_CULL : HOLES);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", h.type.dynamicTransforms());
                for (var t : h.type.textures()) pass.bindTexture(t.name(), t.textureView(), t.sampler());
                bind(pass, nearest);
                pass.setVertexBuffer(0, h.vertices.slice());
                pass.setIndexBuffer(index, quads.type());
                pass.drawIndexed(h.count, 1, h.first, 0, 0);
            }
            if (ribbons == null) return;
            pass.setPipeline(RIBBONS);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            bind(pass, nearest);
            pass.setVertexBuffer(0, ribbons);
            pass.setIndexBuffer(index, quads.type());
            pass.drawIndexed(ribbonIndices, 1, 0, 0, 0);
        }
    }

    private static void bind(RenderPass pass, GpuSampler nearest) {
        pass.bindTexture("Opaque", SmokeRender.opaqueDepth(), nearest);
        pass.bindTexture("Now", SmokeRender.depthNow(), nearest);
        pass.bindTexture("Frame", SmokeRender.frameNow(), nearest);
    }
}
