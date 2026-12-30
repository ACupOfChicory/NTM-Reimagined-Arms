package acup.gunfeel;

import java.util.Optional;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The ribbons of the tracers, the GL-54's laser, its fragments and the rounds in water on 26.2, among water, glass,
 * NTM's clouds and the sky's (CoverOrder). The first pass is the game's queue, as it always was: with depth tested and
 * none written, before the translucent terrain. Its vertices are kept, and after the weather they are drawn once more
 * where they are nearer than what has come over them.
 *
 * Two depths tell that: the frame's when the queue is done (the translucent mobs and items the game drew before or
 * right after the ribbons are in it: a ribbon before them is not drawn twice) and the frame's after the weather. Water,
 * glass, particles and the sky's clouds write theirs; CrankShaft lays NTM's clouds and the mobs it takes later than the
 * first of the two and leaves the nearest one's depth in the frame.
 *
 * The smoke's slices (SmokeSlices) go the same way, before the ribbons and sorted far to near, as the queue sorts them:
 * the water and the glass behind them were seen through them.
 *
 * The first pass alone under the vanilla transparency chain and a shader pack (a target of its own for each layer,
 * another frame altogether), and once the second has failed. With a shader pack the queue's layer is another too
 * ({@link PackRibbons}).
 */
public final class RibbonPasses26 {
    static final BindGroupLayout DEPTHS = BindGroupLayout.builder().withSampler("Before").withSampler("Now").build();
    /** the game's debug_quads, but by the two depths instead of the depth test: the frame's depth is read, not attached */
    public static final RenderPipeline OVER = RenderPipeline.builder()
            .withLocation(id("pipeline/ribbons_over"))
            .withVertexShader("core/position_color")
            .withFragmentShader(id("core/ribbons_over"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withBindGroupLayout(DEPTHS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static boolean broken;
    // this frame: whether the ribbons are kept, those written so far (null: none), whether the first depth is copied
    private static boolean keeping, copied;
    // this frame: whether the ribbons go through the layer a shader pack knows
    private static boolean packed;
    private static ByteBufferBuilder bytes;
    private static BufferBuilder kept;
    // the smoke's slices likewise, and the room their order is sorted in
    private static ByteBufferBuilder smokeBytes, order;
    private static BufferBuilder smoke;

    private static GpuTexture before;
    private static GpuTextureView beforeView;
    private static GpuBuffer vertices, smokeVertices, smokeIndices;

    private RibbonPasses26() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    /** After the holes on glass and before the smoke, both at AfterWeather too: registered between them (GunFeelMod). */
    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> {
            e.registerPipeline(OVER);
            e.registerPipeline(PackRibbons.PIPELINE);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SubmitCustomGeometryEvent.class, e -> begin());
        // before the fire, which is drawn at the same event and writes depth
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.AfterTranslucentFeatures.class, e -> queueDone());
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.AfterWeather.class, RibbonPasses26::over);
    }

    private static void begin() {
        drop();
        boolean pack = acup.gunfeel.smoke.client.SmokeRender.irisPack();
        keeping = !broken && on(Minecraft.getInstance().gameRenderer.gameRenderState().useShaderTransparency(), pack);
        packed = pack && PackRibbons.known();
    }

    static boolean on(boolean chain, boolean shaderPack) {
        return !chain && !shaderPack;
    }

    /** the layer the ribbons go into the game's queue with, together with {@link #twice} */
    public static RenderType layer() {
        return packed ? PackRibbons.type() : RenderTypes.debugQuads();
    }

    /** ribbons for the game's queue ({@link #layer}), their vertices kept for the second pass as they are written */
    public static SubmitNodeCollector.CustomGeometryRenderer twice(SubmitNodeCollector.CustomGeometryRenderer ribbons) {
        if (packed) return (pose, vc) -> {
            VertexConsumer pack = new PackRibbons.Coloured(vc), overSmoke = acup.gunfeel.smoke.client.SmokeLights.ribbons();
            ribbons.render(pose, overSmoke == null ? pack : new Both(pack, overSmoke));
        };
        return (pose, vc) -> ribbons.render(pose, keeping ? new Both(vc, kept()) : vc);
    }

    /** the smoke's slices for the game's queue (debug_quads), kept likewise */
    public static SubmitNodeCollector.CustomGeometryRenderer smokeTwice(SubmitNodeCollector.CustomGeometryRenderer slices) {
        return (pose, vc) -> {
            if (keeping && smoke == null) {
                if (smokeBytes == null) smokeBytes = new ByteBufferBuilder(1 << 16);
                smoke = new BufferBuilder(smokeBytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
            }
            slices.render(pose, keeping ? new Both(vc, smoke) : vc);
        };
    }

    private static BufferBuilder kept() {
        if (kept == null) {
            if (bytes == null) bytes = new ByteBufferBuilder(1 << 16);
            kept = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }
        return kept;
    }

    // a frame that never came to its second pass, or whose ribbons broke off
    private static void drop() {
        keeping = copied = false;
        kept = smoke = null;
        if (bytes != null) bytes.discard();
        if (smokeBytes != null) smokeBytes.discard();
    }

    // a frame without ribbons and slices costs nothing
    private static void queueDone() {
        if (kept == null && smoke == null) return;
        try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture depth = main.getDepthTexture();
            if (depth == null) return;
            GpuFormat format = depth.getFormat();
            if (before == null || before.getWidth(0) != main.width || before.getHeight(0) != main.height || before.getFormat() != format) {
                if (beforeView != null) beforeView.close();
                if (before != null) before.close();
                beforeView = null;
                before = RenderSystem.getDevice().createTexture(() -> "Ribbons depth before water",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, format, main.width, main.height, 1, 1);
                beforeView = RenderSystem.getDevice().createTextureView(before);
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(depth, before, 0, 0, 0, 0, 0, main.width, main.height);
            copied = true;
        } catch (RuntimeException x) {
            fail(x);
        }
    }

    private static void over(RenderLevelStageEvent.AfterWeather e) {
        BufferBuilder ribbons = copied ? kept : null, slices = copied ? smoke : null;
        kept = smoke = null;
        keeping = copied = false;
        try {
            if (slices != null) try (MeshData mesh = slices.build()) {
                if (mesh != null) drawSmoke(mesh, e.getModelViewMatrix());
            }
            if (ribbons != null) try (MeshData mesh = ribbons.build()) {
                if (mesh != null) draw(mesh, e.getModelViewMatrix());
            }
        } catch (RuntimeException x) {
            fail(x);
        }
    }

    private static void draw(MeshData mesh, org.joml.Matrix4fc view) {
        if (resized()) return;
        int size = mesh.vertexBuffer().remaining(), count = mesh.drawState().indexCount();
        vertices = write(vertices, "Ribbon vertices", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var transforms = pass(vertices.slice(0, size), indices.getBuffer(count), indices.type(), count, view);
        SmokeFront.ribbons(vertices.slice(0, size), transforms, count);
    }

    private static void drawSmoke(MeshData mesh, org.joml.Matrix4fc view) {
        if (resized()) return;
        if (order == null) order = new ByteBufferBuilder(1 << 14);
        mesh.sortQuads(order, VertexSorting.DISTANCE_TO_ORIGIN);
        int size = mesh.vertexBuffer().remaining();
        smokeVertices = write(smokeVertices, "Smoke slices", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
        smokeIndices = write(smokeIndices, "Smoke slices' order", GpuBuffer.USAGE_INDEX, mesh.indexBuffer());
        pass(smokeVertices.slice(0, size), smokeIndices, mesh.drawState().indexType(), mesh.drawState().indexCount(), view);
    }

    // the window changed its size within the frame
    private static boolean resized() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        return main.width != before.getWidth(0) || main.height != before.getHeight(0);
    }

    // into the buffer, or into a new one when it is too small
    private static GpuBuffer write(GpuBuffer to, String name, int usage, java.nio.ByteBuffer data) {
        var device = RenderSystem.getDevice();
        int size = data.remaining();
        if (to == null || to.size() < size) {
            if (to != null) to.close();
            to = device.createBuffer(() -> name, usage | GpuBuffer.USAGE_COPY_DST, size * 3L / 2L);
        }
        device.createCommandEncoder().writeToBuffer(to.slice(0, size), data);
        return to;
    }

    private static GpuBufferSlice pass(GpuBufferSlice quads, GpuBuffer index, IndexType type, int count, org.joml.Matrix4fc view) {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        var transforms = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(view), new Vector4f(1F, 1F, 1F, 1F), new Vector3f(), new Matrix4f());
        var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Ribbons over what covered them", main.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(OVER);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.bindTexture("Before", beforeView, nearest);
            pass.bindTexture("Now", main.getDepthTextureView(), nearest);
            pass.setVertexBuffer(0, quads);
            pass.setIndexBuffer(index, type);
            pass.drawIndexed(count, 1, 0, 0, 0);
        }
        return transforms;
    }

    private static void fail(RuntimeException x) {
        broken = true;
        drop();
        GunFeel.LOGGER.warn("[tracers] the pass over water and glass failed, the tracers and the simple smoke are drawn once from now on", x);
    }

    /** the queue's consumer and the kept one, vertex by vertex */
    record Both(VertexConsumer queue, VertexConsumer kept) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            queue.addVertex(x, y, z);
            kept.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            queue.setColor(r, g, b, a);
            kept.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            queue.setColor(argb);
            kept.setColor(argb);
            return this;
        }

        // position and colour are all a ribbon has
        @Override
        public VertexConsumer setUv(float u, float v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            throw new UnsupportedOperationException();
        }
    }
}
