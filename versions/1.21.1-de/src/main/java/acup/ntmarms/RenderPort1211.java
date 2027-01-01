package acup.ntmarms;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.ntmarms.host.render.CameraFrame;
import acup.ntmarms.host.render.Drawer;
import acup.ntmarms.host.render.Intent;
import acup.ntmarms.host.render.Layouts;
import acup.ntmarms.host.render.MaterialSpec;
import acup.ntmarms.host.render.ParamsWriter;
import acup.ntmarms.host.render.Part;
import acup.ntmarms.host.render.RenderPort;
import acup.ntmarms.host.render.RenderSink;
import acup.ntmarms.host.render.VertexWriter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// The render port on 1.21.1 (OpenGL through blaze3d's GlStateManager and LWJGL; no pipelines, no GpuDevice): core's
// materials as the version's RenderTypes, kept buffers as vertex arrays of the port's own, params as uniform buffers,
// textures as GL textures. 26.2's places (RenderPort26) on 1.21.1's one RenderLevelStageEvent, as the port before the
// node drew there (port/StageEvent, port/HoleBuffer: notes/ports/1.21.1-de-B-plan-bravo.md):
//   intent              plain / a shader pack                         Fabulous (the vanilla transparency chain)
//   AFTER_OPAQUE_SOLID  AFTER_BLOCK_ENTITIES, HIGHEST (afterOpaqueSolid: before the smoke copies the depth)
//   AFTER_OPAQUE        AFTER_BLOCK_ENTITIES (afterOpaque), before what was queued
//   QUEUE               queued at submit, drawn right before the fire (beforeFire, MixinFireStage): after all that is
//                       not translucent and before NTM's clouds and the translucent terrain, as the game's queue on 26.2
//   UNDER_GLASS         before the fire, after what was queued and     not drawn (a pack: neither)
//                       before the ribbons, behind water and glass (GlassAhead)
//   OVER_GLASS          AFTER_WEATHER, a pass of its own               queued, drawn at AFTER_TRANSLUCENT_BLOCKS
//   AFTER_TERRAIN       queued, drawn at AFTER_PARTICLES: after the translucent terrain in both (26.2: before its
//                       particles), its material's target the particles' (Fabulous) or the main one
// What is queued is written when it is drawn (26.2: the collector calls the renderer then), with the identity pose:
// the level's model view is the camera's turn there, its positions are from the camera. A frame that never reached a
// place drops what it queued for it (AFTER_LEVEL).
public final class RenderPort1211 implements RenderPort, RenderSink, CameraFrame {
    public static final RenderPort1211 INSTANCE = new RenderPort1211();

    private static final int SUBMIT = 1, AFTER_OPAQUE = 2, AFTER_WEATHER = 3, AFTER_OPAQUE_SOLID = 4, LOCAL = 5, UNDER_GLASS = 6;
    // the lists of what was queued: drawn before the fire, at AFTER_TRANSLUCENT_BLOCKS, at AFTER_PARTICLES
    private static final int NOW = 0, LATE = 1, TERRAIN = 2;
    private static final int GL_ARRAY_BUFFER = 34962, GL_UNIFORM_BUFFER = 35345, GL_DYNAMIC_DRAW = 35048, GL_TEXTURE_2D = 3553;
    // the uniform buffer binding point the instanced params are bound to
    private static final int PARAMS_BINDING = 7;

    private final List<RenderType> materials = new ArrayList<>();
    private final Map<MaterialSpec, Integer> materialOf = new HashMap<>();
    private final List<Kept> buffers = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private final Drawer[][] drawers = new Drawer[Intent.UNDER_GLASS + 1][0];
    private final List<Instanced> instanced = new ArrayList<>();
    private final Map<String, Instanced> instancedSources = new HashMap<>();
    // params buffers: handles from PARAMS on, their GL buffer (0: none yet), its size, a mapped one's memory
    private static final int PARAMS = 1 << 24;
    private final List<String> paramNames = new ArrayList<>();
    private int[] paramIds = new int[4], paramSizes = new int[4];
    private boolean[] paramMapped = new boolean[4];
    private final List<ByteBuffer> staging = new ArrayList<>();
    private final MapWriter mapWriter = new MapWriter();
    // textures: handles from TEXTURES on, their GL texture (0: freed)
    private static final int TEXTURES = 1 << 25;
    private int[] textures = new int[4];
    private int textureCount;
    private int alignment;
    // a place's instanced draws, drawn together at flush
    private int pending;
    private int[] pendingMaterial = new int[16], pendingMesh = new int[16], pendingParams = new int[16], pendingOffset = new int[16], pendingN = new int[16];
    private Matrix4fc viewRef;
    private VertexFormat decalFormat;
    private VertexFormat.Mode decalMode;

    // what was queued, by list: material and part
    private final int[][] queuedMaterial = { new int[64], new int[64], new int[64] }, queuedPart = { new int[64], new int[64], new int[64] };
    private final int[] queued = new int[3];
    private final MultiBufferSource.BufferSource queueBuffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));

    // the place being drawn, the intent whose drawers run there, and its frame
    private int place, drawing;
    private MultiBufferSource localBuffers;
    private com.hbm.backport.client.core.SubmitNodeCollector localCollector;
    private PoseStack localPose;
    private Matrix4f view, pulled;
    private float pulledBy;
    private double camX, camY, camZ;
    private long nanos;

    // a kept buffer: a vertex array and its vertex buffer once written, the index count it draws and its mode
    private static final class Kept {
        int vao, vbo, capacity, indexCount;
        VertexFormat.Mode mode;
        int layout = Layouts.MESH_ENTITY;

        void upload(VertexFormat format, ByteBuffer data, long room) {
            if (vao == 0) {
                vao = GlStateManager._glGenVertexArrays();
                vbo = GlStateManager._glGenBuffers();
                GlStateManager._glBindVertexArray(vao);
                GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
                format.setupBufferState();
            } else {
                GlStateManager._glBindVertexArray(vao);
                GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
            }
            if (capacity < data.remaining()) {
                capacity = (int) Math.max(room, data.remaining());
                GlStateManager._glBufferData(GL_ARRAY_BUFFER, capacity, GL_DYNAMIC_DRAW);
            }
            GL15.glBufferSubData(GL_ARRAY_BUFFER, 0, data);
            VertexBuffer.unbind();
        }

        // bound with the index buffer for count indices from first (blaze3d's sequential one): its type
        VertexFormat.IndexType bind(int indices) {
            GlStateManager._glBindVertexArray(vao);
            RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(mode);
            seq.bind(indices);
            return seq.type();
        }

        void close() {
            if (vao != 0) {
                GlStateManager._glDeleteBuffers(vbo);
                GlStateManager._glDeleteVertexArrays(vao);
            }
            vao = vbo = capacity = 0;
        }
    }

    /**
     * An instanced program (a ShaderInstance with a std140 block of params), with the render type whose texture,
     * target and other state its draws take, the name of its params' block and the bytes a draw reads of it.
     */
    record Instanced(Supplier<ShaderInstance> shader, Supplier<RenderType> type, String uniform, int block) {
    }

    private final Writer queueWriter = new Writer(), passWriter = new Writer(), collectedWriter = new Writer();
    // a part as DE's collector draws it, made when the part is: a collector may draw it later than it was queued
    private final List<com.hbm.backport.client.core.SubmitNodeCollector.CustomGeometryRenderer> partRenderers = new ArrayList<>();
    private final FillWriter fillWriter = new FillWriter();
    private static final PoseStack.Pose IDENTITY = new PoseStack().last();

    private RenderPort1211() {
        materials.add(null);
        instanced.add(null);
        buffers.add(null);
        parts.add(null);
        partRenderers.add(null);
    }

    // ---- the places

    public static long frameNumber() {
        return RenderFrames.frame;
    }

    /** 26.2's SubmitCustomGeometryEvent: the queue's drawers, under Fabulous the ones over the glass, the terrain's */
    public static void submit(Vec3 cam, long now) {
        RenderPort1211 p = INSTANCE;
        p.at(SUBMIT, cam, now, null);
        try {
            p.run(Intent.QUEUE);
            if (chain()) p.run(Intent.OVER_GLASS);
            p.run(Intent.AFTER_TERRAIN);
        } finally {
            p.place = 0;
        }
    }

    /** Queue in place, at the caller's time (26.2's submitAt with the event). */
    public static void submitAt(Vec3 cam, long now, int intent, Drawer drawer) {
        RenderPort1211 p = INSTANCE;
        p.at(SUBMIT, cam, now, null);
        p.drawing = intent;
        try { drawer.draw(p); }
        finally { p.place = 0; p.drawing = 0; }
    }

    /** The item renderer's buffers and pose, at the original call site: written into them now. */
    public static void submitAt(MultiBufferSource buffers, PoseStack pose, Drawer drawer) {
        RenderPort1211 p = INSTANCE;
        p.at(LOCAL, Vec3.ZERO, 0, null);
        p.localBuffers = buffers;
        p.localPose = pose;
        p.drawing = Intent.QUEUE;
        try { drawer.draw(p); }
        finally { p.localBuffers = null; p.localPose = null; p.place = 0; p.drawing = 0; }
    }

    /** DE's collector (its backport of 26.2's SubmitNodeCollector, the first person's) and pose: 26.2's submitAt with them */
    public static void submitAt(com.hbm.backport.client.core.SubmitNodeCollector collector, PoseStack pose, Drawer drawer) {
        RenderPort1211 p = INSTANCE;
        p.at(LOCAL, Vec3.ZERO, 0, null);
        p.localCollector = collector;
        p.localPose = pose;
        p.drawing = Intent.QUEUE;
        try { drawer.draw(p); }
        finally { p.localCollector = null; p.localPose = null; p.place = 0; p.drawing = 0; }
    }

    /** AFTER_BLOCK_ENTITIES (26.2: AfterOpaqueFeatures), before what was queued is drawn */
    public static void afterOpaque(RenderLevelStageEvent event) {
        RenderPort1211 p = INSTANCE;
        p.at(AFTER_OPAQUE, event.getCamera().getPosition(), 0, new Matrix4f(event.getModelViewMatrix()));
        try {
            p.run(Intent.AFTER_OPAQUE);
        } finally {
            p.place = 0;
        }
    }

    /** AFTER_WEATHER: without Fabulous, what goes over the glass */
    public static void afterWeather(RenderLevelStageEvent event) {
        if (chain()) return;
        RenderPort1211 p = INSTANCE;
        p.at(AFTER_WEATHER, event.getCamera().getPosition(), 0, new Matrix4f(event.getModelViewMatrix()));
        try {
            p.run(Intent.OVER_GLASS);
        } finally {
            p.place = 0;
        }
    }

    /** AFTER_BLOCK_ENTITIES, HIGHEST (CasingInstances): the stage's view as it is, copied only by a draw */
    public static void afterOpaqueSolid(Matrix4fc modelView) {
        RenderPort1211 p = INSTANCE;
        p.at(AFTER_OPAQUE_SOLID, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), 0, null);
        p.viewRef = modelView;
        try {
            p.run(Intent.AFTER_OPAQUE_SOLID);
        } finally {
            p.place = 0;
            p.viewRef = null;
            p.pending = 0;
        }
    }

    // the places where what was queued is drawn (registered here: the port's own, whoever queued)
    @EventBusSubscriber(modid = "ntmarms", value = Dist.CLIENT)
    public static final class Stages {
        private Stages() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void stage(RenderLevelStageEvent event) {
            var stage = event.getStage();
            if (stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) INSTANCE.drawQueued(LATE);
            else if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) INSTANCE.drawQueued(TERRAIN);
            else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) java.util.Arrays.fill(INSTANCE.queued, 0);
        }
    }

    /** MixinFireStage: what was queued for the game's queue */
    public static void beforeFire() {
        INSTANCE.drawQueued(NOW);
    }

    // all that is not translucent is drawn: the holes behind water and glass, which are drawn next
    private void underGlass() {
        if (!HoleDecals.any() || !GlassAhead.on()) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f worldView = new Matrix4f(RenderSystem.getModelViewMatrix()), projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        if (!HoleDecals.underInView(new FrustumIntersection(new Matrix4f(projection).mul(worldView)), cam.x, cam.y, cam.z)) return;
        if (!GlassAhead.draw(cam, worldView, projection)) return;
        at(UNDER_GLASS, cam, 0, worldView);
        try {
            run(Intent.UNDER_GLASS);
        } finally {
            place = 0;
        }
    }

    private void at(int where, Vec3 cam, long now, Matrix4f modelView) {
        place = where;
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        nanos = now;
        view = modelView;
        pulled = null;
    }

    // the view scaled about the camera: once a place
    private Matrix4f view(float pull) {
        if (pull == 1F) return view;
        if (pulled == null || pulledBy != pull) {
            pulled = new Matrix4f(view).scale(pull);
            pulledBy = pull;
        }
        return pulled;
    }

    private void run(int intent) {
        drawing = intent;
        for (Drawer d : drawers[intent]) {
            d.draw(this);
            if (pending > 0) flush();
        }
        drawing = 0;
    }

    static boolean chain() {
        return Minecraft.useShaderTransparency();
    }

    // ---- RenderPort

    /** an instanced program for core's material of that name (a version's own: CasingInstances), before core asks */
    void instancedSource(String name, Instanced source) {
        instancedSources.put(name, source);
    }

    /** a mesh the version made itself (MESH_ENTITY), as a kept buffer's handle; the mesh is closed */
    int keep(MeshData mesh) {
        Kept k = new Kept();
        try (mesh) {
            k.mode = mesh.drawState().mode();
            k.indexCount = mesh.drawState().indexCount();
            k.upload(mesh.drawState().format(), mesh.vertexBuffer(), 0);
        }
        buffers.add(k);
        return buffers.size() - 1;
    }

    @Override
    public int material(MaterialSpec spec) {
        Integer known = materialOf.get(spec);
        if (known != null) return known;
        if (spec.layout() == Layouts.MESH_ENTITY) {
            Instanced source = instancedSources.get(spec.name());
            if (source == null) throw new IllegalArgumentException("no instanced program here for " + spec);
            materials.add(null);
            instanced.add(source);
            materialOf.put(spec, materials.size() - 1);
            return materials.size() - 1;
        }
        RenderType type = renderType(spec);
        if (spec.layout() == Layouts.DECAL) {
            if (decalFormat == null) {
                decalFormat = type.format();
                decalMode = type.mode();
            } else if (decalFormat != type.format() || decalMode != type.mode()) {
                throw new IllegalArgumentException("a decal material of another vertex format: " + spec);
            }
        }
        materials.add(type);
        instanced.add(null);
        materialOf.put(spec, materials.size() - 1);
        return materials.size() - 1;
    }

    // the version's render types by the spec's name, as on 26.2 (a native one where 1.21.1 has it)
    static RenderType renderType(MaterialSpec spec) {
        return switch (spec.name()) {
            case "debug_quads" -> HoleRender.ribbons();
            case "ntmarms_water_ring" -> HoleRender.waterRing(spec);
            // GL-54's laser in the hand: 26.2's RenderTypes.entityTranslucent of NTM's white
            case "ntmarms_gl54_laser_item" -> RenderType.entityTranslucent(com.hbm.client.render.RenderTextures.WHITE);
            default -> HoleRender.of(spec);
        };
    }

    @Override
    public int buffer(int layout, int room) {
        format(layout);
        Kept k = new Kept();
        k.layout = layout;
        buffers.add(k);
        return buffers.size() - 1;
    }

    private VertexFormat format(int layout) {
        return switch (layout) {
            case Layouts.DECAL -> decalFormat;
            case Layouts.COLOR -> DefaultVertexFormat.POSITION_COLOR;
            case Layouts.PARTICLE -> DefaultVertexFormat.PARTICLE;
            default -> throw new IllegalArgumentException("no such layout here: " + layout);
        };
    }

    @Override
    public VertexWriter fill(int buffer, int room) {
        Kept k = buffers.get(buffer);
        if (k == null) throw new IllegalStateException("buffer " + buffer + " was freed");
        fillWriter.start(k, room);
        return fillWriter;
    }

    @Override
    public void free(int buffer) {
        if (buffer >= TEXTURES) {
            int i = buffer - TEXTURES;
            if (i < textureCount && textures[i] != 0) GlStateManager._deleteTexture(textures[i]);
            if (i < textureCount) textures[i] = 0;
            return;
        }
        if (buffer >= PARAMS) {
            // a params buffer: its GL buffer let go (made again by the next upload or map)
            int i = buffer - PARAMS;
            if (paramIds[i] != 0) GlStateManager._glDeleteBuffers(paramIds[i]);
            paramIds[i] = paramSizes[i] = 0;
            paramMapped[i] = false;
            ByteBuffer s = staging.get(i);
            if (s != null) MemoryUtil.memFree(s);
            staging.set(i, null);
            return;
        }
        Kept k = buffers.get(buffer);
        if (k == null) return;
        k.close();
        buffers.set(buffer, null);
    }

    @Override
    public int part(Part part) {
        parts.add(part);
        partRenderers.add((pose, vc) -> {
            collectedWriter.pose = pose;
            collectedWriter.vc = vc;
            try { part.write(collectedWriter); }
            finally { collectedWriter.vc = null; collectedWriter.pose = null; }
        });
        return parts.size() - 1;
    }

    @Override
    public int params(String name) {
        int i = paramNames.size();
        paramNames.add(name);
        staging.add(null);
        if (i == paramIds.length) {
            paramIds = java.util.Arrays.copyOf(paramIds, i * 2);
            paramSizes = java.util.Arrays.copyOf(paramSizes, i * 2);
            paramMapped = java.util.Arrays.copyOf(paramMapped, i * 2);
        }
        return PARAMS + i;
    }

    @Override
    public ParamsWriter map(int handle, int length) {
        int i = handle - PARAMS;
        if (i < 0 || i >= paramNames.size()) throw new IllegalArgumentException("unknown params handle");
        if (paramIds[i] != 0 && !paramMapped[i]) throw new IllegalStateException("params " + paramNames.get(i) + " written by upload, then mapped");
        if (mapWriter.data != null) throw new IllegalStateException("params " + paramNames.get(i) + " mapped while another is");
        prepareMap(handle, length);
        mapWriter.start(this, i, staging.get(i), length);
        return mapWriter;
    }

    /** the params buffer's memory made (or grown) before the geometry and the clocks, as 26.2 made its ring there */
    public void prepareMap(int handle, int length) {
        int i = handle - PARAMS;
        paramMapped[i] = true;
        ByteBuffer s = staging.get(i);
        if (s == null || s.capacity() < length) {
            if (s != null) MemoryUtil.memFree(s);
            staging.set(i, MemoryUtil.memAlloc(length));
        }
    }

    /** 1.21.1's own: the GL buffer a mapped params buffer was last written into, to bind in a draw */
    public int mapped(int handle) {
        return paramIds[handle - PARAMS];
    }

    /** 26.2's ring turns here; on 1.21.1 each write orphans the buffer's store (the driver's ring) */
    public void rotate(int handle) {
    }

    // the params' GL buffer given these bytes (its store made anew when too small, orphaned otherwise)
    private void write(int i, ByteBuffer data) {
        if (paramIds[i] == 0) paramIds[i] = GlStateManager._glGenBuffers();
        GlStateManager._glBindBuffer(GL_UNIFORM_BUFFER, paramIds[i]);
        if (paramSizes[i] < data.remaining()) paramSizes[i] = data.remaining();
        GlStateManager._glBufferData(GL_UNIFORM_BUFFER, paramSizes[i], GL_DYNAMIC_DRAW);
        GL15.glBufferSubData(GL_UNIFORM_BUFFER, 0, data);
        GlStateManager._glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    // the params written as Std140Builder writes them: aligned, then the floats; a matrix by its get. Into the
    // port's memory first, into the GL buffer at done (26.2: written into the mapped buffer itself)
    static final class MapWriter implements ParamsWriter {
        RenderPort1211 port;
        int index;
        ByteBuffer data;
        int length;

        void start(RenderPort1211 p, int i, ByteBuffer buffer, int size) {
            port = p;
            index = i;
            data = buffer;
            data.clear();
            length = size;
        }

        private ByteBuffer at(int size) {
            if (data == null) throw new IllegalStateException("params written after done");
            int pos = (data.position() + 15) & ~15;
            if ((long) pos + size > length) throw new IndexOutOfBoundsException("params element");
            data.position(pos);
            return data;
        }

        @Override
        public ParamsWriter vec4(float x, float y, float z, float w) {
            at(16).putFloat(x).putFloat(y).putFloat(z).putFloat(w);
            return this;
        }

        @Override
        public ParamsWriter mat4(Matrix4fc m) {
            ByteBuffer to = at(64);
            m.get(to);
            to.position(to.position() + 64);
            return this;
        }

        @Override
        public void done() {
            if (data == null) throw new IllegalStateException("params done twice");
            int written = data.position();
            ByteBuffer d = data;
            data = null;
            if (written != length) throw new IllegalStateException("params size differs from specification");
            d.flip();
            port.write(index, d);
        }

        @Override
        public void abort() {
            data = null;
        }
    }

    @Override
    public int texture(String name, int width, int height) {
        int id = GlStateManager._genTexture();
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GL_TEXTURE_2D, 10241, 9729); // MIN_FILTER LINEAR
        GlStateManager._texParameter(GL_TEXTURE_2D, 10240, 9729); // MAG_FILTER LINEAR
        GlStateManager._texParameter(GL_TEXTURE_2D, 10242, 33071); // WRAP_S CLAMP_TO_EDGE
        GlStateManager._texParameter(GL_TEXTURE_2D, 10243, 33071); // WRAP_T CLAMP_TO_EDGE
        GlStateManager._texImage2D(GL_TEXTURE_2D, 0, 32856, width, height, 0, 6408, 5121, null); // RGBA8, RGBA, UNSIGNED_BYTE
        GlStateManager._bindTexture(0);
        if (textureCount == textures.length) textures = java.util.Arrays.copyOf(textures, textureCount * 2);
        textures[textureCount++] = id;
        return TEXTURES + textureCount - 1;
    }

    @Override
    public void texels(int texture, int x, int y, int width, int height, ByteBuffer data) {
        int id = textures[texture - TEXTURES];
        if (id == 0) throw new IllegalStateException("texture " + texture + " was freed");
        GlStateManager._bindTexture(id);
        GlStateManager._pixelStore(3314, 0); // UNPACK_ROW_LENGTH
        GlStateManager._pixelStore(3316, 0); // UNPACK_SKIP_PIXELS
        GlStateManager._pixelStore(3315, 0); // UNPACK_SKIP_ROWS
        GlStateManager._pixelStore(3317, 4); // UNPACK_ALIGNMENT
        GlStateManager._texSubImage2D(GL_TEXTURE_2D, 0, x, y, width, height, 6408, 5121, MemoryUtil.memAddress(data));
        GlStateManager._bindTexture(0);
    }

    /** 26.2's command encoder of the texels; GL needs none */
    public void beginTexels() {
    }

    public void endTexels() {
    }

    @Override
    public boolean live(int texture) {
        int i = texture - TEXTURES;
        return i >= 0 && i < textureCount && textures[i] != 0;
    }

    /** 1.21.1's own: a texture's GL name, to bind for a draw (0: freed) */
    public int textureView(int texture) {
        int i = texture - TEXTURES;
        return i < 0 || i >= textureCount ? 0 : textures[i];
    }

    @Override
    public int paramsAlignment() {
        if (alignment == 0) alignment = Math.max(1, GlStateManager._getInteger(GL31.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT));
        return alignment;
    }

    @Override
    public void drawer(int intent, Drawer drawer) {
        Drawer[] was = drawers[intent];
        Drawer[] now = java.util.Arrays.copyOf(was, was.length + 1);
        now[was.length] = drawer;
        drawers[intent] = now;
    }

    // ---- RenderSink

    @Override
    public CameraFrame frame() {
        return this;
    }

    // a kept buffer drawn with its material set up, the shader's ModelOffset at the origin from the camera (the
    // shader is shared with what is drawn through a buffer source, which does not set it: set back to 0)
    @Override
    public void drawAt(int material, int buffer, int first, int count, double ox, double oy, double oz, float pull) {
        if (place != AFTER_OPAQUE && place != AFTER_WEATHER && place != UNDER_GLASS) throw new IllegalStateException("drawAt only in a pass of the mod's own");
        Kept k = buffers.get(buffer);
        RenderType type = placed(materials.get(material));
        if (count <= 0 || k.vao == 0) return;
        float x = (float) (ox - camX), y = (float) (oy - camY), z = (float) (oz - camZ);
        drawKept(type, k, first, count, x, y, z, view(pull));
        if (place == AFTER_WEATHER && HoleDepths.wants(type)) {
            Matrix4f from = new Matrix4f(view(pull));
            HoleDepths.hold(type, depth -> drawKept(depth, k, first, count, x, y, z, from));
        }
    }

    private RenderType placed(RenderType type) {
        return place == UNDER_GLASS ? HoleRender.under(type) : type;
    }

    private static void drawKept(RenderType type, Kept k, int first, int count, float x, float y, float z, Matrix4f view) {
        type.setupRenderState();
        try {
            ShaderInstance shader = RenderSystem.getShader();
            if (shader == null) return;
            Uniform offset = shader.getUniform("ModelOffset");
            if (offset != null) offset.set(x, y, z);
            shader.setDefaultUniforms(type.mode(), view, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            shader.apply();
            int firstIndex = type.mode().indexCount(first), indexCount = type.mode().indexCount(count);
            VertexFormat.IndexType it = k.bind(firstIndex + indexCount);
            GlStateManager._drawElements(type.mode().asGLMode, indexCount, it.asGLType, (long) firstIndex * it.bytes);
            shader.clear();
            VertexBuffer.unbind();
            if (offset != null) offset.set(0F, 0F, 0F);
        } finally {
            type.clearRenderState();
        }
    }

    @Override
    public void queue(int material, int part, int room) {
        RenderType type = placed(materials.get(material));
        if (place == LOCAL && localCollector != null) {
            localCollector.submitCustomGeometry(localPose, type, partRenderers.get(part));
            return;
        }
        if (place == LOCAL) {
            queueWriter.pose = localPose.last();
            queueWriter.vc = localBuffers.getBuffer(type);
            try { parts.get(part).write(queueWriter); }
            finally { queueWriter.vc = null; queueWriter.pose = null; }
            return;
        }
        if (place == SUBMIT) {
            int list = drawing == Intent.AFTER_TERRAIN ? TERRAIN : drawing == Intent.OVER_GLASS ? LATE : NOW;
            int n = queued[list];
            if (n == queuedPart[list].length) {
                queuedPart[list] = java.util.Arrays.copyOf(queuedPart[list], n * 2);
                queuedMaterial[list] = java.util.Arrays.copyOf(queuedMaterial[list], n * 2);
            }
            queuedMaterial[list][n] = material;
            queuedPart[list][n] = part;
            queued[list] = n + 1;
            return;
        }
        if (place != AFTER_WEATHER && place != UNDER_GLASS) throw new IllegalStateException("queue only into the game's queue or a pass of the mod's own");
        VertexConsumer over = HolesOverPack.instead(type);
        if (over != null) {
            write(part, over);
            return;
        }
        // the pass of its own: written now, drawn now
        try (var bytes = new ByteBufferBuilder(Math.max(64, room) * type.format().getVertexSize())) {
            var builder = new BufferBuilder(bytes, type.mode(), type.format());
            passWriter.pose = IDENTITY;
            passWriter.vc = builder;
            try { parts.get(part).write(passWriter); }
            finally { passWriter.vc = null; }
            MeshData mesh = builder.build();
            if (mesh == null) return;
            if (HoleDepths.wants(type)) HoleDepths.drawAndHold(type, mesh);
            else type.draw(mesh);
        }
    }

    private void write(int part, VertexConsumer to) {
        queueWriter.pose = IDENTITY;
        queueWriter.vc = to;
        parts.get(part).write(queueWriter);
    }

    /** a part of ribbons into its layer and, not null, into what is drawn over the smoke: at one go, for it gives its vertices once */
    void writeRibbons(int part, VertexConsumer layer, boolean pack, VertexConsumer overSmoke) {
        VertexConsumer to = pack ? new PackRibbons.Coloured(layer) : layer;
        write(part, overSmoke == null ? to : com.mojang.blaze3d.vertex.VertexMultiConsumer.create(overSmoke, to));
    }

    // a list of what was queued written into the port's buffer source in its order and drawn
    private void drawQueued(int list) {
        int n = queued[list];
        if (n == 0) {
            if (list == NOW) underGlass();
            return;
        }
        queued[list] = 0;
        int[] material = queuedMaterial[list], part = queuedPart[list];
        // the ribbons, which write no depth, after all else; in one pass they are the game's own, depth and all
        RenderType ribbons = HoleRender.ribbons();
        boolean twice = list == NOW && RibbonPasses.on(), any = false, pack = irisPack();
        queueWriter.pose = IDENTITY;
        try {
            for (int i = 0; i < n; i++) {
                RenderType type = materials.get(material[i]);
                if (type != ribbons) {
                    VertexConsumer over = pack ? HolesOverPack.instead(type) : null;
                    write(part[i], over != null ? over : queueBuffers.getBuffer(type));
                    continue;
                }
                any = true;
                if (twice) continue;
                // with a shader pack the smoke comes after all this: again after it (SmokeLights)
                writeRibbons(part[i], queueBuffers.getBuffer(pack ? PackRibbons.type() : RenderType.debugQuads()), pack,
                        list == NOW ? acup.ntmarms.smoke.client.SmokeLights.ribbons() : null);
            }
            queueBuffers.endBatch();
            // before the ribbons: their depth hides those behind them
            if (list == NOW) underGlass();
            if (twice && any) RibbonPasses.draw(mesh -> {
                queueWriter.vc = mesh;
                for (int i = 0; i < n; i++) if (materials.get(material[i]) == ribbons) parts.get(part[i]).write(queueWriter);
            });
        } finally {
            queueWriter.vc = null;
            queueWriter.pose = null;
            queueBuffers.endBatch();
        }
    }

    @Override
    public void upload(int handle, ByteBuffer data, int length) {
        int i = handle - PARAMS;
        if (paramMapped[i]) throw new IllegalStateException("params " + paramNames.get(i) + " mapped, then uploaded");
        // 0..length whatever its position and limit are, and given back as they were
        int position = data.position(), limit = data.limit();
        data.limit(length).position(0);
        try {
            write(i, data);
        } finally {
            data.limit(limit).position(position);
        }
    }

    @Override
    public void drawInstanced(int material, int mesh, int paramsHandle, int offset, int n) {
        if (place != AFTER_OPAQUE_SOLID) throw new IllegalStateException("drawInstanced only in a pass of the mod's own");
        if (instanced.get(material) == null) throw new IllegalArgumentException("not an instanced material: " + material);
        // one index buffer a flush, the first mesh's mode: the place's meshes all of its mode
        if (pending > 0) oneTopology(buffers.get(pendingMesh[0]).mode, buffers.get(mesh).mode, mesh);
        if (pending == pendingMesh.length) {
            int m = pending * 2;
            pendingMaterial = java.util.Arrays.copyOf(pendingMaterial, m);
            pendingMesh = java.util.Arrays.copyOf(pendingMesh, m);
            pendingParams = java.util.Arrays.copyOf(pendingParams, m);
            pendingOffset = java.util.Arrays.copyOf(pendingOffset, m);
            pendingN = java.util.Arrays.copyOf(pendingN, m);
        }
        pendingMaterial[pending] = material;
        pendingMesh[pending] = mesh;
        pendingParams[pending] = paramsHandle;
        pendingOffset[pending] = offset;
        pendingN[pending++] = n;
    }

    /**
     * An instanced draw of the version's own (ArmorInstances), outside the places: the render type's state set and the
     * program applied by the caller ({@link #ownProgram}), n instances of a kept mesh with the params' slots from offset.
     * Call {@link #ownDone} after the last.
     */
    void ownInstanced(int mesh, int paramsHandle, int offset, int block, int n) {
        Kept k = buffers.get(mesh);
        VertexFormat.IndexType it = k.bind(k.indexCount);
        GL30.glBindBufferRange(GL_UNIFORM_BUFFER, PARAMS_BINDING, paramIds[paramsHandle - PARAMS], offset, block);
        GL31.glDrawElementsInstanced(k.mode.asGLMode, k.indexCount, it.asGLType, 0L, n);
    }

    /** the program applied for {@link #ownInstanced}: its default uniforms, its params' block at the port's binding */
    void ownProgram(ShaderInstance shader, String uniform, int mesh, Matrix4f modelView) {
        shader.setDefaultUniforms(buffers.get(mesh).mode, modelView, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        int block = GL31.glGetUniformBlockIndex(shader.getId(), uniform);
        if (block != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(shader.getId(), block, PARAMS_BINDING);
    }

    /** after the last {@link #ownInstanced}: the params' binding and the vertex array let go */
    void ownDone() {
        GL30.glBindBufferBase(GL_UNIFORM_BUFFER, PARAMS_BINDING, 0);
        VertexBuffer.unbind();
    }

    /** a kept mesh's index count (0: none) */
    int indexCount(int mesh) {
        Kept k = buffers.get(mesh);
        return k == null ? 0 : k.indexCount;
    }

    static void oneTopology(VertexFormat.Mode first, VertexFormat.Mode next, int mesh) {
        if (first != next) throw new IllegalArgumentException("mesh " + mesh + " is " + next + ", the place's first " + first + ": one flush, one topology");
    }

    // the place's instanced draws: the first material's render type sets the texture, target and the rest up, each
    // material's shader draws with the place's view and its params block bound at the draw's offset
    @Override
    public void flush() {
        int draws = pending;
        pending = 0;
        if (draws == 0) return;
        Instanced first = instanced.get(pendingMaterial[0]);
        RenderType state = first.type().get();
        Matrix4f modelView = new Matrix4f(viewRef);
        state.setupRenderState();
        ShaderInstance shader = null;
        try {
            Instanced now = null;
            for (int d = 0; d < draws; d++) {
                Instanced m = instanced.get(pendingMaterial[d]);
                if (m != now) {
                    if (shader != null) shader.clear();
                    shader = m.shader().get();
                    if (shader == null) return;
                    shader.setDefaultUniforms(buffers.get(pendingMesh[d]).mode, modelView, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
                    shader.apply();
                    int block = GL31.glGetUniformBlockIndex(shader.getId(), m.uniform());
                    if (block != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(shader.getId(), block, PARAMS_BINDING);
                    now = m;
                }
                Kept mesh = buffers.get(pendingMesh[d]);
                VertexFormat.IndexType it = mesh.bind(mesh.indexCount);
                GL30.glBindBufferRange(GL_UNIFORM_BUFFER, PARAMS_BINDING, paramIds[pendingParams[d] - PARAMS], pendingOffset[d], m.block());
                GL31.glDrawElementsInstanced(mesh.mode.asGLMode, mesh.indexCount, it.asGLType, 0L, pendingN[d]);
            }
        } finally {
            if (shader != null) shader.clear();
            GL30.glBindBufferBase(GL_UNIFORM_BUFFER, PARAMS_BINDING, 0);
            VertexBuffer.unbind();
            state.clearRenderState();
        }
    }

    // ---- CameraFrame

    @Override
    public double camX() {
        return camX;
    }

    @Override
    public double camY() {
        return camY;
    }

    @Override
    public double camZ() {
        return camZ;
    }

    @Override
    public long nanos() {
        // AFTER_WEATHER and the port's own passes: nobody there read the clock before the drawer
        return place == SUBMIT ? nanos : GunClock.nanos();
    }

    @Override
    public int translucency() {
        if (chain()) return VANILLA_CHAIN;
        if (irisPack()) return SHADER_PACK;
        // 1.21.1 has no improved transparency of its own (Flywheel's OIT is its visuals' only)
        return PLAIN;
    }

    private static long irisChecked = Long.MIN_VALUE / 2;
    private static boolean irisPack;

    // as SmokeRender.irisPack on 26.2: Iris's API by name, once a second (VoxelFire asks it here on 1.21.1)
    public static boolean irisPack() {
        long now = System.currentTimeMillis();
        if (now - irisChecked < 1000) return irisPack;
        irisChecked = now;
        boolean was = irisPack;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object it = api.getMethod("getInstance").invoke(null);
            irisPack = (Boolean) api.getMethod("isShaderPackInUse").invoke(it);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            irisPack = false;
        }
        // once a change: the smoke's slices, NTM's fire, the casings' and armour's own draws follow it (a stand reads it)
        if (irisPack != was) NtmArms.LOGGER.info("Iris shader pack {}: our own GPU draws {}", irisPack ? "in use" : "off",
                irisPack ? "give way to NTM's and the slices" : "back");
        return irisPack;
    }

    // ---- the writers: the calls the holes made on the game's VertexConsumer, one by one

    /** core's writer onto a VertexConsumer and pose (the rounds in water, SunkBullets) */
    public static VertexWriter writer(PoseStack.Pose pose, VertexConsumer vc) {
        Writer w = new Writer();
        w.pose = pose;
        w.vc = vc;
        return w;
    }

    static class Writer implements VertexWriter {
        PoseStack.Pose pose;
        VertexConsumer vc;

        private void active() {
            if (vc == null) throw new IllegalStateException("writer after end");
        }

        @Override public void color(float x, float y, float z, int argb) {
            active();
            vc.addVertex(pose.pose(), x, y, z).setColor(argb);
        }

        @Override public void particle(float x, float y, float z, int argb, float u, float v, int light) {
            active();
            vc.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setLight(light);
        }

        @Override
        public void decal(float x, float y, float z, int argb, float u, float v, int light, float nx, float ny, float nz) {
            active();
            vc.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }

        @Override
        public int done() {
            throw new IllegalStateException("a part is finished by the version");
        }
    }

    // a kept buffer written anew: on the CPU first, then into its vertex buffer (its store made anew, with room to
    // grow, when too small)
    private final class FillWriter extends Writer {
        ByteBufferBuilder bytes;
        Kept kept;

        void start(Kept k, int room) {
            // a fill left unfinished (thrown out of before done()): its memory given back, this one begins clean
            if (bytes != null) bytes.close();
            kept = k;
            VertexFormat format = format(k.layout);
            bytes = new ByteBufferBuilder(Math.max(64, room) * format.getVertexSize());
            pose = IDENTITY;
            vc = new BufferBuilder(bytes, k.layout == Layouts.DECAL ? decalMode : VertexFormat.Mode.QUADS, format);
        }

        @Override
        public int done() {
            try (ByteBufferBuilder b = bytes) {
                bytes = null;
                try (MeshData mesh = ((BufferBuilder) vc).build()) {
                    if (mesh == null) return 0;
                    ByteBuffer data = mesh.vertexBuffer();
                    kept.mode = mesh.drawState().mode();
                    kept.indexCount = mesh.drawState().indexCount();
                    // room to grow: the open batch gets a hole at a time
                    kept.upload(mesh.drawState().format(), data, data.remaining() * 3L / 2L + 1024L);
                    return mesh.drawState().vertexCount();
                }
            } finally {
                vc = null;
                kept = null;
            }
        }
    }
}
