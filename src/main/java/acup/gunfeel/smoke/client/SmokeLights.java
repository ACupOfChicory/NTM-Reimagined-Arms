package acup.gunfeel.smoke.client;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.GunFeel;
import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * NTM's lights (the beams of lasers, tau and Tesla, the flares, a laser's muzzle flash) before the smoke, on 26.2.
 * The muzzle flashes of others' guns come from GpuFlashes when Flywheel draws them.
 * They are added to the frame and write no depth, so the smoke, laid over the finished frame, dimmed them by all the
 * smoke on the ray, that behind them too: a beam between the player and a cloud was lost in the cloud.
 *
 * A depth of theirs, as SmokeFront gives, would be wrong: a light hides nothing, and the smoke behind it would have a
 * hole in its shape. Instead their geometry is drawn once more right after the smoke is laid, and adds what the smoke
 * behind them took (light_over_smoke.fsh). The smoke before them dims them as before.
 *
 * Only in a frame the smoke is laid over by its depth and the frame's alpha (SmokeRender.waits) or over a shader pack's
 * finished picture: not with the vanilla transparency chain, nor with the smoke drawn as slices.
 *
 * Over a shader pack's picture two things more are drawn again, the smoke being laid later than ever. The ribbons (the
 * tracers and the laser, RibbonPasses26): SmokeFront's depth is of no use there. And the lights of the gun in the hand:
 * Iris draws the hand before its picture is finished, by a projection of its own.
 */
public final class SmokeLights {
    static final BindGroupLayout LAID = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeAtlas")
            .withSampler("SmokeFront")
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    static final BindGroupLayout LAID_PACK = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeAtlas")
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    static final BindGroupLayout LAID_HELD = BindGroupLayout.builder()
            .withUniform("SmokeInfo", UniformType.UNIFORM_BUFFER)
            .withSampler("SmokeFull")
            .withSampler("Depth0")
            .withSampler("Depth1")
            .build();
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("ntmgunfeel", "core/light_over_smoke");

    // what NTM's shaders do to the light, each a define of ours
    static final int TEXTURED = 1, LIGHTMAP = 2, FOG = 4, SIDED = 8, CULL = 16, TURNED = 32;
    // over a shader pack's picture; of those the hand's lights and the ribbons
    static final int PACK = 64, HELD = 128, SOLID = 256;
    /** a light's pipeline, and the two that draw it over a shader pack's picture: in the level, in the hand */
    static final Map<RenderPipeline, RenderPipeline> OVER_PACK = new IdentityHashMap<>(), IN_HAND = new IdentityHashMap<>();
    static final RenderPipeline BEAM = pipeline("beam", FOG), BEAM_CULL = pipeline("beam_cull", FOG | CULL), BEAM_NO_FOG = pipeline("beam_no_fog", 0),
            FLARE = pipeline("flare", TEXTURED | FOG), FLARE_NO_FOG = pipeline("flare_no_fog", TEXTURED | LIGHTMAP),
            FLARE_NO_FOG_CULL = pipeline("flare_no_fog_cull", TEXTURED | LIGHTMAP | CULL),
            FLASH = pipeline("flash", TEXTURED | LIGHTMAP | FOG | SIDED);
    /**
     * The same flash as Flywheel draws it (GpuFlashes): its shader turns the normal of a face seen from behind, the game's
     * does not, and so the two light such a face differently, up to two and a half times. Over the smoke it is to be as
     * bright as beside it.
     */
    static final RenderPipeline GPU_FLASH = pipeline("gpu_flash", TEXTURED | LIGHTMAP | FOG | SIDED | TURNED);
    /** NTM's pipelines of light by their location, and ours that draws the same light again */
    static final Map<String, RenderPipeline> AGAIN = Map.of(
            "minecraft:pipeline/ntm_beam_additive", BEAM,
            "minecraft:pipeline/ntm_beam_additive_cull", BEAM_CULL,
            "minecraft:pipeline/ntm_beam_additive_no_fog", BEAM_NO_FOG,
            "minecraft:pipeline/ntm_weapon_flash", FLARE,
            "minecraft:pipeline/ntm_particle_flash_no_fog", FLARE_NO_FOG,
            "minecraft:pipeline/ntm_particle_flash_no_fog_cull", FLARE_NO_FOG_CULL,
            "minecraft:pipeline/ntm_weapon_flash_lit", FLASH);
    static final RenderPipeline RIBBONS = made("ribbons", PACK | SOLID);

    private static RenderPipeline pipeline(String name, int how) {
        RenderPipeline p = made(name, how);
        OVER_PACK.put(p, made(name + "_pack", how | PACK));
        IN_HAND.put(p, made(name + "_held", how | PACK | HELD));
        return p;
    }

    private static RenderPipeline made(String name, int how) {
        var b = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("ntmgunfeel", "pipeline/light_over_smoke_" + name))
                .withVertexShader(SHADER)
                .withFragmentShader(SHADER)
                .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                .withBindGroupLayout((how & HELD) != 0 ? LAID_HELD : (how & PACK) != 0 ? LAID_PACK : LAID)
                .withColorTargetState(new ColorTargetState(Optional.of((how & SOLID) != 0 ? BlendFunction.TRANSLUCENT : BlendFunction.LIGHTNING), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
                .withCull((how & CULL) != 0)
                .withVertexBinding(0, (how & TEXTURED) != 0 ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if ((how & TEXTURED) != 0) b.withShaderDefine("TEXTURED").withBindGroupLayout(BindGroupLayouts.SAMPLER0);
        if ((how & LIGHTMAP) != 0) b.withShaderDefine("LIGHTMAP").withBindGroupLayout(BindGroupLayouts.SAMPLER2);
        if ((how & FOG) != 0) b.withShaderDefine("FOG").withBindGroupLayout(BindGroupLayouts.FOG);
        if ((how & SIDED) != 0) b.withShaderDefine("SIDED").withBindGroupLayout(BindGroupLayouts.LIGHTING);
        if ((how & TURNED) != 0) b.withShaderDefine("TURNED");
        if ((how & PACK) != 0) b.withShaderDefine("PACK");
        if ((how & HELD) != 0) b.withShaderDefine("HELD");
        if ((how & SOLID) != 0) b.withShaderDefine("SOLID");
        return b.build();
    }

    // the lights of one render type: this frame's vertices (null: none), and what holds them
    static final class Kept {
        final RenderType type;
        final RenderPipeline again;
        final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 13);
        BufferBuilder written;
        GpuBuffer vertices;
        // the hand's: what it was drawn by
        GpuBufferSlice projection;
        Matrix4f view;

        Kept(RenderType type, RenderPipeline again) {
            this.type = type;
            this.again = again;
        }

        BufferBuilder written() {
            if (written == null) written = new BufferBuilder(bytes, again.getPrimitiveTopology(), again.getVertexFormatBinding(0));
            return written;
        }

        void drop() {
            written = null;
            // discard() lets go only what was built: vertices of a frame never laid, or of a pack's shadow map, would
            // stay and be drawn in the place of the next ones
            bytes.build();
            bytes.discard();
        }
    }

    private record Light(RenderType type, RenderPipeline again) {
    }

    private static final Map<Light, Kept> KEPT = new LinkedHashMap<>(), KEPT_HAND = new LinkedHashMap<>();
    // a pipeline's answer from AGAIN, asked for each thing submitted; itself: not a light
    private static final Map<RenderPipeline, RenderPipeline> KNOWN = new IdentityHashMap<>();
    private static boolean keeping, broken;

    private SmokeLights() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> {
            AGAIN.values().forEach(e::registerPipeline);
            OVER_PACK.values().forEach(e::registerPipeline);
            IN_HAND.values().forEach(e::registerPipeline);
            e.registerPipeline(RIBBONS);
        });
        // the level's things are written after this event, the hand's and the screens' after the smoke is laid
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SubmitCustomGeometryEvent.class, e -> {
            drop();
            keeping = !broken && SmokeRender.mayWait();
        });
    }

    private static BufferBuilder written(RenderType type, RenderPipeline again) {
        return KEPT.computeIfAbsent(new Light(type, again), l -> new Kept(type, again)).written();
    }

    /** again() for what Flywheel draws in place of the game. */
    static RenderPipeline onGpu(RenderPipeline p) {
        RenderPipeline a = again(p);
        return a == FLASH ? GPU_FLASH : a;
    }

    static RenderPipeline again(RenderPipeline p) {
        RenderPipeline a = KNOWN.computeIfAbsent(p, k -> AGAIN.getOrDefault(k.getLocation().toString(), k));
        return a == p ? null : a;
    }

    /**
     * A thing for the game's queue: if it is a light, its vertices are kept too when smoke may be laid over it. They are
     * written by the thing itself, not by what the queue is given for it (NtmMeshHits), which would count them twice.
     */
    public static SubmitNodeCollector.CustomGeometryRenderer wrap(SubmitNodeCollector.CustomGeometryRenderer queued,
            SubmitNodeCollector.CustomGeometryRenderer thing, RenderType type) {
        if (broken) return queued;
        RenderPipeline again = again(type.pipeline());
        if (again == null) return queued;
        return (pose, vc) -> {
            queued.render(pose, vc);
            if (!keeping) return;
            try {
                if (SmokeRender.irisHand()) {
                    Kept k = KEPT_HAND.computeIfAbsent(new Light(type, again), l -> new Kept(type, IN_HAND.get(again)));
                    k.projection = RenderSystem.getProjectionMatrixBuffer();
                    k.view = RenderSystem.getModelViewMatrixCopy();
                    thing.render(pose, k.written());
                } else thing.render(pose, written(type, again));
            } catch (RuntimeException x) {
                fail(x);
            }
        };
    }

    /** Where a ribbon drawn now is written too, by the level's own places; null: it is not to be drawn again. Only with a shader pack. */
    public static VertexConsumer ribbons() {
        if (!keeping || !SmokeRender.irisPack() || SmokeRender.irisHand()) return null;
        return written(RenderTypes.debugQuads(), RIBBONS);
    }

    /** The smoke is laid: the lights over it. Before SmokeRender lets go of the frame's smoke info. */
    static void lay(Matrix4fc view, boolean overPack) {
        if (broken) return;
        try {
            // the system off: its class is not touched, NTM's classes in it may not be there
            if (Feature.GPU_FLASHES.on() && GpuFlashes.any()) GpuFlashes.write(Minecraft.getInstance().gameRenderer.mainCamera().position(),
                    type -> written(type, onGpu(type.pipeline())));
            GpuBufferSlice level = null;
            for (Kept k : KEPT.values()) {
                if (k.written == null) continue;
                if (level == null) level = transform(view);
                draw(k, overPack ? OVER_PACK.getOrDefault(k.again, k.again) : k.again, level);
            }
            if (overPack) for (Kept k : KEPT_HAND.values()) if (k.written != null) draw(k, k.again, transform(k.view));
        } catch (RuntimeException x) {
            fail(x);
        } finally {
            drop();
        }
    }

    private static GpuBufferSlice transform(Matrix4fc view) {
        return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(view), new Vector4f(1F, 1F, 1F, 1F), new Vector3f(), new Matrix4f());
    }

    private static void draw(Kept k, RenderPipeline by, GpuBufferSlice transforms) {
        try (MeshData mesh = k.written.build()) {
            if (mesh != null) draw(k, by, mesh, transforms);
        }
    }

    /**
     * The vertices as our pipeline reads them. With a shader pack on, Iris makes every BufferBuilder of the game's formats
     * write its own things after each vertex: read at our length, the quads are thrown about the screen.
     */
    static java.nio.ByteBuffer rows(java.nio.ByteBuffer data, VertexFormat written, VertexFormat read) {
        int from = written.getVertexSize(), to = read.getVertexSize();
        if (from == to) return data;
        for (var e : read.getElements()) {
            var is = written.contains(e.name()) ? written.getElement(e.name()) : null;
            if (is == null || is.offset() != e.offset() || is.format() != e.format()) throw new IllegalStateException(e.name() + " is not at its place in " + written);
        }
        int start = data.position(), n = data.remaining() / from;
        for (int i = 1; i < n; i++) data.put(start + i * to, data, start + i * from, to);
        return data.limit(start + n * to);
    }

    private static void draw(Kept k, RenderPipeline by, MeshData mesh, GpuBufferSlice transforms) {
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        java.nio.ByteBuffer data = rows(mesh.vertexBuffer(), mesh.drawState().format(), by.getVertexFormatBinding(0));
        int size = data.remaining(), count = mesh.drawState().indexCount();
        if (k.vertices == null || k.vertices.size() < size) {
            if (k.vertices != null) k.vertices.close();
            k.vertices = null;
            k.vertices = device.createBuffer(() -> "Lights over the smoke", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, size * 3L / 2L);
        }
        encoder.writeToBuffer(k.vertices.slice(0, size), data);
        var quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer index = quads.getBuffer(count);
        var textures = k.type.prepare().textures();
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass pass = encoder.createRenderPass(() -> "Lights over the smoke", main.getColorTextureView(), Optional.empty())) {
            SmokeRender.scissor(pass);
            pass.setPipeline(by);
            RenderSystem.bindDefaultUniforms(pass);
            if (k.projection != null) pass.setUniform("Projection", k.projection);
            pass.setUniform("DynamicTransforms", transforms);
            for (var t : textures) pass.bindTexture(t.name(), t.textureView(), t.sampler());
            SmokeRender.bindLaid(pass);
            pass.setVertexBuffer(0, k.vertices.slice(0, size));
            pass.setIndexBuffer(index, quads.type());
            pass.drawIndexed(count, 1, 0, 0, 0);
        }
    }

    // a frame over, laid or not
    static void drop() {
        keeping = false;
        for (Kept k : KEPT.values()) k.drop();
        for (Kept k : KEPT_HAND.values()) k.drop();
    }

    /** what they are drawn from, with the smoke's own; made again when a light needs it */
    static void release() {
        for (var kept : java.util.List.of(KEPT, KEPT_HAND)) {
            for (Kept k : kept.values()) {
                k.written = null;
                k.bytes.close();
                if (k.vertices != null) k.vertices.close();
            }
            kept.clear();
        }
        keeping = false;
    }

    private static void fail(RuntimeException x) {
        broken = true;
        drop();
        GunFeel.LOGGER.warn("[smoke] NTM's lights could not be drawn over the smoke, from now on the smoke lies over them", x);
    }
}
