package acup.ntmarms;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 1.21.1-de's copy of the shared ArmorInstances (26.2's): NTM's suits (ArmorWorldRenderer's pieces on a mob or a
 * player) drawn by the GPU, one draw a piece for all who wear it, as there: MixinBotSuitFit takes them from
 * ArmorWorldRenderer.limb, the hits on the model are measured as before (NtmMeshHits.group). 1.21.1's own: the program
 * is CasingInstances' (casing_instances.json: the same slots), its culling and texture the render type's own (DE's
 * one-sided cutout, set by setupRenderState); a piece's mesh kept by RenderPort1211.keep, the slots in a params buffer
 * of the port's, the draw by RenderPort1211.ownInstanced. DE draws a mob's suit into the level's entity buffers, ended
 * before AFTER_ENTITIES: the frame's suits are drawn there, with the view NTM's draw took. Pieces are taken only in the
 * level's entity pass (from AFTER_CUTOUT_BLOCKS to AFTER_ENTITIES): the inventory's picture of the player is drawn
 * NTM's way. The guns in others' hands go with them (MixinHeldGuns; 26.2: Flywheel's). Not with a shader pack; off for good, with one line in the log, should the program not load, three frames
 * in a row not get drawn or the draw fail.
 */
public final class ArmorInstances {
    /** the stand's switch (ParticleStand's tune armor=0|1) */
    public static volatile boolean on = true, gunsOn = true;

    // a draw's instances: std140 slots of CasingPoses (mat4 pose, mat4 normal, vec4 colour, ivec4 light)
    static final int BATCH = 64, STRIDE = 160, BLOCK = BATCH * STRIDE;

    // a piece's mesh kept by the port
    private static final class Mesh {
        final int id;
        final int handle;
        final int indexCount;

        Mesh(int id, int handle, int indexCount) {
            this.id = id;
            this.handle = handle;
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
    private static final Mesh NONE = new Mesh(-1, 0, 0);

    // this frame's pieces: matrix (16), normal matrix (9); light, colour, mesh, render type
    private static float[] poses = new float[256 * 25];
    private static int[] lights = new int[256], colors = new int[256];
    private static Mesh[] meshes = new Mesh[256];
    private static RenderType[] types = new RenderType[256];
    // a piece's place in its gun: faces of two parts may lie in one plane, the later drawn is seen, as DE draws them
    private static byte[] ranks = new byte[256];
    private static int count, rank;
    private static boolean failed, inLevel;
    private static int missed;

    // the frame's draw, kept between frames
    private static long[] order = new long[256];
    private static final Map<RenderType, Integer> TYPE_IDS = new IdentityHashMap<>();
    private static final List<RenderType> TYPE_LIST = new ArrayList<>();
    private static ByteBuffer staging;
    private static int params;
    private static Class<?> ntmRenderer;
    private static final Matrix4f VIEW = new Matrix4f(), TURN = new Matrix4f();

    private ArmorInstances() {
    }

    /** the program is CasingInstances' (registered there) */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
    }

    /** a frame begins (RenderFrameEvent.Pre): what the last one took and did not draw is NTM's no more */
    public static void frame() {
        inLevel = false;
        if (count > 0) {
            count = 0;
            if (++missed >= 3) off("the suits of three frames in a row were not drawn after the entities");
        } else missed = 0;
    }

    /** the level's stages: the entity pass opens after the cutout blocks; its suits are drawn after the entities */
    public static void stage(RenderLevelStageEvent e) {
        var stage = e.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) inLevel = true;
        else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            inLevel = false;
            draw(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
        }
    }

    /**
     * Takes a suit's piece for the GPU's draw (the limb's matrix as it is now): false when it is to be drawn NTM's way
     * (off, a shader pack, another render type than NTM's one-sided cutout, a drawing not NTM's own, a piece of no mesh).
     */
    public static boolean take(PoseStack stack, RenderType type, com.hbm.render.loader.HFRWavefrontObject model, int group, int light, int color,
            SubmitNodeCollector.CustomGeometryRenderer renderer) {
        if (!on || failed || !Config.armorInstances) return false;
        try {
            if (!usable(type, renderer)) return false;
            Mesh mesh = mesh(model, group);
            if (mesh == null) return false;
            put(stack.last(), mesh, type, light, color);
            return true;
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    /**
     * Takes a bent limb's piece cut at the joint (SuitBend): {@code upper} in the limb's pose as it is now, {@code
     * lower} in it turned by {@code turn}; both or neither (false: drawn NTM's way, on the CPU).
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
                // 1.21.1's PoseStack takes a Matrix4f
                stack.mulPose(TURN.set(turn));
                put(stack.last(), down, type, light, color);
                stack.popPose();
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    /** whether a gun now being drawn to this collector is ours to take: in the level's entity pass, not one that glows */
    public static boolean guns(SubmitNodeCollector collector) {
        rank = 0;
        return on && gunsOn && !failed && Config.armorInstances && inLevel && collector instanceof com.hbm.backport.client.core.ImmediateSubmitNodeCollector c
                && !(c.buffers() instanceof net.minecraft.client.renderer.OutlineBufferSource);
    }

    /**
     * Takes one draw of a gun in the world (GunItemRenderer's: these parts of its model, moved by {@code ops}), all its
     * parts or none; false: drawn DE's way. The render type is DE's own for it, unculled as the suits are drawn.
     */
    public static boolean takeGun(PoseStack stack, com.hbm.render.loader.HFRWavefrontObject model, int[] parts, org.joml.Matrix4fc ops,
            net.minecraft.resources.ResourceLocation texture, int light, int color) {
        try {
            if (!open()) return false;
            for (int part : parts) if (mesh(model, part) == null) return false;
            RenderType type = com.hbm.backport.client.rendertype.RenderTypes.entityCutout(texture);
            stack.pushPose();
            // 1.21.1's PoseStack takes a Matrix4f
            stack.mulPose(TURN.set(ops));
            for (int part : parts) {
                put(stack.last(), mesh(model, part), type, light, color);
                ranks[count - 1] = (byte) Math.min(rank++, Byte.MAX_VALUE);
            }
            stack.popPose();
            return true;
        } catch (RuntimeException | LinkageError e) {
            off(e.toString());
            return false;
        }
    }

    // the render type and the drawing ours to take (NTM's own, its one-sided cutout)
    private static boolean usable(RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
        return com.hbm.backport.client.rendertype.RenderTypeInfo.pipeline(type) == com.hbm.client.render.WorldRenderPipeline.ONE_SIDED_CUTOUT_PIPELINE
                && ntm(renderer) && open();
    }

    // the level's entity pass, no shader pack, the program there
    private static boolean open() {
        if (!inLevel || acup.ntmarms.smoke.client.SmokeRender.irisPack()) return false;
        if (CasingInstances.shader() == null) {
            off("its shader did not load");
            return false;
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
        ranks[count] = 0;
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
        ranks = java.util.Arrays.copyOf(ranks, n);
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
            mesh = build(b -> model.renderPart(new PoseStack().last(), b, 0, -1, group));
            pieces[group] = mesh;
        }
        return mesh == NONE ? null : mesh;
    }

    // a half as NTM's renderPart would emit a whole group: GroupObject.emit, unmoved, white, unlit, the model's shading
    private static Mesh half(com.hbm.render.loader.GroupObject half, boolean smoothing) {
        Mesh mesh = HALVES.get(half);
        if (mesh == null) {
            mesh = build(b -> half.emit(new PoseStack().last(), b, 0, -1, smoothing));
            HALVES.put(half, mesh);
        }
        return mesh == NONE ? null : mesh;
    }

    private static Mesh build(java.util.function.Consumer<BufferBuilder> emit) {
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(65536)) {
            var builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            emit.accept(builder);
            MeshData data = builder.build();
            if (data != null) {
                // keep closes the mesh
                int handle = RenderPort1211.INSTANCE.keep(data);
                Mesh mesh = new Mesh(ALL.size(), handle, RenderPort1211.INSTANCE.indexCount(handle));
                ALL.add(mesh);
                return mesh;
            }
        }
        return NONE;
    }

    /** the frame's suits, after the entities */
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
        ShaderInstance shader = CasingInstances.shader();
        if (shader == null) {
            off("its shader did not load");
            return;
        }
        RenderPort1211 port = RenderPort1211.INSTANCE;
        // the pieces by place in their gun, render type (texture) and mesh: these and the piece in a long each, sorted
        if (order.length < count) order = new long[lights.length];
        for (int i = 0; i < count; i++) {
            Integer t = TYPE_IDS.get(types[i]);
            if (t == null) {
                t = TYPE_LIST.size();
                TYPE_IDS.put(types[i], t);
                TYPE_LIST.add(types[i]);
            }
            order[i] = (long) ranks[i] << 56 | (long) t << 44 | (long) meshes[i].id << 20 | i;
        }
        java.util.Arrays.sort(order, 0, count);
        int alignment = port.paramsAlignment();
        // the draws: each a run of one type and mesh, at most BATCH pieces, its slots from an aligned offset
        int length = 0;
        for (int a = 0; a < count;) {
            int b = run(a);
            for (int first = a; first < b; first += BATCH) length = aligned(length + Math.min(BATCH, b - first) * STRIDE, alignment);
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
        if (params == 0) params = port.params("NTM suits' poses");
        port.upload(params, staging, length);
        VIEW.set(modelView);
        RenderType state = null;
        try {
            int type = -1;
            offset = 0;
            for (int a = 0; a < count;) {
                int b = run(a), t = (int) (order[a] >>> 44 & 0xFFF);
                Mesh mesh = meshes[(int) (order[a] & 0xFFFFF)];
                if (t != type) {
                    if (state != null) {
                        shader.clear();
                        state.clearRenderState();
                    }
                    state = TYPE_LIST.get(t);
                    state.setupRenderState();
                    // culling off as NTM's one-sided cutout has it (26.2's pipeline: withCull(false))
                    com.mojang.blaze3d.systems.RenderSystem.disableCull();
                    port.ownProgram(shader, "CasingPoses", mesh.handle, VIEW);
                    type = t;
                }
                for (int first = a; first < b; first += BATCH) {
                    int n = Math.min(BATCH, b - first);
                    port.ownInstanced(mesh.handle, params, offset, BLOCK, n);
                    offset = aligned(offset + n * STRIDE, alignment);
                }
                a = b;
            }
        } finally {
            if (state != null) {
                shader.clear();
                port.ownDone();
                state.clearRenderState();
                com.mojang.blaze3d.systems.RenderSystem.enableCull();
            }
        }
    }

    // the end of the run of one place, type and mesh from a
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
        NtmArms.LOGGER.info("[suits] drawn by the GPU no more, NTM draws them: {}", why);
    }

    /** the meshes and the poses' buffer let go (the level left; a resource reload's new models make their own) */
    public static void leave() {
        for (Mesh m : ALL) RenderPort1211.INSTANCE.free(m.handle);
        ALL.clear();
        MESHES.clear();
        HALVES.clear();
        MEASURES.clear();
        if (params != 0) RenderPort1211.INSTANCE.free(params);
        staging = null;
        count = 0;
        missed = 0;
        java.util.Arrays.fill(types, null);
    }
}
