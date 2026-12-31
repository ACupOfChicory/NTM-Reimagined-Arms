package acup.ntmarms.scope;

import net.minecraft.client.renderer.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? if >=26 {
import com.mojang.blaze3d.PrimitiveTopology;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//?} else {
/*import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;

/** What is drawn of the gun and the arms in one frame, held back until it is known where the scope's lens is. */
//? if >=26 {
final class LensCapture {
//?} else {
/*final class LensCapture implements MultiBufferSource {
*///?}
    // place, colour, texture, overlay, light, normal
    private static final int COLOR = 3, UV = 7, OVERLAY = 9, LIGHT = 11, NORMAL = 13, WIDTH = 16, SIZE = 17;

    /** {@code order}: 26.2's, what is drawn after what */
    private record Run(RenderType type, int order, List<float[]> vertices) {}

    private final List<Run> runs = new ArrayList<>();

    //? if >=26 {
    /** takes the gun's parts and the arms; what else a gun shows (its counter's figures) goes straight to {@code to} */
    SubmitNodeCollector collector(SubmitNodeCollector to) {
        return (SubmitNodeCollector) taking(to, to, SubmitNodeCollector.class, 0);
    }

    private Object taking(SubmitNodeCollector all, OrderedSubmitNodeCollector to, Class<?> shape, int order) {
        InvocationHandler h = (proxy, method, args) -> {
            String name = method.getName();
            if (method.getDeclaringClass() == Object.class) return switch (name) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> "LensCapture";
            };
            if (name.equals("order")) return taking(all, all.order((Integer) args[0]), OrderedSubmitNodeCollector.class, (Integer) args[0]);
            if (name.equals("submitCustomGeometry")) {
                ((SubmitNodeCollector.CustomGeometryRenderer) args[2]).render(((PoseStack) args[0]).last(), buffer((RenderType) args[1], order));
                return null;
            }
            if (name.equals("submitModel") && !method.isDefault()) {
                model((Model<?>) args[0], args[1], (PoseStack) args[2], buffer((RenderType) args[3], order), (Integer) args[4], (Integer) args[5], (Integer) args[6], (TextureAtlasSprite) args[7]);
                return null;
            }
            // the other forms of submitModel and submitModelPart end in the one above
            if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
            try {
                return method.invoke(to, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return Proxy.newProxyInstance(LensCapture.class.getClassLoader(), new Class<?>[] {shape}, h);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void model(Model model, Object state, PoseStack pose, VertexConsumer to, int light, int overlay, int tint, TextureAtlasSprite sprite) {
        if (!(model instanceof Model.Simple)) model.setupAnim(state);
        model.renderToBuffer(pose, sprite == null ? to : sprite.wrap(to), light, overlay, tint);
    }

    private VertexConsumer buffer(RenderType type, int order) {
        if (runs.isEmpty() || runs.getLast().type != type || runs.getLast().order != order) runs.add(new Run(type, order, new ArrayList<>()));
        return new Taker(runs.getLast().vertices);
    }

    private static OrderedSubmitNodeCollector at(SubmitNodeCollector to, Run run) {
        return run.order == 0 ? to : to.order(run.order);
    }

    private static int corners(RenderType type) {
        return type.primitiveTopology() == PrimitiveTopology.QUADS ? 4 : type.primitiveTopology() == PrimitiveTopology.TRIANGLES ? 3 : 0;
    }
    //?} else {
    /*SubmitNodeCollector collector(SubmitNodeCollector to) {
        return SubmitNodeCollector.immediate(this);
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        if (runs.isEmpty() || runs.getLast().type != type) runs.add(new Run(type, 0, new ArrayList<>()));
        return new Taker(runs.getLast().vertices);
    }

    private static SubmitNodeCollector at(SubmitNodeCollector to, Run run) {
        return to;
    }

    private static int corners(RenderType type) {
        return type.mode() == VertexFormat.Mode.QUADS ? 4 : type.mode() == VertexFormat.Mode.TRIANGLES ? 3 : 0;
    }
    *///?}

    /** draws it all, but for what is seen through {@code lens}; null: all */
    void draw(SubmitNodeCollector to, LensCut lens) {
        for (Run run : runs) if (!run.vertices.isEmpty()) at(to, run).submitCustomGeometry(new PoseStack(), run.type, (pose, buffer) -> {
            int corners = corners(run.type);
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
        //? if >=26 {
        // a format without it leaves it out
        to.setLineWidth(v[WIDTH]);
        //?}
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

        //? if >=26 {
        @Override
        public VertexConsumer setColor(int argb) {
            return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return set(WIDTH, width);
        }
        //?}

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
