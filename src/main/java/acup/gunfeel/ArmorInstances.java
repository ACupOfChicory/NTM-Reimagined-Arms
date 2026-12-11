package acup.gunfeel;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * NTM's suits (T-51, HEV and the rest ArmorWorldRenderer draws on a mob or a player) drawn by the GPU. NTM turns every
 * vertex of a suit's piece by the limb's matrix on the CPU each frame (GroupObject.emit, hbm$putPart): with a dozen
 * mobs in T-51 about 40% of the frame. Here each piece's mesh goes to the GPU once, as NTM emits it unmoved, and a frame
 * sends each piece's matrices, colour and light; one draw a piece for all who wear it (MixinBotSuitFit takes them from
 * ArmorWorldRenderer.limb). The picture is NTM's: its mesh and texture, vanilla's entity shader (cutout, both sides,
 * lit, fogged, NTM's render type's lightmap and overlay), CasingInstances' program (casing_instances.vsh) with its
 * culling off as NTM's ONE_SIDED_CUTOUT has it.
 *
 * <p>Drawn after the opaque features (RenderLevelStageEvent.AfterOpaqueFeatures, after NTM's casings). Not with a
 * shader pack (Iris draws into its own targets), not in the inventory's picture of the player, not for a piece another
 * mod's wrap changed the drawing of; off for
 * good, with one line in the log, should its shader not compile, three frames in a row not get drawn (the event not
 * after the submit) or the draw fail. The hits on the model are taken as before: where they are wanted the piece is
 * still submitted, only to be measured (NtmMeshHits.group), not drawn.
 */
public final class ArmorInstances {
    /** the stand's switch (ParticleStand's tune armor=0|1) */
    public static volatile boolean on = true;

    // a draw's instances: std140 slots of CasingPoses (mat4 pose, mat4 normal, vec4 colour, ivec4 light)
    static final int BATCH = 64, STRIDE = 160, BLOCK = BATCH * STRIDE;

    static final RenderPipeline PIPELINE = CasingInstances.PIPELINE.toBuilder().withLocation(Identifier.fromNamespaceAndPath("ntmgunfeel",
            "pipeline/armor_instances")).withCull(false).build();

    // a piece's mesh on the GPU
    private static final class Mesh {
        final int id;
        final GpuBuffer vb;
        final int indexCount;

        Mesh(int id, GpuBuffer vb, int indexCount) {
            this.id = id;
            this.vb = vb;
            this.indexCount = indexCount;
        }
    }

    /** NTM's models' pieces' meshes (null: that piece has none, NTM's way) */
    private static final Map<Object, Mesh[]> MESHES = new IdentityHashMap<>();
    /** the halves of a bent limb's piece (SuitBend's cuts, kept by group and plane) */
    private static final Map<com.hbm.render.loader.GroupObject, Mesh> HALVES = new IdentityHashMap<>();
    /** the measuring of a piece or a half (its group), one for all frames */
    private static final Map<com.hbm.render.loader.GroupObject, SubmitNodeCollector.CustomGeometryRenderer> MEASURES = new IdentityHashMap<>();
    private static final List<Mesh> ALL = new ArrayList<>();
    private static final Mesh NONE = new Mesh(-1, null, 0);

    // this frame's pieces: matrix (16), normal matrix (9); light, colour, mesh, render type
    private static float[] poses = new float[256 * 25];
    private static int[] lights = new int[256], colors = new int[256];
    private static Mesh[] meshes = new Mesh[256];
    private static RenderType[] types = new RenderType[256];
    private static int count;
    private static boolean failed, checked;
    private static int missed;

    // the frame's draw, kept between frames
    private static long[] order = new long[256];
    private static final Map<RenderType, Integer> TYPE_IDS = new IdentityHashMap<>();
    private static final List<RenderType> TYPE_LIST = new ArrayList<>();
    private static ByteBuffer staging;
    private static GpuBuffer params;
    private static Class<?> ntmRenderer;

    private ArmorInstances() {
    }

    /** the pipeline compiled with the game's */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent.class, e -> e.registerPipeline(PIPELINE));
    }

    /** a frame begins (RenderFrameEvent.Pre): what the last one took and did not draw is NTM's no more */
    public static void frame() {
        if (count > 0) {
            count = 0;
            if (++missed >= 3) off("the suits of three frames in a row were not drawn after the submit");
        } else missed = 0;
    }

    /**
     * Takes a suit's piece for the GPU's draw (the limb's matrix as it is now): false when it is to be drawn NTM's way
     * (off, a shader pack, another render type than NTM's one-sided cutout, a drawing not NTM's own, a piece of no mesh).
     */
    public static boolean take(PoseStack stack, RenderType type, com.hbm.render.loader.HFRWavefrontObject model, int group, int light, int color,
            SubmitNodeCollector.CustomGeometryRenderer renderer) {
        if (!on || failed || !Config.armorInstances) return false;
        try {
            return takeChecked(stack, type, model, group, light, color, renderer);
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    private static boolean takeChecked(PoseStack stack, RenderType type, com.hbm.render.loader.HFRWavefrontObject model, int group, int light,
            int color, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        if (!usable(type, renderer)) return false;
        Mesh mesh = mesh(model, group);
        if (mesh == null) return false;
        put(stack.last(), mesh, type, light, color);
        return true;
    }

    /**
     * Takes a bent limb's piece cut at the joint (SuitBend): {@code upper} in the limb's pose as it is now, {@code
     * lower} in it turned by {@code turn}; both or neither (false: drawn NTM's way, on the CPU). Two rigid halves,
     * nothing between them (the owner's, 12-11).
     */
    public static boolean takeHalves(PoseStack stack, RenderType type, com.hbm.render.loader.@org.jspecify.annotations.Nullable GroupObject upper,
            com.hbm.render.loader.@org.jspecify.annotations.Nullable GroupObject lower, boolean smoothing, org.joml.Matrix4fc turn, int light, int color,
            SubmitNodeCollector.CustomGeometryRenderer renderer) {
        if (!on || failed || !Config.armorInstances) return false;
        try {
            if (!usable(type, renderer)) return false;
            Mesh up = upper == null ? null : half(upper, smoothing), down = lower == null ? null : half(lower, smoothing);
            if (up == null && upper != null || down == null && lower != null) return false;
            if (up != null) put(stack.last(), up, type, light, color);
            if (down != null) {
                stack.pushPose();
                stack.mulPose(turn);
                put(stack.last(), down, type, light, color);
                stack.popPose();
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    // the render type and the drawing ours to take (NTM's own, its one-sided cutout, no shader pack, not a picture)
    private static boolean usable(RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        if (type.pipeline() != com.hbm.client.render.WorldRenderPipeline.ONE_SIDED_CUTOUT_PIPELINE || type.outputTarget() != OutputTarget.MAIN_TARGET
                || !ntm(renderer) || acup.gunfeel.smoke.client.SmokeRender.irisPack())
            return false;
        // a picture of its own (the inventory's player: PictureInPictureRenderer submits into its texture and draws it
        // at once, not where this draw is)
        if (RenderSystem.outputColorTextureOverride != null) return false;
        if (!checked) {
            checked = true;
            // the shader built (else the draw would be skipped and the suits gone)
            if (!RenderSystem.getDevice().precompilePipeline(PIPELINE).isValid()) {
                off("its shader did not compile");
                return false;
            }
        }
        return true;
    }

    // one piece of this frame: its pose and normal now, its light, colour, mesh and render type
    private static void put(PoseStack.Pose pose, Mesh mesh, RenderType type, int light, int color) {
        if (count == lights.length) grow();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int k = count * 25;
        m.get(poses, k);
        n.get(poses, k + 16);
        lights[count] = light;
        colors[count] = color;
        meshes[count] = mesh;
        types[count++] = type;
    }

    // NTM's own drawing of the piece (its lambda in ArmorWorldRenderer), not one another mod's wrap put in its place
    private static boolean ntm(SubmitNodeCollector.CustomGeometryRenderer renderer) {
        Class<?> c = renderer.getClass();
        if (c == ntmRenderer) return true;
        if (!c.getName().startsWith("com.hbm.client.render.ArmorWorldRenderer$$Lambda")) return false;
        ntmRenderer = c;
        return true;
    }

    /** where the hits on the model are wanted: the piece measured where NTM's drawing would have measured it, not drawn */
    public static SubmitNodeCollector.CustomGeometryRenderer measure(com.hbm.render.loader.HFRWavefrontObject model, int group) {
        return measure(model.groups[group]);
    }

    /** the same for a group of NTM's mesh or a half of one (SuitBend's cut, named as its group) */
    public static SubmitNodeCollector.CustomGeometryRenderer measure(com.hbm.render.loader.GroupObject g) {
        var m = MEASURES.get(g);
        if (m == null) {
            // NTM's renderPart: GroupObject.emit with the UV unscaled
            m = (pose, buffer) -> NtmMeshHits.group(g, pose, buffer, 1F, 1F, 0F, 0F);
            MEASURES.put(g, m);
        }
        return m;
    }

    private static void grow() {
        int n = lights.length * 2;
        poses = java.util.Arrays.copyOf(poses, n * 25);
        lights = java.util.Arrays.copyOf(lights, n);
        colors = java.util.Arrays.copyOf(colors, n);
        meshes = java.util.Arrays.copyOf(meshes, n);
        types = java.util.Arrays.copyOf(types, n);
    }

    // a piece of NTM's model as NTM emits it, unmoved, white, unlit: the shader moves, colours and lights it
    private static Mesh mesh(com.hbm.render.loader.HFRWavefrontObject model, int group) {
        Mesh[] pieces = MESHES.get(model);
        if (pieces == null) {
            pieces = new Mesh[model.groups.length];
            MESHES.put(model, pieces);
        }
        if (group < 0 || group >= pieces.length) return null;
        Mesh mesh = pieces[group];
        if (mesh == null) {
            mesh = build(model.groups[group].name, b -> model.renderPart(new PoseStack().last(), b, 0, -1, group));
            pieces[group] = mesh;
        }
        return mesh == NONE ? null : mesh;
    }

    // a half as NTM's renderPart would emit a whole group: GroupObject.emit, unmoved, white, unlit, the model's shading
    private static Mesh half(com.hbm.render.loader.GroupObject half, boolean smoothing) {
        Mesh mesh = HALVES.get(half);
        if (mesh == null) {
            mesh = build(half.name + " (half)", b -> half.emit(new PoseStack().last(), b, 0, -1, smoothing));
            HALVES.put(half, mesh);
        }
        return mesh == NONE ? null : mesh;
    }

    private static Mesh build(String name, java.util.function.Consumer<BufferBuilder> emit) {
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(65536)) {
            var builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
            emit.accept(builder);
            try (MeshData data = builder.build()) {
                if (data != null && data.drawState().primitiveTopology() == PrimitiveTopology.QUADS) {
                    var vb = RenderSystem.getDevice().createBuffer(() -> "NTM suit piece " + name, GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                    Mesh mesh = new Mesh(ALL.size(), vb, data.drawState().indexCount());
                    ALL.add(mesh);
                    return mesh;
                }
            }
        }
        return NONE;
    }

    /** the frame's suits, after the opaque features (after NTM's casings) */
    public static void draw(org.joml.Matrix4fc modelView) {
        if (count == 0) return;
        try {
            drawChecked(modelView);
        } catch (RuntimeException | LinkageError e) {
            off("the draw failed: " + e);
        } finally {
            count = 0;
            missed = 0;
            java.util.Arrays.fill(types, null);
            TYPE_IDS.clear();
            TYPE_LIST.clear();
        }
    }

    private static void drawChecked(org.joml.Matrix4fc modelView) {
        // the pieces by render type (texture) and mesh: type, mesh and piece in a long each, sorted
        if (order.length < count) order = new long[lights.length];
        for (int i = 0; i < count; i++) {
            Integer t = TYPE_IDS.get(types[i]);
            if (t == null) {
                t = TYPE_LIST.size();
                TYPE_IDS.put(types[i], t);
                TYPE_LIST.add(types[i]);
            }
            order[i] = (long) t << 44 | (long) meshes[i].id << 20 | i;
        }
        java.util.Arrays.sort(order, 0, count);
        var device = RenderSystem.getDevice();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        // the draws: each a run of one type and mesh, at most BATCH pieces, its slots from an aligned offset
        int length = 0, mostIndices = 0;
        for (int a = 0; a < count;) {
            int b = run(a);
            for (int first = a; first < b; first += BATCH) length = aligned(length + Math.min(BATCH, b - first) * STRIDE, alignment);
            mostIndices = Math.max(mostIndices, meshes[(int) (order[a] & 0xFFFFF)].indexCount);
            a = b;
        }
        length += BLOCK;
        if (staging == null || staging.capacity() < length) staging = ByteBuffer.allocateDirect(length).order(ByteOrder.nativeOrder());
        staging.clear();
        int offset = 0;
        for (int a = 0; a < count;) {
            int b = run(a);
            for (int first = a; first < b; first += BATCH) {
                int n = Math.min(BATCH, b - first);
                staging.position(offset);
                for (int q = 0; q < n; q++) put((int) (order[first + q] & 0xFFFFF));
                offset = aligned(offset + n * STRIDE, alignment);
            }
            a = b;
        }
        staging.position(0).limit(length);
        if (params == null || params.size() < length) {
            if (params != null) params.close();
            params = device.createBuffer(() -> "NTM suits' poses", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, length);
        }
        var encoder = device.createCommandEncoder();
        encoder.writeToBuffer(params.slice(0, length), staging);
        // the index buffer for the largest mesh got before the pass (it grows by being made anew)
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = indices.getBuffer(mostIndices);
        PreparedRenderType firstType = TYPE_LIST.get(0).prepare();
        var target = firstType.outputTarget().getRenderTarget();
        var color = RenderSystem.outputColorTextureOverride != null ? RenderSystem.outputColorTextureOverride : target.getColorTextureView();
        var depth = !target.useDepth ? null
                : RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView();
        var transforms = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(modelView), new Vector4f(1F, 1F, 1F, 1F), new Vector3f(),
                new Matrix4f());
        try (var pass = encoder.createRenderPass(() -> "NTM suits, instanced", color, java.util.Optional.empty(), depth, java.util.OptionalDouble.empty())) {
            int type = -1;
            offset = 0;
            for (int a = 0; a < count;) {
                int b = run(a), t = (int) (order[a] >>> 44);
                Mesh mesh = meshes[(int) (order[a] & 0xFFFFF)];
                if (t != type) {
                    PreparedRenderType pr = t == 0 ? firstType : TYPE_LIST.get(t).prepare();
                    pass.setPipeline(PIPELINE);
                    var scissor = pr.scissorState();
                    if (scissor.enabled()) pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
                    else pass.disableScissor();
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DynamicTransforms", transforms);
                    for (var tex : pr.textures()) pass.bindTexture(tex.name(), tex.textureView(), tex.sampler());
                    pass.setIndexBuffer(indexBuffer, indices.type());
                    type = t;
                }
                pass.setVertexBuffer(0, mesh.vb.slice());
                for (int first = a; first < b; first += BATCH) {
                    int n = Math.min(BATCH, b - first);
                    pass.setUniform("CasingPoses", params.slice(offset, BLOCK));
                    pass.drawIndexed(mesh.indexCount, n, 0, 0, 0);
                    offset = aligned(offset + n * STRIDE, alignment);
                }
                a = b;
            }
        }
    }

    // the end of the run of one type and mesh from a
    private static int run(int a) {
        long key = order[a] >>> 20;
        int b = a + 1;
        while (b < count && order[b] >>> 20 == key) b++;
        return b;
    }

    static int aligned(int value, int alignment) {
        return (value + alignment - 1) / alignment * alignment;
    }

    // one slot (std140: mat4 pose, mat4 normal, vec4 colour, ivec4 light), as CasingBatches lays it
    private static void put(int i) {
        int k = i * 25;
        for (int c = 0; c < 16; c++) staging.putFloat(poses[k + c]);
        for (int col = 0; col < 3; col++)
            staging.putFloat(poses[k + 16 + col * 3]).putFloat(poses[k + 17 + col * 3]).putFloat(poses[k + 18 + col * 3]).putFloat(0F);
        staging.putFloat(0F).putFloat(0F).putFloat(0F).putFloat(1F);
        int argb = colors[i];
        staging.putFloat((argb >> 16 & 255) / 255F).putFloat((argb >> 8 & 255) / 255F).putFloat((argb & 255) / 255F).putFloat((argb >>> 24) / 255F);
        int light = lights[i];
        staging.putInt(light & 0xFFFF).putInt(light >>> 16 & 0xFFFF).putInt(0).putInt(0);
    }

    private static void off(String why) {
        if (failed) return;
        failed = true;
        count = 0;
        GunFeel.LOGGER.info("[suits] drawn by the GPU no more, NTM draws them: {}", why);
    }

    /** the meshes and the poses' buffer let go (the level left; a resource reload's new models make their own) */
    public static void leave() {
        for (Mesh m : ALL) m.vb.close();
        ALL.clear();
        MESHES.clear();
        HALVES.clear();
        MEASURES.clear();
        if (params != null) params.close();
        params = null;
        staging = null;
        count = 0;
        missed = 0;
        java.util.Arrays.fill(types, null);
    }
}
