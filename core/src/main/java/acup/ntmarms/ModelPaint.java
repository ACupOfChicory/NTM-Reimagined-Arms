package acup.ntmarms;

import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * A block's model as a bullet meets it (ShapeFill.drawn): which pixels of its sprites are the thing itself, which are a
 * pane of glass and which a gap. The version gives the sprites.
 */
final class ModelPaint implements ShapeFill.Drawn {
    static final ModelPaint PIXELS = new ModelPaint();

    private ModelPaint() {
    }

    /** A sprite of the version's; two of the same one are equal. */
    interface Sprite extends FaceMasks.Sprite {
        /** how opaque the pixel's colour is, 0 to 255 */
        int alpha(int x, int y);
    }

    /**
     * A sprite as a face is drawn with it. {@code tinted}: in the translucent layer, where a half clear pixel shows as
     * such; {@code window}: its clear pixels are glass; {@code wire}: its shown ones are a wire mesh's.
     */
    record Paint(Sprite sprite, boolean tinted, boolean window, boolean wire) {
    }

    /** the paint of a sprite of this name ("hbm", "block/pipe_mesh"), or null: such a face stops no bullet (a cauldron's water) */
    static @Nullable Paint of(Sprite sprite, String namespace, String path, boolean tinted) {
        if (path.startsWith("block/water_")) return null;
        boolean machine = namespace.equals("hbm") && path.startsWith("block/models/");
        boolean window = (machine || WindowTextures.named(path)) && !MachineGlass.empty(sprite.texture());
        return new Paint(sprite, tinted, window, WireTextures.named(path));
    }

    // a pixel of the translucent layer at least so opaque is the thing itself, a fainter one glass
    private static final int SOLID = 200;

    private static boolean shown(Paint paint, int x, int y) {
        return paint.tinted() ? paint.sprite().alpha(x, y) >= SOLID : !paint.sprite().isTransparent(x, y);
    }

    private static boolean pane(Paint paint, int x, int y) {
        if (shown(paint, x, y)) return false;
        return paint.window() || paint.tinted() && paint.sprite().alpha(x, y) > 0;
    }

    // which pixels of a sprite are not shown; empty: none (most sprites)
    private static final Map<Paint, BitSet> CLEAR = new ConcurrentHashMap<>();

    /** the sprites are other ones now */
    static void forget() {
        CLEAR.clear();
    }

    private static BitSet clear(Paint paint) {
        return CLEAR.computeIfAbsent(paint, p -> {
            int w = p.sprite().width(), h = p.sprite().height();
            BitSet out = new BitSet();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (!shown(p, x, y)) out.set(y * w + x);
            return out;
        });
    }

    private static int clamp(int at, int least, int most) {
        return Math.max(least, Math.min(most, at));
    }

    @Override
    public boolean opaque(Object sprite, float u, float v) {
        Paint paint = (Paint) sprite;
        Sprite s = paint.sprite();
        BitSet clear = clear(paint);
        if (clear.isEmpty()) return true;
        int w = s.width(), h = s.height();
        int x = clamp((int) ((u - s.u0()) / (s.u1() - s.u0()) * w), 0, w - 1);
        int y = clamp((int) ((v - s.v0()) / (s.v1() - s.v0()) * h), 0, h - 1);
        return !clear.get(y * w + x);
    }

    @Override
    public boolean clear(Object sprite, float[] u, float[] v) {
        Paint paint = (Paint) sprite;
        Sprite s = paint.sprite();
        BitSet clear = clear(paint);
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
        // a corner lies on a pixel's edge, or a rounding error off it
        int x0 = clamp((int) Math.floor(u0 * w + 0.05), 0, w - 1), x1 = clamp((int) Math.ceil(u1 * w - 0.05) - 1, x0, w - 1);
        int y0 = clamp((int) Math.floor(v0 * h + 0.05), 0, h - 1), y1 = clamp((int) Math.ceil(v1 * h - 0.05) - 1, y0, h - 1);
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
        Paint paint = (Paint) sprite;
        ModelSurfaceBase.Face face = FaceMasks.surface(p, u, v, new View(paint, glass), glass);
        // a sheet without a gap is no mesh, whatever its name
        return !glass && paint.wire() && !clear(paint).isEmpty() ? face.asWire() : face;
    }

    // the sprite as FaceMasks reads it: the pixels it takes for a face of glass are the panes, for any other the shown ones
    private record View(Paint paint, boolean glass) implements FaceMasks.Sprite {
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
