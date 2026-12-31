package acup.ntmarms;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.hbm.interfaces.injected.BufferBuilderExtension;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.ntmarms.compat.Feature;

/**
 * NTM's models with a shader pack drawn without the processor moving their vertices. Without a pack Flywheel draws them;
 * with one they are written to the buffer all of a pass' models are in (StagedVertexBuffer), every vertex, for the
 * level and again for its shadows. Here a part leaves room for its vertices there, and once the buffer is on the card
 * the card writes them itself (KeptCard), as Iris would have them. What is drawn then, when and by which program is the
 * game's and Iris' own. Only the entities' quads that are not sorted; without a pack nothing is taken.
 */
public final class KeptParts {
    /** the stand's switch */
    public static volatile boolean on = true;

    /** a vertex builder (MixinKeptBuilder) */
    public interface Buffer {
        /** it writes to the shared buffer, not to be sorted */
        void ntmarms$staged();

        /** what it took, or null */
        @Nullable Taken ntmarms$taken();

        /** takes a part: false when it has to be written */
        boolean ntmarms$part(float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
                float uScale, float vScale, float uOff, float vOff);
    }

    /** a draw's place in the shared buffer (MixinKeptDraw) */
    public interface Draw {
        /** whether its vertices stay as they are written: quads, not sorted */
        boolean ntmarms$plain();

        /** bytes it has so far */
        int ntmarms$size();

        /** the byte it begins at, known once all is uploaded */
        int ntmarms$offset();
    }

    /** the parts a builder took, in their order, each with its first vertex there */
    public static final class Taken {
        private int[] data = new int[8 * KeptCard.RECORD], starts = new int[8];
        private KeptCard.Part[] parts = new KeptCard.Part[8];
        private int count;
        // the draw the builder's vertices went to, from this byte of it on
        private @Nullable Draw draw;
        private int from;
    }

    private static final ArrayDeque<Taken> FREE = new ArrayDeque<>();
    private static final String[] NAMES = { "Position", "Color", "UV0", "UV1", "UV2", "Normal", "iris_Entity", "mc_midTexCoord", "at_tangent" };
    private static final int[] PLACES = { 0, 12, 16, 24, 28, 32, 36, 44, 52 };
    private static KeptCard.@Nullable Writer writer;
    private static @Nullable VertexFormat known;
    private static boolean knownPack, failed;
    private static volatile boolean stale;

    private KeptParts() {
    }

    /** a part NTM writes to this buffer in one go: false when it is to be written */
    public static boolean keep(BufferBuilderExtension buffer, float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff) {
        return buffer instanceof Buffer kept && kept.ntmarms$part(src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff);
    }

    /** a frame begins: the parts of models that are no more, or too many, let go (none waits to be written now) */
    public static void frame() {
        if (!stale && !KeptCard.many()) return;
        stale = false;
        KeptCard.clear();
    }

    /** the resources were loaded again */
    public static void reloaded() {
        stale = true;
    }

    /** whether a builder of this format takes parts: Iris' entity vertices, laid out as the card writes them */
    public static boolean takes(VertexFormat format) {
        if (!on || failed || !Feature.KEPT_PARTS.on() || !RenderSystem.isOnRenderThread()) return false;
        if (format != known) {
            known = format;
            knownPack = format.getVertexSize() == 56 && format.getElements().size() == NAMES.length;
            for (int i = 0; knownPack && i < NAMES.length; i++) {
                var element = format.getElement(NAMES[i]);
                knownPack = element != null && element.offset() == PLACES[i];
            }
        }
        return knownPack;
    }

    /** A part for a builder, from its vertex start on, put to those it took: the list, made with the first; null: not taken. */
    public static @Nullable Taken take(@Nullable Taken to, int start, float[] src, int stride, int count, PoseStack.Pose pose,
            int color, int overlay, int light, float uScale, float vScale, float uOff, float vOff) {
        if (failed || !PartMesh.fits(src, stride, count) || !(uScale > 0F) || !(vScale > 0F)) return null;
        try {
            if (writer == null) writer = new KeptCard.Writer(true);
            KeptCard.Part part = KeptCard.part(src, count);
            if (part == null) return null;
            if (to == null) {
                to = FREE.poll();
                if (to == null) to = new Taken();
            }
            if (to.count == to.parts.length) {
                to.parts = java.util.Arrays.copyOf(to.parts, to.count * 2);
                to.starts = java.util.Arrays.copyOf(to.starts, to.count * 2);
                to.data = java.util.Arrays.copyOf(to.data, to.count * 2 * KeptCard.RECORD);
            }
            KeptCard.put(to.data, to.count * KeptCard.RECORD, true, pose, color, overlay, light, uScale, vScale, uOff, vOff);
            to.starts[to.count] = start;
            to.parts[to.count++] = part;
            return to;
        } catch (RuntimeException | LinkageError e) {
            off(e);
            return null;
        }
    }

    /** the builder is done: its vertices are the next of this draw */
    public static void placed(Taken parts, Draw draw) {
        parts.draw = draw;
        parts.from = draw.ntmarms$size();
    }

    /** the shared buffer is on the card, with room where these are to be */
    public static void write(List<Taken> all, GpuBuffer to) {
        try {
            int buffer = ((GlBuffer) to).handle(), stride = writer.stride;
            List<KeptCard.Run> runs = new ArrayList<>();
            for (Taken t : all) {
                long begin = (long) t.draw.ntmarms$offset() + t.from;
                for (int i = 0, k; i < t.count; i = k) {
                    int end = t.starts[i];
                    for (k = i; k < t.count && t.starts[k] == end; k++) end += t.parts[k].count();
                    runs.add(new KeptCard.Run(buffer, begin + (long) t.starts[i] * stride, end - t.starts[i], t.parts, t.data, i, k - i));
                }
            }
            // the game remembers what it set last: it is to find it so
            int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), array = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            KeptCard.write(writer, runs);
            GlStateManager._glUseProgram(program);
            GlStateManager._glBindVertexArray(array);
        } catch (RuntimeException | LinkageError e) {
            off(e);
        } finally {
            all.forEach(KeptParts::free);
            all.clear();
        }
    }

    /** not to be written after all, or written */
    public static void free(Taken t) {
        java.util.Arrays.fill(t.parts, 0, t.count, null);
        t.count = 0;
        t.draw = null;
        if (FREE.size() < 256) FREE.add(t);
    }

    private static void off(Throwable why) {
        if (failed) return;
        failed = true;
        KeptCard.told(why);
    }
}
