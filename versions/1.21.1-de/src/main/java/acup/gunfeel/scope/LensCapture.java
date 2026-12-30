package acup.gunfeel.scope;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** What is drawn of the gun and the arms in one frame, held back until it is known where the scope's lens is. */
final class LensCapture implements MultiBufferSource {
    // place, colour, texture, overlay, light, normal
    private static final int COLOR = 3, UV = 7, OVERLAY = 9, LIGHT = 11, NORMAL = 13, SIZE = 16;

    private record Run(RenderType type, List<float[]> vertices) {}

    private final List<Run> runs = new ArrayList<>();

    SubmitNodeCollector collector() {
        return SubmitNodeCollector.immediate(this);
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        if (runs.isEmpty() || runs.getLast().type != type) runs.add(new Run(type, new ArrayList<>()));
        return new Taker(runs.getLast().vertices);
    }

    /** draws it all, but for what is seen through {@code lens}; null: all */
    void draw(SubmitNodeCollector to, LensCut lens) {
        for (Run run : runs) if (!run.vertices.isEmpty()) to.submitCustomGeometry(new PoseStack(), run.type, (pose, buffer) -> {
            int corners = run.type.mode() == VertexFormat.Mode.QUADS ? 4 : run.type.mode() == VertexFormat.Mode.TRIANGLES ? 3 : 0;
            if (lens == null || corners == 0) {
                for (float[] v : run.vertices) put(buffer, v);
                return;
            }
            for (int i = 0; i + corners <= run.vertices.size(); i += corners)
                lens.cut(run.vertices.subList(i, i + corners).toArray(new float[0][]), piece -> pieces(buffer, piece, corners));
        });
    }

    // a polygon as the quads or the triangles its render type takes
    private static void pieces(VertexConsumer buffer, float[][] p, int corners) {
        if (p.length == corners) {
            for (float[] v : p) put(buffer, v);
            return;
        }
        for (int k = 1; k + 1 < p.length; k += corners - 2) {
            put(buffer, p[0]);
            put(buffer, p[k]);
            put(buffer, p[k + 1]);
            if (corners == 4) put(buffer, p[Math.min(k + 2, p.length - 1)]);
        }
    }

    private static void put(VertexConsumer to, float[] v) {
        to.addVertex(v[0], v[1], v[2]).setColor(Math.round(v[COLOR]), Math.round(v[COLOR + 1]), Math.round(v[COLOR + 2]), Math.round(v[COLOR + 3])).setUv(v[UV], v[UV + 1])
                .setUv1(Math.round(v[OVERLAY]), Math.round(v[OVERLAY + 1])).setUv2(Math.round(v[LIGHT]), Math.round(v[LIGHT + 1])).setNormal(v[NORMAL], v[NORMAL + 1], v[NORMAL + 2]);
    }

    private static final class Taker implements VertexConsumer {
        private final List<float[]> to;
        private float[] v = new float[SIZE];

        Taker(List<float[]> to) {
            this.to = to;
        }

        private VertexConsumer set(int at, float... values) {
            System.arraycopy(values, 0, v, at, values.length);
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            v = new float[SIZE];
            to.add(v);
            return set(0, x, y, z).setColor(255, 255, 255, 255);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return set(COLOR, r, g, b, a);
        }

        @Override
        public VertexConsumer setUv(float u, float w) {
            return set(UV, u, w);
        }

        @Override
        public VertexConsumer setUv1(int u, int w) {
            return set(OVERLAY, u, w);
        }

        @Override
        public VertexConsumer setUv2(int u, int w) {
            return set(LIGHT, u, w);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return set(NORMAL, x, y, z);
        }
    }
}
