package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** ModelPaint gives what ModelShapes of 26.2 worked out by itself before (Old): the pixels, the panes, the shapes. */
class ModelPaintSameTest {
    /** a sprite anywhere on an atlas, its pixels' alpha given */
    private record Sprite(int id, String texture, int width, int height, int[] alphas, float u0, float u1, float v0, float v1) implements ModelPaint.Sprite {
        @Override public Object key() { return this; }
        @Override public boolean isTransparent(int x, int y) { return alphas[y * width + x] == 0; }
        @Override public int alpha(int x, int y) { return alphas[y * width + x]; }
        @Override public boolean equals(Object o) { return o instanceof Sprite s && s.id == id; }
        @Override public int hashCode() { return id; }
    }

    private static final class Old implements ShapeFill.Drawn {
        record Paint(Sprite sprite, boolean tinted, boolean window, boolean wire) {
        }

        static Paint paint(Sprite sprite, String namespace, String path, boolean tinted) {
            if (path.startsWith("block/water_")) return null;
            boolean machine = namespace.equals("hbm") && path.startsWith("block/models/");
            boolean window = (machine || WindowTextures.named(path)) && !MachineGlass.empty(sprite.texture());
            return new Paint(sprite, tinted, window, WireTextures.named(path));
        }

        static final int SOLID = 200;

        static boolean shown(Paint paint, int x, int y) {
            return paint.tinted() ? paint.sprite().alpha(x, y) >= SOLID : !paint.sprite().isTransparent(x, y);
        }

        static boolean pane(Paint paint, int x, int y) {
            if (shown(paint, x, y)) return false;
            return paint.window() || paint.tinted() && paint.sprite().alpha(x, y) > 0;
        }

        static BitSet clear(Paint p) {
            int w = p.sprite().width(), h = p.sprite().height();
            var out = new BitSet();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (!shown(p, x, y)) out.set(y * w + x);
            return out;
        }

        @Override
        public boolean opaque(Object sprite, float u, float v) {
            var paint = (Paint) sprite;
            var s = paint.sprite();
            var clear = clear(paint);
            if (clear.isEmpty()) return true;
            int w = s.width(), h = s.height();
            int x = Math.clamp((int) ((u - s.u0()) / (s.u1() - s.u0()) * w), 0, w - 1);
            int y = Math.clamp((int) ((v - s.v0()) / (s.v1() - s.v0()) * h), 0, h - 1);
            return !clear.get(y * w + x);
        }

        @Override
        public boolean clear(Object sprite, float[] u, float[] v) {
            var paint = (Paint) sprite;
            var s = paint.sprite();
            var clear = clear(paint);
            if (clear.isEmpty()) return false;
            int w = s.width(), h = s.height();
            float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
            for (int i = 0; i < u.length; i++) {
                float a = (u[i] - s.u0()) / (s.u1() - s.u0()), b = (v[i] - s.v0()) / (s.v1() - s.v0());
                u0 = Math.min(u0, a);
                u1 = Math.max(u1, a);
                v0 = Math.min(v0, b);
                v1 = Math.max(v1, b);
            }
            int x0 = Math.clamp((int) Math.floor(u0 * w + 0.05), 0, w - 1), x1 = Math.clamp((int) Math.ceil(u1 * w - 0.05) - 1, x0, w - 1);
            int y0 = Math.clamp((int) Math.floor(v0 * h + 0.05), 0, h - 1), y1 = Math.clamp((int) Math.ceil(v1 * h - 0.05) - 1, y0, h - 1);
            for (int y = y0; y <= y1; y++) {
                int next = clear.nextSetBit(y * w + x0);
                if (next >= 0 && next <= y * w + x1) return true;
            }
            return false;
        }

        @Override
        public boolean window(Object sprite) {
            return ((Paint) sprite).window() || ((Paint) sprite).tinted();
        }

        @Override
        public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
            var face = FaceMasks.surface(p, u, v, new View((Paint) sprite, glass), glass);
            return !glass && ((Paint) sprite).wire() && !clear((Paint) sprite).isEmpty() ? face.asWire() : face;
        }

        record View(Paint paint, boolean glass) implements FaceMasks.Sprite {
            @Override public Object key() { return paint; }
            @Override public int width() { return paint.sprite().width(); }
            @Override public int height() { return paint.sprite().height(); }
            @Override public String texture() { return paint.sprite().texture(); }
            @Override public boolean isTransparent(int x, int y) { return glass ? pane(paint, x, y) : !shown(paint, x, y); }
            @Override public float u0() { return paint.sprite().u0(); }
            @Override public float u1() { return paint.sprite().u1(); }
            @Override public float v0() { return paint.sprite().v0(); }
            @Override public float v1() { return paint.sprite().v1(); }
        }
    }

    private static final String[][] NAMES = {{"minecraft", "block/oak_planks"}, {"hbm", "block/pipe_mesh"}, {"create", "block/oak_window_top"},
            {"hbm", "block/models/machine"}, {"minecraft", "block/water_still"}, {"mod", "block/chain_link_glass"}};

    private static Sprite sprite(Random r, int id, String[] name) {
        int w = new int[] {16, 16, 32, 7}[r.nextInt(4)], h = new int[] {16, 32, 16, 5}[r.nextInt(4)], how = r.nextInt(4);
        int[] alphas = new int[w * h];
        for (int i = 0; i < alphas.length; i++)
            alphas[i] = how == 0 ? 255 : how == 1 ? r.nextBoolean() ? 255 : 0 : how == 2 ? r.nextInt(256) : i % w % 4 == 0 ? 255 : 0;
        float u = r.nextInt(60) / 64F, v = r.nextInt(60) / 64F;
        return new Sprite(id, name[0] + ":textures/" + name[1] + ".png", w, h, alphas, u, u + w / 1024F, v, v + h / 1024F);
    }

    // the faces of a box in the block, each with a part of the sprite, some turned over
    private static List<ShapeFill.Quad> box(Random r, Sprite s, Object paint) {
        float[] a = new float[3], b = new float[3];
        for (int i = 0; i < 3; i++) {
            a[i] = r.nextInt(8) / 16F;
            b[i] = a[i] + (1 + r.nextInt(8)) / 16F;
        }
        List<ShapeFill.Quad> out = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) for (float at : new float[] {a[axis], b[axis]}) {
            int i = (axis + 1) % 3, j = (axis + 2) % 3;
            float[] p = new float[12], u = new float[4], v = new float[4];
            float u0 = s.u0() + r.nextInt(9) / 16F * (s.u1() - s.u0()), u1 = s.u0() + (9 + r.nextInt(8)) / 16F * (s.u1() - s.u0());
            float v0 = s.v0() + r.nextInt(9) / 16F * (s.v1() - s.v0()), v1 = s.v0() + (9 + r.nextInt(8)) / 16F * (s.v1() - s.v0());
            for (int k = 0; k < 4; k++) {
                boolean far = k == 1 || k == 2, up = k >= 2;
                p[k * 3 + axis] = at;
                p[k * 3 + i] = far ? b[i] : a[i];
                p[k * 3 + j] = up ? b[j] : a[j];
                u[k] = far ? u1 : u0;
                v[k] = up ? v1 : v0;
            }
            out.add(new ShapeFill.Quad(p, u, v, paint));
        }
        return out;
    }

    @Test
    void theSameAsBefore() {
        Random r = new Random(54);
        Old old = new Old();
        List<double[]> block = List.of(new double[] {0, 0, 0, 1, 1, 1});
        int shapes = 0, hitboxes = 0, wires = 0, panes = 0;
        for (int n = 0; n < 600; n++) {
            String[] name = NAMES[n % NAMES.length];
            Sprite s = sprite(r, n, name);
            boolean tinted = r.nextBoolean();
            Old.Paint was = Old.paint(s, name[0], name[1], tinted);
            ModelPaint.Paint now = ModelPaint.of(s, name[0], name[1], tinted);
            assertEquals(was == null, now == null, name[1]);
            if (was == null) continue;
            assertEquals(old.window(was), ModelPaint.PIXELS.window(now));
            for (int i = 0; i < 40; i++) {
                float[] u = new float[3], v = new float[3];
                for (int k = 0; k < 3; k++) {
                    u[k] = s.u0() + (r.nextFloat() * 1.2F - 0.1F) * (s.u1() - s.u0());
                    v[k] = s.v0() + (r.nextFloat() * 1.2F - 0.1F) * (s.v1() - s.v0());
                }
                assertEquals(old.opaque(was, u[0], v[0]), ModelPaint.PIXELS.opaque(now, u[0], v[0]));
                assertEquals(old.clear(was, u, v), ModelPaint.PIXELS.clear(now, u, v));
            }
            long seed = r.nextLong();
            long[] a = ShapeFill.drawn(box(new Random(seed), s, was), block, old), b = ShapeFill.drawn(box(new Random(seed), s, now), block, ModelPaint.PIXELS);
            assertArrayEquals(a, b, name[1] + " " + n);
            if (a == null) {
                hitboxes++;
                continue;
            }
            shapes++;
            for (var face : ModelSurfaceBase.faces(a)) {
                if (face.glass()) panes++;
                if (face.wire()) wires++;
            }
        }
        // each of the ways was met
        assertTrue(shapes > 200 && panes > 100 && wires > 100, shapes + " shapes, " + hitboxes + " hitboxes, " + panes + " panes, " + wires + " wires");
    }
}
