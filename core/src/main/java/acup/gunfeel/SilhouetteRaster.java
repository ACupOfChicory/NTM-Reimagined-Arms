package acup.gunfeel;

import org.joml.Matrix4f;

// The maths of the gun silhouette: the quads of a part placed, and the quads drawn to W x H ARGB pixels (SS x SS samples each).
final class SilhouetteRaster {
    static final int W = 192, H = 64;
    static final int SS = 2;
    static final int QUAD = 15;

    private SilhouetteRaster() {
    }

    static int quadCount(float[] q, int stride) {
        return q.length / stride / 4;
    }

    static int appendQuads(float[] q, int stride, Matrix4f place, float[] out, int o) {
        for (int f = 0; f + 4 * stride <= q.length; f += 4 * stride) {
            for (int c = 0; c < 4; c++) {
                int v = f + c * stride;
                org.joml.Vector3f a = place.transformPosition(new org.joml.Vector3f(q[v], q[v + 1], q[v + 2]));
                out[o++] = a.x;
                out[o++] = a.y;
                out[o++] = a.z;
            }
            org.joml.Vector3f n = place.transformDirection(new org.joml.Vector3f(q[f + 5], q[f + 6], q[f + 7])).normalize();
            out[o++] = n.x;
            out[o++] = n.y;
            out[o++] = n.z;
        }
        return o;
    }

    // the picture of quads (QUAD floats each: corners and normal, aligned frame)
    static int[] rasterize(float[] quads) {
        int w = W * SS, h = H * SS;
        float[] depth = new float[w * h];
        int[] shade = new int[w * h];
        java.util.Arrays.fill(depth, -Float.MAX_VALUE);
        // bounds of the parts as placed
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int f = 0; f + QUAD <= quads.length; f += QUAD) {
            for (int c = 0; c < 4; c++) {
                float y = quads[f + c * 3 + 1], z = quads[f + c * 3 + 2];
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        if (minY > maxY) return new int[W * H];
        float len = Math.max(maxZ - minZ, 1e-3F), tall = Math.max(maxY - minY, 1e-3F);
        float pad = 2F * SS;
        float scale = Math.min((w - 2 * pad) / len, (h - 2 * pad) / tall);
        float ox = (w - len * scale) / 2F, oy = (h - tall * scale) / 2F;
        // light from the viewer's upper left, slightly toward the screen
        float lx = 0.55F, ly = 0.75F, lz = -0.35F;

        for (int f = 0; f + QUAD <= quads.length; f += QUAD) {
            float nx = quads[f + 12], ny = quads[f + 13], nz = quads[f + 14];
            float diffuse = Math.abs(nx * lx + ny * ly + nz * lz);
            int grey = (int) (150 + 105 * Math.min(1F, diffuse));
            float[] sx = new float[4], sy = new float[4], sd = new float[4];
            for (int c = 0; c < 4; c++) {
                sx[c] = ox + (quads[f + c * 3 + 2] - minZ) * scale;
                sy[c] = oy + (maxY - quads[f + c * 3 + 1]) * scale;
                sd[c] = quads[f + c * 3];
            }
            tri(sx, sy, sd, 0, 1, 2, grey, depth, shade, w, h);
            tri(sx, sy, sd, 0, 2, 3, grey, depth, shade, w, h);
        }

        int[] image = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int a = 0, g = 0;
                for (int dy = 0; dy < SS; dy++) {
                    for (int dx = 0; dx < SS; dx++) {
                        int i = (y * SS + dy) * w + x * SS + dx;
                        if (shade[i] != 0) {
                            a++;
                            g += shade[i];
                        }
                    }
                }
                int n = SS * SS;
                int grey = a == 0 ? 0 : g / a;
                int alpha = a * 255 / n;
                image[y * W + x] = alpha << 24 | grey << 16 | grey << 8 | grey;
            }
        }
        return image;
    }

    private static void tri(float[] x, float[] y, float[] d, int a, int b, int c, int grey, float[] depth, int[] shade, int w, int h) {
        float area = (x[b] - x[a]) * (y[c] - y[a]) - (x[c] - x[a]) * (y[b] - y[a]);
        if (Math.abs(area) < 1e-6F) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(x[a], Math.min(x[b], x[c]))));
        int x1 = Math.min(w - 1, (int) Math.ceil(Math.max(x[a], Math.max(x[b], x[c]))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(y[a], Math.min(y[b], y[c]))));
        int y1 = Math.min(h - 1, (int) Math.ceil(Math.max(y[a], Math.max(y[b], y[c]))));
        for (int py = y0; py <= y1; py++) {
            for (int px = x0; px <= x1; px++) {
                float cx = px + 0.5F, cy = py + 0.5F;
                float w0 = ((x[b] - cx) * (y[c] - cy) - (x[c] - cx) * (y[b] - cy)) / area;
                float w1 = ((x[c] - cx) * (y[a] - cy) - (x[a] - cx) * (y[c] - cy)) / area;
                float w2 = 1F - w0 - w1;
                if (w0 < 0F || w1 < 0F || w2 < 0F) continue;
                float z = w0 * d[a] + w1 * d[b] + w2 * d[c];
                int i = py * w + px;
                if (z > depth[i]) {
                    depth[i] = z;
                    shade[i] = grey;
                }
            }
        }
    }
}
