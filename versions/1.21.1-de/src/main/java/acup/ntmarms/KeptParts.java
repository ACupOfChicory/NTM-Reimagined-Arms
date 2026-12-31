package acup.ntmarms;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import com.hbm.interfaces.injected.IBufferBuilderExtension;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

/**
 * NTM's models drawn into the game's buffers without the processor moving their vertices. A part (GroupObject's
 * vertices, an item's quads) is sent to the graphics card once; a buffer it is written to keeps which part, moved how,
 * of what colour and light. When the buffer is drawn the card writes the moved vertices itself, as the buffer would
 * hold them, and the game's or the shader pack's own program draws them: whatever draws the buffer, a level, its
 * shadows, a window, draws the parts alike. Only buffers known to be drawn so take parts (MixinKeptTypes, MixinKeptIris):
 * quads of the entities' format, not sorted. All else, foil and outlines too, is written as ever.
 */
public final class KeptParts {
    /** the stand's switch */
    public static volatile boolean on = true;

    /** a buffer (MixinKeptBuilder on BufferBuilder) */
    public interface Buffer {
        /** it is this type's, and drawn by it */
        void ntmarms$drawnBy(RenderType type);

        /** whether it takes parts */
        boolean ntmarms$takes();

        /** takes a part: false when it has to be written */
        boolean ntmarms$part(float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
                float uScale, float vScale, float uOff, float vOff);
    }

    /** what a buffer was built to (MixinKeptMesh on MeshData) */
    public interface Mesh {
        @Nullable Taken ntmarms$parts();

        void ntmarms$parts(@Nullable Taken parts);
    }

    // ints a part: three rows of its matrix, three of its normals', its texture's scale and shift, paint, ids
    private static final int RECORD = 36, RECORD_BYTES = RECORD * 4;
    // parts a uniform block holds: a multiple of 256 bytes, what the offsets of blocks are to be aligned to at most
    private static final int BLOCK = 96, BLOCK_BYTES = BLOCK * RECORD_BYTES;
    // vertices the card's written ones have room for at first, and the most the room is doubled to by itself
    private static final int ROOM = 1 << 18, MOST_ROOM = 1 << 20;
    // vertices a store of parts holds, and the bytes of all stores after which they are let go and begun anew
    private static final int STORE = 1 << 16;
    private static final long MOST = 160L << 20;
    private static final int COPY_WRITE = 36663, UNIFORM = 35345, WRITTEN = 35982, STREAM = 35040, BINDING = 7;
    // written and read by the card alone: in its own memory (a stream one lies in the computer's)
    private static final int CARDS_OWN = 35046;

    // a part on the card: the vertex array of its store, its first vertex there
    private record Part(int store, int first, int count) {
    }

    /** the parts a buffer took, in their order */
    public static final class Taken {
        private int[] data = new int[8 * RECORD];
        private Part[] parts = new Part[8];
        private int count, age, vertices;
        // where the card wrote its vertices: the ring's memory they are in (0: not written) and their place there
        private int memory, place;
        private @Nullable Layout layout;
        /** the buffer holds nothing else (MixinKeptBuilder gives it an empty quad then) */
        public boolean alone;
        /** taken before anything was written to the buffer */
        public boolean first;

        private void clear() {
            java.util.Arrays.fill(parts, 0, count, null);
            count = vertices = memory = 0;
            layout = null;
            alone = first = false;
        }
    }

    // vertices as a format has them, written by the card: a ring, the vertex array over it, the program that writes
    private static final class Layout {
        final VertexFormat format;
        // a shader pack's: the ids of what is drawn, the quad's own normal, middle and tangent
        final boolean pack;
        final int stride;
        int program, at, vao, buffer, used, room = ROOM;
        // which memory the ring has now, counted from 1; the frame it was last changed in
        int memory = 1, changed;

        Layout(VertexFormat format, boolean pack) {
            this.format = format;
            this.pack = pack;
            this.stride = pack ? 56 : 36;
        }
    }

    private static final Map<float[], Part> PARTS = new IdentityHashMap<>();
    private static final Map<VertexFormat, Layout> LAYOUTS = new IdentityHashMap<>();
    private static final ArrayDeque<Taken> FREE = new ArrayDeque<>();
    // built to meshes and not drawn yet: written together when the first of them is drawn (Iris builds all of a pass first)
    private static final List<Taken> BUILT = new ArrayList<>();
    // vertex arrays and their buffers, in twos
    private static final List<int[]> STORES = new ArrayList<>();
    private static int storeUsed = STORE;
    private static long bytes;
    private static int age, params, frame;
    private static @Nullable ByteBuffer staging;
    private static volatile boolean stale;
    private static boolean failed;
    private static final float[] FACING = new float[9];
    private static @Nullable MethodHandle entity, blockEntity, item;

    private KeptParts() {
    }

    /** whether a type's buffers take parts */
    public static boolean takes(RenderType type) {
        return on && !failed && acup.ntmarms.compat.Feature.KEPT_PARTS.on() && !type.sortOnUpload() && type.mode() == VertexFormat.Mode.QUADS
                && type.format() == DefaultVertexFormat.NEW_ENTITY && RenderSystem.isOnRenderThread();
    }

    /** a part NTM writes to this buffer in one go: false when it is to be written */
    public static boolean keep(IBufferBuilderExtension buffer, float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff) {
        return buffer instanceof Buffer kept && kept.ntmarms$part(src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff);
    }

    /** a frame begins: the parts of models that are no more, or too many, let go (no buffer holds any now) */
    public static void frame() {
        frame++;
        BUILT.clear();
        if (stale || bytes > MOST || KeptQuads.many()) {
            stale = false;
            clear();
        }
    }

    /** the resources were loaded again */
    public static void reloaded() {
        stale = true;
    }

    /**
     * A part for a buffer of this format, put to those it took: the list, made with the first one; null when it is not
     * to be taken and nothing was.
     */
    public static @Nullable Taken take(@Nullable Taken to, VertexFormat format, float[] src, int stride, int count, PoseStack.Pose pose,
            int color, int overlay, int light, float uScale, float vScale, float uOff, float vOff) {
        if (failed || !PartMesh.fits(src, stride, count) || !(uScale > 0F) || !(vScale > 0F)) return null;
        try {
            Layout layout = layout(format);
            if (layout == null) return null;
            Part part = PARTS.get(src);
            if (part == null) {
                part = store(src, count);
                PARTS.put(src, part);
            } else if (part.count != count) return null;
            if (to == null) {
                to = FREE.poll();
                if (to == null) to = new Taken();
                to.age = age;
            }
            to.layout = layout;
            to.vertices += count;
            put(to, layout, part, pose, color, overlay, light, uScale, vScale, uOff, vOff);
            return to;
        } catch (RuntimeException | LinkageError e) {
            off(e);
            return null;
        }
    }

    private static void put(Taken to, Layout layout, Part part, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff) {
        if (to.count == to.parts.length) {
            to.parts = java.util.Arrays.copyOf(to.parts, to.count * 2);
            to.data = java.util.Arrays.copyOf(to.data, to.count * 2 * RECORD);
        }
        int[] d = to.data;
        int k = to.count * RECORD;
        Matrix4f m = pose.pose();
        row(d, k, m.m00(), m.m10(), m.m20(), m.m30());
        row(d, k + 4, m.m01(), m.m11(), m.m21(), m.m31());
        row(d, k + 8, m.m02(), m.m12(), m.m22(), m.m32());
        if (layout.pack) {
            float[] f = FACING;
            PartMesh.facing(m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22(), f, 0);
            row(d, k + 12, f[0], f[1], f[2], 0F);
            row(d, k + 16, f[3], f[4], f[5], 0F);
            row(d, k + 20, f[6], f[7], f[8], 0F);
        } else {
            Matrix3f n = pose.normal();
            row(d, k + 12, n.m00(), n.m10(), n.m20(), 0F);
            row(d, k + 16, n.m01(), n.m11(), n.m21(), 0F);
            row(d, k + 20, n.m02(), n.m12(), n.m22(), 0F);
        }
        row(d, k + 24, uScale, vScale, uOff, vOff);
        // the bytes red, green, blue, alpha, as the buffer has them
        d[k + 28] = color & 0xFF00FF00 | color >>> 16 & 0xFF | (color & 0xFF) << 16;
        d[k + 29] = overlay;
        d[k + 30] = light;
        // a normal is brought to length 1, but for a pose the game trusts to leave it so
        d[k + 31] = ((acup.ntmarms.mixin.mc.PoseNormalsAccess) (Object) pose).ntmarms$trusted() ? 1 : 0;
        if (layout.pack) ids(d, k + 32);
        else d[k + 32] = d[k + 33] = 0;
        d[k + 34] = d[k + 35] = 0;
        to.parts[to.count++] = part;
    }

    private static void row(int[] d, int k, float a, float b, float c, float e) {
        d[k] = Float.floatToRawIntBits(a);
        d[k + 1] = Float.floatToRawIntBits(b);
        d[k + 2] = Float.floatToRawIntBits(c);
        d[k + 3] = Float.floatToRawIntBits(e);
    }

    // what Iris says is drawn now, as it writes it into each vertex: entity, block entity, item, a short each
    private static void ids(int[] d, int k) {
        try {
            if (entity == null) {
                Class<?> c = Class.forName("net.irisshaders.iris.uniforms.CapturedRenderingState");
                Object now = c.getField("INSTANCE").get(null);
                var look = MethodHandles.publicLookup();
                var type = MethodType.methodType(int.class);
                blockEntity = look.findVirtual(c, "getCurrentRenderedBlockEntity", type).bindTo(now);
                item = look.findVirtual(c, "getCurrentRenderedItem", type).bindTo(now);
                entity = look.findVirtual(c, "getCurrentRenderedEntity", type).bindTo(now);
            }
            d[k] = (int) entity.invokeExact() & 0xFFFF | (int) blockEntity.invokeExact() << 16;
            d[k + 1] = (int) item.invokeExact() & 0xFFFF;
        } catch (Throwable e) {
            throw new IllegalStateException("Iris does not say what it draws", e);
        }
    }

    // how the card writes this format's vertices, or null: one it does not know
    private static @Nullable Layout layout(VertexFormat format) {
        Layout known = LAYOUTS.get(format);
        if (known != null || LAYOUTS.containsKey(format)) return known;
        List<String> names = format.getElementAttributeNames();
        List<String> game = List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal"), pack = new ArrayList<>(game);
        pack.addAll(List.of("iris_Entity", "mc_midTexCoord", "at_tangent"));
        Layout made = names.equals(game) ? new Layout(format, false) : names.equals(pack) ? new Layout(format, true) : null;
        if (made != null) make(made);
        LAYOUTS.put(format, made);
        return made;
    }

    private static void make(Layout l) {
        int shader = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        try (var in = Minecraft.getInstance().getResourceManager()
                .open(ResourceLocation.fromNamespaceAndPath("ntmarms", "shaders/program/kept_parts.vsh"))) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            GL20.glShaderSource(shader, l.pack ? text.replaceFirst("\n", "\n#define PACK\n") : text);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("kept_parts: " + GL20.glGetShaderInfoLog(shader));
        l.program = GL20.glCreateProgram();
        GL20.glAttachShader(l.program, shader);
        String[] out = l.pack ? new String[] { "outPosition", "outColor", "outTexture", "outOverlay", "outLight", "outNormal", "outIds", "outMiddle", "outTangent" }
                : new String[] { "outPosition", "outColor", "outTexture", "outOverlay", "outLight", "outNormal" };
        GL30.glTransformFeedbackVaryings(l.program, out, GL30.GL_INTERLEAVED_ATTRIBS);
        GL20.glLinkProgram(l.program);
        if (GL20.glGetProgrami(l.program, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("kept_parts: " + GL20.glGetProgramInfoLog(l.program));
        GL20.glDeleteShader(shader);
        l.at = GL20.glGetUniformLocation(l.program, "at");
        GL31.glUniformBlockBinding(l.program, GL31.glGetUniformBlockIndex(l.program, "Parts"), BINDING);
        l.vao = GlStateManager._glGenVertexArrays();
        l.buffer = GlStateManager._glGenBuffers();
        GlStateManager._glBindVertexArray(l.vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, l.buffer);
        GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, (long) l.room * l.stride, CARDS_OWN);
        // the format's own elements, at the places the card writes them to: whole fours of bytes
        int[] places = { 0, 12, 16, 24, 28, 32, 36, 44, 52 };
        var elements = l.format.getElements();
        for (int i = 0; i < elements.size(); i++) {
            GlStateManager._enableVertexAttribArray(i);
            elements.get(i).setupBufferState(i, places[i], l.stride);
        }
        VertexBuffer.unbind();
    }

    // a part's vertices to the card, in the store begun last when they fit
    private static Part store(float[] src, int count) {
        if (storeUsed + count > STORE) {
            int room = Math.max(STORE, count), vao = GlStateManager._glGenVertexArrays(), buffer = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, (long) room * PartMesh.FLOATS * 4, GL15.GL_STATIC_DRAW);
            int[] sizes = { 3, 2, 3, 3, 4, 2 };
            for (int i = 0, at = 0; i < sizes.length; at += sizes[i++] * 4) {
                GlStateManager._enableVertexAttribArray(i);
                GlStateManager._vertexAttribPointer(i, sizes[i], GL11.GL_FLOAT, false, PartMesh.FLOATS * 4, at);
            }
            VertexBuffer.unbind();
            STORES.add(new int[] { vao, buffer });
            bytes += (long) room * PartMesh.FLOATS * 4;
            storeUsed = 0;
        }
        int[] store = STORES.getLast();
        FloatBuffer data = staging(count * PartMesh.FLOATS * 4).asFloatBuffer();
        data.put(PartMesh.of(src, count)).flip();
        GL15.glBindBuffer(COPY_WRITE, store[1]);
        GL15.glBufferSubData(COPY_WRITE, (long) storeUsed * PartMesh.FLOATS * 4, data);
        GL15.glBindBuffer(COPY_WRITE, 0);
        Part part = new Part(store[0], storeUsed, count);
        storeUsed += count;
        return part;
    }

    private static ByteBuffer staging(int size) {
        if (staging == null || staging.capacity() < size) staging = ByteBuffer.allocateDirect(Math.max(size, 1 << 18)).order(ByteOrder.nativeOrder());
        return staging.clear();
    }

    /** a buffer with parts was built to a mesh */
    public static void built(Taken parts) {
        BUILT.add(parts);
    }

    /** before a mesh is drawn with the shader set: whether its parts were all there is to draw (the mesh is closed then) */
    public static boolean before(MeshData mesh) {
        Taken parts = ((Mesh) (Object) mesh).ntmarms$parts();
        if (parts == null || !parts.alone && !parts.first) return false;
        ((Mesh) (Object) mesh).ntmarms$parts(null);
        boolean alone = parts.alone;
        draw(parts);
        if (alone) mesh.close();
        return alone;
    }

    /** after it: the parts taken after something was written */
    public static void after(MeshData mesh) {
        Taken parts = ((Mesh) (Object) mesh).ntmarms$parts();
        if (parts == null) return;
        ((Mesh) (Object) mesh).ntmarms$parts(null);
        draw(parts);
    }

    private static void draw(Taken parts) {
        BUILT.remove(parts);
        try {
            ShaderInstance shader = RenderSystem.getShader();
            // a store let go since: nothing to draw them from
            if (parts.age != age || shader == null) return;
            Layout l = parts.layout;
            if (parts.memory != l.memory) write(parts, l);
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                    Minecraft.getInstance().getWindow());
            shader.apply();
            GlStateManager._glBindVertexArray(l.vao);
            // the quads' indices from the ring's place on
            int from = parts.place / 4 * 6, indices = parts.vertices / 4 * 6;
            var sequence = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            sequence.bind(from + indices);
            GlStateManager._drawElements(VertexFormat.Mode.QUADS.asGLMode, indices, sequence.type().asGLType, (long) from * sequence.type().bytes);
            shader.clear();
            VertexBuffer.unbind();
        } catch (RuntimeException | LinkageError e) {
            off(e);
        } finally {
            parts.clear();
            if (FREE.size() < 64) FREE.add(parts);
        }
    }

    // the card writes the moved vertices of these parts, and of all others built and not written that there is room for
    private static void write(Taken parts, Layout l) {
        if (l.used + parts.vertices > l.room) {
            // new memory for the ring: what is still drawn from the old one keeps it. A second time in a frame: too small
            int room = l.room;
            if (l.changed == frame && room < MOST_ROOM) room *= 2;
            while (room < parts.vertices) room *= 2;
            l.room = room;
            l.changed = frame;
            GL15.glBindBuffer(COPY_WRITE, l.buffer);
            GL15.glBufferData(COPY_WRITE, (long) room * l.stride, CARDS_OWN);
            GL15.glBindBuffer(COPY_WRITE, 0);
            l.used = 0;
            l.memory++;
        }
        List<Taken> now = new ArrayList<>();
        now.add(parts);
        int vertices = parts.vertices, records = parts.count;
        for (Taken t : BUILT) if (t.layout == l && t.age == age && t.memory != l.memory && l.used + vertices + t.vertices <= l.room) {
            now.add(t);
            vertices += t.vertices;
            records += t.count;
        }
        // each block's parts from a block's bytes on, the last one whole
        int length = (records + BLOCK - 1) / BLOCK * BLOCK_BYTES;
        ByteBuffer data = staging(length);
        var ints = data.asIntBuffer();
        for (Taken t : now) ints.put(t.data, 0, t.count * RECORD);
        data.limit(length);
        if (params == 0) params = GlStateManager._glGenBuffers();
        GL15.glBindBuffer(UNIFORM, params);
        GL15.glBufferData(UNIFORM, data, STREAM);
        com.mojang.blaze3d.shaders.ProgramManager.glUseProgram(l.program);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        GL30.glBindBufferRange(WRITTEN, 0, l.buffer, (long) l.used * l.stride, (long) vertices * l.stride);
        int store = 0, block = -1, i = 0;
        GL30.glBeginTransformFeedback(GL11.GL_POINTS);
        for (Taken t : now) {
            t.memory = l.memory;
            t.place = l.used;
            l.used += t.vertices;
            for (int k = 0; k < t.count; k++, i++) {
                Part part = t.parts[k];
                if (part.store != store) GlStateManager._glBindVertexArray(store = part.store);
                if (i / BLOCK != block) {
                    block = i / BLOCK;
                    GL30.glBindBufferRange(UNIFORM, BINDING, params, (long) block * BLOCK_BYTES, BLOCK_BYTES);
                }
                GL20.glUniform1i(l.at, i % BLOCK);
                GL11.glDrawArrays(GL11.GL_POINTS, part.first, part.count);
            }
        }
        GL30.glEndTransformFeedback();
        GL30.glBindBufferBase(WRITTEN, 0, 0);
        GL30.glBindBufferBase(UNIFORM, BINDING, 0);
        GL15.glBindBuffer(UNIFORM, 0);
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        com.mojang.blaze3d.shaders.ProgramManager.glUseProgram(0);
    }

    private static void off(Throwable why) {
        if (failed) return;
        failed = true;
        NtmArms.LOGGER.warn("[parts] NTM's models are written by the processor again", why);
    }

    // the stores let go; the programs and rings stay
    private static void clear() {
        for (int[] store : STORES) {
            GlStateManager._glDeleteBuffers(store[1]);
            GlStateManager._glDeleteVertexArrays(store[0]);
        }
        STORES.clear();
        PARTS.clear();
        KeptQuads.clear();
        storeUsed = STORE;
        bytes = 0;
        age++;
    }
}
