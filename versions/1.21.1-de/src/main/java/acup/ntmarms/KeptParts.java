package acup.ntmarms;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL15;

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

    private static final int RECORD = KeptCard.RECORD;
    // vertices the card's written ones have room for at first, and the most the room is doubled to by itself
    private static final int ROOM = 1 << 18, MOST_ROOM = 1 << 20;
    private static final int COPY_WRITE = 36663;
    // written and read by the card alone: in its own memory (a stream one lies in the computer's)
    private static final int CARDS_OWN = 35046;

    /** the parts a buffer took, in their order */
    public static final class Taken {
        private int[] data = new int[8 * RECORD];
        private KeptCard.Part[] parts = new KeptCard.Part[8];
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
        final KeptCard.Writer writer;
        final int stride;
        int vao, buffer, used, room = ROOM;
        // which memory the ring has now, counted from 1; the frame it was last changed in
        int memory = 1, changed;

        Layout(VertexFormat format, boolean pack) {
            this.format = format;
            this.writer = new KeptCard.Writer(pack);
            this.stride = writer.stride;
        }
    }

    private static final Map<VertexFormat, Layout> LAYOUTS = new IdentityHashMap<>();
    private static final ArrayDeque<Taken> FREE = new ArrayDeque<>();
    // built to meshes and not drawn yet: written together when the first of them is drawn (Iris builds all of a pass first)
    private static final List<Taken> BUILT = new ArrayList<>();
    private static int age, frame;
    private static volatile boolean stale;
    private static boolean failed;

    private KeptParts() {
    }

    /** whether a type's buffers take parts */
    public static boolean takes(RenderType type) {
        return on && !failed && acup.ntmarms.compat.Feature.KEPT_PARTS.on() && !type.sortOnUpload() && type.mode() == VertexFormat.Mode.QUADS
                && type.format() == DefaultVertexFormat.NEW_ENTITY && RenderSystem.isOnRenderThread() && KeptCard.can();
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
        if (stale || KeptCard.many() || KeptQuads.many()) {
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
            KeptCard.Part part = KeptCard.part(src, count);
            if (part == null) return null;
            if (to == null) {
                to = FREE.poll();
                if (to == null) to = new Taken();
                to.age = age;
            }
            to.layout = layout;
            to.vertices += count;
            if (to.count == to.parts.length) {
                to.parts = java.util.Arrays.copyOf(to.parts, to.count * 2);
                to.data = java.util.Arrays.copyOf(to.data, to.count * 2 * RECORD);
            }
            KeptCard.put(to.data, to.count * RECORD, layout.writer.pack, pose, color, overlay, light, uScale, vScale, uOff, vOff);
            to.parts[to.count++] = part;
            return to;
        } catch (RuntimeException | LinkageError e) {
            off(e);
            return null;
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
        List<KeptCard.Run> now = new ArrayList<>();
        place(parts, l, now);
        for (Taken t : BUILT) if (t.layout == l && t.age == age && t.memory != l.memory && l.used + t.vertices <= l.room) place(t, l, now);
        KeptCard.write(l.writer, now);
    }

    private static void place(Taken t, Layout l, List<KeptCard.Run> to) {
        t.memory = l.memory;
        t.place = l.used;
        l.used += t.vertices;
        to.add(new KeptCard.Run(l.buffer, (long) t.place * l.stride, t.vertices, t.parts, t.data, 0, t.count));
    }

    private static void off(Throwable why) {
        if (failed) return;
        failed = true;
        KeptCard.told(why);
    }

    // the parts let go; the programs and rings stay
    private static void clear() {
        KeptCard.clear();
        KeptQuads.clear();
        age++;
    }
}
