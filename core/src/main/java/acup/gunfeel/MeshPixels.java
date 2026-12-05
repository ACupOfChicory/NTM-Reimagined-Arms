package acup.gunfeel;

import java.util.Map;
import org.jspecify.annotations.Nullable;

final class MeshPixels {
    private MeshPixels() {}
    // a texture shows nothing below this alpha (the cutout shaders drop it)
    static final int CLEAR = 26;
    interface WindowFactory<W extends Window> {
        W create(MeshTex of, java.util.function.BiPredicate<Float, Float> empty);
    }
    // a texture of its own (not an atlas): its pixels, which show (alpha CLEAR and up); windowed: its clear pixels are
    // glass, drawn as the second triangle `window` (Capture.tri)
    static class Image<W extends Window> implements MeshTex {
        final int w, h;
        private final boolean[] shown;
        private final int[] argb;
        private final boolean clear;
        private final Mask mask, glassMask;
        final @Nullable W window;

        Image(int w, int h, int[] argb, @Nullable String glass, WindowFactory<W> factory) {
            this.w = w;
            this.h = h;
            this.argb = argb;
            shown = new boolean[w * h];
            boolean any = false;
            for (int i = 0; i < w * h; i++) {
                shown[i] = (argb[i] >>> 24) >= CLEAR;
                any |= !shown[i];
            }
            clear = any;
            mask = new Mask(w, h, shown);
            // the window: clear pixels but those in the areas listed as empty
            boolean[] notGlass = shown;
            boolean anyGlass = any;
            java.util.function.BiPredicate<Float, Float> empty = null;
            if (glass != null && !MachineGlass.areas(glass).isEmpty()) {
                notGlass = new boolean[w * h];
                anyGlass = false;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    notGlass[y * w + x] = shown[y * w + x] || MachineGlass.emptyAt(glass, x, y);
                    anyGlass |= !notGlass[y * w + x];
                }
                empty = (u, v) -> MachineGlass.emptyAt(glass, Math.floorMod((int) Math.floor(u * w), w), Math.floorMod((int) Math.floor(v * h), h));
            }
            glassMask = notGlass == shown ? mask : new Mask(w, h, notGlass);
            window = glass != null && anyGlass ? factory.create(this, empty) : null;
        }

        private int at(float u, float v) {
            int x = Math.floorMod((int) Math.floor(u * w), w), y = Math.floorMod((int) Math.floor(v * h), h);
            return y * w + x;
        }

        public boolean opaque(float u, float v) {
            return shown[at(u, v)];
        }

        public int color(float u, float v) {
            return argb[at(u, v)];
        }

        public boolean seeThrough() {
            return clear;
        }

        public double[] grid() {
            return new double[] {0, 1.0 / w, 0, 1.0 / h};
        }

        boolean shown(int x, int y) {
            return shown[Math.floorMod(y, h) * w + Math.floorMod(x, w)];
        }

        // a triangle with these texture coordinates covers a clear pixel (more than a sliver of one)
        boolean clearIn(float[] uv) {
            return mask.covers(uv);
        }

        // ... a clear pixel that is glass
        boolean glassIn(float[] uv) {
            return glassMask.covers(uv);
        }
    }

    // which pixels of a texture show, and the clear ones counted for MachineGlass.covers
    static class Mask {
        final int w, h;
        private final boolean[] shown;
        // clear pixels in the rectangle from (0, 0) to (x, y), x and y not included ((w + 1) x (h + 1))
        private final int[] sum;
        private final Map<UvKey, Boolean> covers = new java.util.concurrent.ConcurrentHashMap<>();

        Mask(int w, int h, boolean[] shown) {
            this.w = w;
            this.h = h;
            this.shown = shown;
            sum = new int[(w + 1) * (h + 1)];
            for (int y = 0; y < h; y++) {
                int row = 0;
                for (int x = 0; x < w; x++) {
                    if (!shown[y * w + x]) row++;
                    sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row;
                }
            }
        }

        // uv: the triangle's coordinates in this texture, 0..1
        boolean covers(float[] uv) {
            UvKey key = new UvKey(uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]);
            Boolean had = covers.get(key);
            if (had != null) return had;
            boolean got = MachineGlass.covers(uv, w, h, shown, sum);
            if (covers.size() > 100_000) covers.clear();
            covers.put(key, got);
            return got;
        }
    }

    // equality written out as the record's own is (Float.compare): a port to Java 8 makes the record's of its own,
    // where NaN is not NaN and 0.0 is -0.0
    private record UvKey(float u0, float v0, float u1, float v1, float u2, float v2) {
        @Override
        public boolean equals(Object o) {
            return o instanceof UvKey k && Float.compare(u0, k.u0) == 0 && Float.compare(v0, k.v0) == 0 && Float.compare(u1, k.u1) == 0
                    && Float.compare(v1, k.v1) == 0 && Float.compare(u2, k.u2) == 0 && Float.compare(v2, k.v2) == 0;
        }

        @Override
        public int hashCode() {
            int r = Float.hashCode(u0);
            r = 31 * r + Float.hashCode(v0);
            r = 31 * r + Float.hashCode(u1);
            r = 31 * r + Float.hashCode(v1);
            r = 31 * r + Float.hashCode(u2);
            return 31 * r + Float.hashCode(v2);
        }
    }

    // a machine's windows: the clear pixels of its texture, as glass (the bullet pierces them as glass, holes stay)
    static class Window implements MeshTex {
        final MeshTex of;
        // its clear pixels listed as empty (MachineGlass areas), or null: none
        private final java.util.function.@Nullable BiPredicate<Float, Float> empty;

        Window(MeshTex of, java.util.function.@Nullable BiPredicate<Float, Float> empty) {
            this.of = of;
            this.empty = empty;
        }

        public boolean opaque(float u, float v) {
            return !of.opaque(u, v) && (empty == null || !empty.test(u, v));
        }

        public boolean seeThrough() {
            return true;
        }

        public double[] grid() {
            return of.grid();
        }

        public boolean glass() {
            return true;
        }
    }

}

