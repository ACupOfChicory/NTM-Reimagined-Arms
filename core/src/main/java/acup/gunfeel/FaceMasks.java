package acup.gunfeel;

import java.util.*;

final class FaceMasks {
    private FaceMasks() {}
    interface Sprite {
        Object key();
        int width();
        int height();
        String texture();
        boolean isTransparent(int x, int y);
        float u0(); float u1(); float v0(); float v1();
    }
    static void clear() { MASKS.clear(); SPRITES.clear(); }
    // glass: the face of a machine's window, its clear pixels shown (MachineGlass)
    static ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Sprite sprite, boolean glass) {
        var contents = sprite;
        int w = contents.width(), h = contents.height();
        String texture = contents.texture();
        boolean areas = glass && !MachineGlass.areas(texture).isEmpty();
        // the sprite's mask is the same for each of its faces: read once a machine
        var key = new SpriteKey(sprite.key(), glass);
        long[] alpha = SPRITES.get(key);
        if (alpha == null) {
            alpha = new long[(w * h + 63) / 64];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                // a window shows its clear pixels, but those in an area listed as empty
                if (contents.isTransparent(x, y) == glass && !(areas && MachineGlass.emptyAt(texture, x, y))) {
                    int k = x + w * y;
                    alpha[k >> 6] |= 1L << (k & 63);
                }
            }
            if (solid(alpha, w * h)) alpha = SOLID;
            SPRITES.put(key, alpha);
        }
        if (alpha == SOLID) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1}, glass);
        double[] uv = new double[6];
        for (int i = 0; i < 3; i++) {
            uv[2 * i] = (u[i] - sprite.u0()) / (sprite.u1() - sprite.u0()) * w;
            uv[2 * i + 1] = (v[i] - sprite.v0()) / (sprite.v1() - sprite.v0()) * h;
        }
        return new ModelSurfaceBase.Face(p, uv, w, h, alpha, glass);
    }

    // Rendered geometry: transparency in the texture's own grid, without client objects.
    static ModelSurfaceBase.Face surface(double[] p, float[] texUv, MeshTex tex, boolean glass) {
        if (!tex.seeThrough()) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1});
        double[] grid = tex.grid();
        double minU = Math.min(texUv[0], Math.min(texUv[2], texUv[4]));
        double maxU = Math.max(texUv[0], Math.max(texUv[2], texUv[4]));
        double minV = Math.min(texUv[1], Math.min(texUv[3], texUv[5]));
        double maxV = Math.max(texUv[1], Math.max(texUv[3], texUv[5]));
        double du = grid == null ? Math.max(1e-8, (maxU - minU) / 64) : grid[1];
        double dv = grid == null ? Math.max(1e-8, (maxV - minV) / 64) : grid[3];
        double u0 = grid == null ? minU : grid[0] + Math.floor((minU - grid[0]) / du) * du;
        double v0 = grid == null ? minV : grid[2] + Math.floor((minV - grid[2]) / dv) * dv;
        int w = Math.max(1, (int) Math.ceil((maxU - u0) / du));
        int h = Math.max(1, (int) Math.ceil((maxV - v0) / dv));
        // the two triangles of a quad, and the same part posed again, read the same pixels: read once
        var key = new MaskKey(tex, u0, v0, du, dv, w, h);
        long[] alpha = MASKS.get(key);
        if (alpha == null) {
            alpha = new long[(w * h + 63) / 64];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                if (tex.opaque((float) (u0 + (x + .5) * du), (float) (v0 + (y + .5) * dv))) {
                    int k = x + w * y;
                    alpha[k >> 6] |= 1L << (k & 63);
                }
            }
            if (solid(alpha, w * h)) alpha = SOLID;
            MASKS.put(key, alpha);
        }
        if (alpha == SOLID) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1}, glass);
        double[] uv = new double[6];
        for (int i = 0; i < 3; i++) {
            uv[2 * i] = (texUv[2 * i] - u0) / du;
            uv[2 * i + 1] = (texUv[2 * i + 1] - v0) / dv;
        }
        return new ModelSurfaceBase.Face(p, uv, w, h, alpha, glass);
    }

    // equality written out as the record's own is (Double.compare): a port to Java 8 makes the record's of its own,
    // where NaN is not NaN and 0.0 is -0.0
    private record MaskKey(MeshTex tex, double u0, double v0, double du, double dv, int w, int h) {
        @Override
        public boolean equals(Object o) {
            return o instanceof MaskKey k && java.util.Objects.equals(tex, k.tex) && Double.compare(u0, k.u0) == 0 && Double.compare(v0, k.v0) == 0
                    && Double.compare(du, k.du) == 0 && Double.compare(dv, k.dv) == 0 && w == k.w && h == k.h;
        }

        @Override
        public int hashCode() {
            int r = java.util.Objects.hashCode(tex);
            r = 31 * r + Double.hashCode(u0);
            r = 31 * r + Double.hashCode(v0);
            r = 31 * r + Double.hashCode(du);
            r = 31 * r + Double.hashCode(dv);
            return 31 * (31 * r + w) + h;
        }
    }

    private record SpriteKey(Object sprite, boolean glass) {
    }

    private static final long[] SOLID = {};
    private static final Map<SpriteKey, long[]> SPRITES = new java.util.concurrent.ConcurrentHashMap<>();
    // the masks read lately (emptied after each machine taken)
    private static final Map<MaskKey, long[]> MASKS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean solid(long[] alpha, int pixels) {
        for (int i = 0; i < pixels; i++) if ((alpha[i >> 6] >>> (i & 63) & 1L) == 0) return false;
        return true;
    }

}

