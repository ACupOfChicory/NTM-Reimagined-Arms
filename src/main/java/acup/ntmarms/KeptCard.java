package acup.ntmarms;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3fc;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Parts of models on the graphics card and the program that writes them moved into a buffer of vertices, as the game's
 * or Iris' entity format has them. What takes the parts and where they are written is each version's own (KeptParts).
 * A compute program with a barrier after it: what transform feedback wrote was drawn on an AMD card before all of it was
 * there (items flickered in the inventory). A card without them (OpenGL 4.3) has the processor write as ever.
 */
public final class KeptCard {
    // ints a part: three rows of its matrix, three of its normals', its texture's scale and shift, paint, ids
    static final int RECORD = 36;
    // parts a uniform block holds: a multiple of 256 bytes, what the offsets of blocks are to be aligned to at most
    private static final int BLOCK = 96, BLOCK_BYTES = BLOCK * RECORD * 4;
    // vertices a store of parts holds, and the bytes of all stores after which they are let go and begun anew
    private static final int STORE = 1 << 16;
    private static final long MOST = 160L << 20;
    private static final int COPY_WRITE = 36663, UNIFORM = 35345, STREAM = 35040;
    // the last binding every card has: the game counts its own from the first
    private static final int BINDING = 35;
    // vertices one call of the program writes
    private static final int GROUP = 64;

    /** a part on the card: its store, its first vertex there */
    record Part(int store, int first, int count) {
    }

    /** parts one after another, to be written from a place of a buffer on; data: RECORD ints each, from the from-th */
    record Run(int buffer, long at, int vertices, Part[] parts, int[] data, int from, int count) {
    }

    /** writes the game's entity vertices, 36 bytes each, or a shader pack's, 56: with the ids, middle and tangent */
    static final class Writer {
        final boolean pack;
        final int stride;
        private int program, at, first, count, to;

        Writer(boolean pack) {
            this.pack = pack;
            this.stride = pack ? 56 : 36;
            make();
        }

        private void make() {
            int shader = GL20.glCreateShader(GL43.GL_COMPUTE_SHADER);
            try (var in = Minecraft.getInstance().getResourceManager()
                    .open(Identifier.fromNamespaceAndPath("ntmarms", "shaders/program/kept_parts.csh"))) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                GL20.glShaderSource(shader, pack ? text.replaceFirst("\n", "\n#define PACK\n") : text);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            GL20.glCompileShader(shader);
            if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("kept_parts: " + GL20.glGetShaderInfoLog(shader));
            program = GL20.glCreateProgram();
            GL20.glAttachShader(program, shader);
            GL20.glLinkProgram(program);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("kept_parts: " + GL20.glGetProgramInfoLog(program));
            GL20.glDeleteShader(shader);
            at = GL20.glGetUniformLocation(program, "at");
            first = GL20.glGetUniformLocation(program, "first");
            count = GL20.glGetUniformLocation(program, "count");
            to = GL20.glGetUniformLocation(program, "to");
            if (storage == 0) storage = GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) - 2;
            GL43.glShaderStorageBlockBinding(program, GL43.glGetProgramResourceIndex(program, GL43.GL_SHADER_STORAGE_BLOCK, "Kept"), storage);
            GL43.glShaderStorageBlockBinding(program, GL43.glGetProgramResourceIndex(program, GL43.GL_SHADER_STORAGE_BLOCK, "Moved"), storage + 1);
            GL31.glUniformBlockBinding(program, GL31.glGetUniformBlockIndex(program, "Parts"), BINDING);
        }
    }

    private static final Map<float[], Part> PARTS = new IdentityHashMap<>();
    // the first of the card's last two storage bindings (shader packs count theirs from the first), known with a program
    private static int storage;
    // the buffers of parts
    private static final List<Integer> STORES = new ArrayList<>();
    private static int storeUsed = STORE;
    private static long bytes;
    private static int params;
    private static @Nullable Boolean can;
    private static @Nullable ByteBuffer staging;
    private static final float[] FACING = new float[9];
    private static @Nullable MethodHandle entity, blockEntity, item;

    private KeptCard() {
    }

    /** the part of these vertices, sent to the card the first time; null: another part of the same array is there */
    static @Nullable Part part(float[] src, int count) {
        Part part = PARTS.get(src);
        if (part == null) {
            part = store(src, count);
            PARTS.put(src, part);
        }
        return part.count == count ? part : null;
    }

    /** how a part is to be written, as RECORD ints from k on; pack: for a writer of a shader pack's vertices */
    static void put(int[] d, int k, boolean pack, PoseStack.Pose pose, int color, int overlay, int light, float uScale, float vScale, float uOff, float vOff) {
        Matrix4fc m = pose.pose();
        row(d, k, m.m00(), m.m10(), m.m20(), m.m30());
        row(d, k + 4, m.m01(), m.m11(), m.m21(), m.m31());
        row(d, k + 8, m.m02(), m.m12(), m.m22(), m.m32());
        if (pack) {
            float[] f = FACING;
            PartMesh.facing(m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22(), f, 0);
            row(d, k + 12, f[0], f[1], f[2], 0F);
            row(d, k + 16, f[3], f[4], f[5], 0F);
            row(d, k + 20, f[6], f[7], f[8], 0F);
        } else {
            Matrix3fc n = pose.normal();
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
        if (pack) ids(d, k + 32);
        else d[k + 32] = d[k + 33] = 0;
        d[k + 34] = d[k + 35] = 0;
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

    // a part's vertices to the card, in the store begun last when they fit
    private static Part store(float[] src, int count) {
        if (storeUsed + count > STORE) {
            int room = Math.max(STORE, count), buffer = GlStateManager._glGenBuffers();
            GL15.glBindBuffer(COPY_WRITE, buffer);
            GL15.glBufferData(COPY_WRITE, (long) room * PartMesh.FLOATS * 4, GL15.GL_STATIC_DRAW);
            STORES.add(buffer);
            bytes += (long) room * PartMesh.FLOATS * 4;
            storeUsed = 0;
        }
        int store = STORES.getLast();
        FloatBuffer data = staging(count * PartMesh.FLOATS * 4).asFloatBuffer();
        data.put(PartMesh.of(src, count)).flip();
        GL15.glBindBuffer(COPY_WRITE, store);
        GL15.glBufferSubData(COPY_WRITE, (long) storeUsed * PartMesh.FLOATS * 4, data);
        GL15.glBindBuffer(COPY_WRITE, 0);
        Part part = new Part(store, storeUsed, count);
        storeUsed += count;
        return part;
    }

    private static ByteBuffer staging(int size) {
        if (staging == null || staging.capacity() < size) staging = ByteBuffer.allocateDirect(Math.max(size, 1 << 18)).order(ByteOrder.nativeOrder());
        return staging.clear();
    }

    /** whether the card can: a compute program, buffers it writes, a barrier (asked on the render thread) */
    static boolean can() {
        if (can == null) can = GL.getCapabilities().OpenGL43;
        return can;
    }

    /** The card writes these runs; whatever is drawn after sees them whole. No program is left bound. */
    static void write(Writer w, List<Run> runs) {
        int records = 0;
        for (Run r : runs) records += r.count;
        if (records == 0) return;
        // each block's parts from a block's bytes on, the last one whole
        int length = (records + BLOCK - 1) / BLOCK * BLOCK_BYTES;
        ByteBuffer data = staging(length);
        var ints = data.asIntBuffer();
        for (Run r : runs) ints.put(r.data, r.from * RECORD, r.count * RECORD);
        data.limit(length);
        if (params == 0) params = GlStateManager._glGenBuffers();
        GL15.glBindBuffer(UNIFORM, params);
        GL15.glBufferData(UNIFORM, data, STREAM);
        GlStateManager._glUseProgram(w.program);
        int store = 0, written = 0, block = -1, i = 0;
        for (Run r : runs) {
            if (r.buffer != written) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, storage + 1, written = r.buffer);
            int to = Math.toIntExact(r.at / 4);
            for (int k = 0; k < r.count; k++, i++) {
                Part part = r.parts[r.from + k];
                if (part.store != store) GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, storage, store = part.store);
                if (i / BLOCK != block) {
                    block = i / BLOCK;
                    GL30.glBindBufferRange(UNIFORM, BINDING, params, (long) block * BLOCK_BYTES, BLOCK_BYTES);
                }
                GL20.glUniform1i(w.at, i % BLOCK);
                GL20.glUniform1i(w.first, part.first);
                GL20.glUniform1i(w.count, part.count);
                GL20.glUniform1i(w.to, to);
                GL43.glDispatchCompute((part.count + GROUP - 1) / GROUP, 1, 1);
                to += part.count * w.stride / 4;
            }
        }
        GL42.glMemoryBarrier(GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, storage, 0);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, storage + 1, 0);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        GL30.glBindBufferBase(UNIFORM, BINDING, 0);
        GL15.glBindBuffer(UNIFORM, 0);
        GlStateManager._glUseProgram(0);
    }

    /** something failed: from now on the vertices are written as ever */
    static void told(Throwable why) {
        NtmArms.LOGGER.warn("[parts] NTM's models are written by the processor again", why);
    }

    static boolean many() {
        return bytes > MOST;
    }

    /** the stores let go: no part got before is to be written any more */
    static void clear() {
        for (int store : STORES) GlStateManager._glDeleteBuffers(store);
        STORES.clear();
        PARTS.clear();
        storeUsed = STORE;
        bytes = 0;
    }
}
