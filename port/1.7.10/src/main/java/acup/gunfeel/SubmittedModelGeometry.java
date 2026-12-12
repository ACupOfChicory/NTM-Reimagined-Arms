package acup.gunfeel;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

/**
 * The shapes in what a renderer draws by its own vertices, neither a model's boxes nor an OBJ group (26.2:
 * SubmittedModelGeometry, in front of the buffer a CustomGeometryRenderer writes to). On 1.7.10 such a renderer writes to
 * the Tessellator, which holds all its vertices until it draws: they are read out of it then ({@link #of}), nothing
 * stands between. The shapes are core's (SubmittedShapes); the baked ones are kept here by texture.
 */
final class SubmittedModelGeometry {
    private static final int MAX_VERTICES = SubmittedShapes.MAX_VERTICES, MAX_SHAPES = 2048;

    private static final class Key {
        private final @Nullable ResourceLocation texture;
        private final boolean shell;
        private final int generation;
        private final float[] data;

        Key(@Nullable ResourceLocation texture, boolean shell, int generation, float[] data) {
            this.texture = texture;
            this.shell = shell;
            this.generation = generation;
            this.data = data;
        }

        @Override
        public int hashCode() {
            return 31 * (31 * (31 * java.util.Objects.hashCode(texture) + (shell ? 1 : 0)) + generation) + Arrays.hashCode(data);
        }

        @Override
        public boolean equals(Object value) {
            return value instanceof Key key && shell == key.shell && generation == key.generation && java.util.Objects.equals(texture, key.texture)
                    && Arrays.equals(data, key.data);
        }
    }

    private static final Map<Key, ModelSurfaceGeometry> CACHE = new LinkedHashMap<>(128, .75F, true);
    private float[] vertices = new float[120];
    private int count;
    private boolean overflow;
    boolean ignored;

    /** what the Tessellator holds now, about to be drawn */
    static SubmittedModelGeometry of(Tessellator tessellator) {
        SubmittedModelGeometry g = new SubmittedModelGeometry();
        float[] data = DrawCapture.Raw.of(tessellator).data();
        g.overflow = data.length > MAX_VERTICES * 5;
        if (!g.overflow) {
            g.vertices = data;
            g.count = data.length / 5;
        }
        return g;
    }

    static void clear() {
        CACHE.clear();
    }

    void ignore() {
        ignored = true;
        count = 0;
    }

    void record(float x, float y, float z, float u, float v) {
        if (ignored) return;
        if (count >= MAX_VERTICES) {
            overflow = true;
            return;
        }
        if ((count + 1) * 5 > vertices.length) vertices = Arrays.copyOf(vertices, Math.min(MAX_VERTICES * 5, Math.max(120, vertices.length * 2)));
        int p = count++ * 5;
        vertices[p] = x;
        vertices[p + 1] = y;
        vertices[p + 2] = z;
        vertices[p + 3] = u;
        vertices[p + 4] = v;
    }

    /**
     * {@code mode}: GL's, as the Tessellator was started with; {@code ntm}: the geometry is NTM's own (its renderer is
     * NTM's): its pieces are outlined on their own (ModelMesh.grouped)
     */
    List<ModelBox> boxes(int mode, @Nullable ResourceLocation texture, boolean blended, boolean ntm, double x, double y, double z) {
        if (overflow) throw new IllegalArgumentException("too many vertices in a renderer's own geometry");
        return capture(recorded(), mode, texture, blended, ntm, x, y, z);
    }

    /** what is read off so far: x, y, z, u, v a vertex */
    float[] recorded() {
        return Arrays.copyOf(vertices, count * 5);
    }

    static List<ModelBox> capture(float[] raw, int mode, @Nullable ResourceLocation texture, boolean blended, double x, double y, double z) {
        return capture(raw, mode, texture, blended, false, x, y, z);
    }

    static List<ModelBox> capture(float[] raw, int mode, @Nullable ResourceLocation texture, boolean blended, boolean ntm, double x, double y, double z) {
        int stride = mode == GL11.GL_QUADS ? 4 : mode == GL11.GL_TRIANGLES ? 3 : 0;
        return SubmittedShapes.capture(raw, stride, texture, blended, ntm, x, y, z, SubmittedModelGeometry::geometry);
    }

    private static ModelSurfaceGeometry geometry(float[] raw, @Nullable ResourceLocation texture, boolean shell) {
        Key key = new Key(texture, shell, ModelTextureMask.generation(), raw);
        ModelSurfaceGeometry geometry = CACHE.get(key);
        if (geometry == null) {
            if (CACHE.size() >= MAX_SHAPES) CACHE.remove(CACHE.keySet().iterator().next());
            geometry = ModelSurfaceGeometry.bake(raw, shell ? null : ModelTextureMask.mask(texture));
            CACHE.put(key, geometry);
        }
        return geometry;
    }
}
