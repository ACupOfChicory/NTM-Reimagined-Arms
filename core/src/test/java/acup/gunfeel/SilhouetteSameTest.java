package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Random;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class SilhouetteSameTest {
    // Original 26.2 maths; only the image storage is replaced.
    private static final class Old {
        static final int W = 192, H = 64;
        private static final int SS = 2;

        private static final class GroupObject {
            static int STRIDE;
            final float[] data;

            GroupObject(float[] data) {
                this.data = data;
            }

            float[] quads(boolean ignored) {
                return data;
            }
        }

        private record Model(GroupObject[] groups) {
        }

        private record GunGeometry(BitSet parts, Model model, Matrix4f toAligned, Matrix4f[] partRest) {
        }

    // the drawn quads in the aligned frame, 15 floats each: 4 corners (x, y, z) and the face normal (nx, ny, nz)
    static float[] quads(GunGeometry geo) {
        int count = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1))
            count += geo.model.groups[p].quads(false).length / GroupObject.STRIDE / 4;
        float[] out = new float[count * QUAD];
        int o = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1)) {
            float[] q = geo.model.groups[p].quads(false);
            org.joml.Matrix4f place = place(geo, p);
            for (int f = 0; f + 4 * GroupObject.STRIDE <= q.length; f += 4 * GroupObject.STRIDE) {
                for (int c = 0; c < 4; c++) {
                    int v = f + c * GroupObject.STRIDE;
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
        }
        return out;
    }

    private static final int QUAD = 15;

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

    // the part where NTM draws it at rest (e.g. a shell sunk into the receiver), in the aligned frame
    private static org.joml.Matrix4f place(GunGeometry geo, int part) {
        org.joml.Matrix4f m = new org.joml.Matrix4f().set(geo.toAligned);
        return geo.partRest[part] != null ? m.mul(geo.partRest[part]) : m;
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

    private static int[] samePicture(float[] quads) {
        int[] expected = Old.rasterize(quads);
        int[] actual = SilhouetteRaster.rasterize(quads);
        assertEquals(Old.W * Old.H, actual.length);
        assertArrayEquals(expected, actual);
        return actual;
    }

    private static boolean nonempty(int[] pixels) {
        for (int pixel : pixels) if (pixel != 0) return true;
        return false;
    }

    private static void rawBits(float[] expected, float[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(Float.floatToRawIntBits(expected[i]), Float.floatToRawIntBits(actual[i]), "float " + i);
        }
    }

    private static float[] quad(float depth, float y, float z, float height, float length) {
        return new float[] {
                depth, y, z, depth, y + height, z,
                depth, y + height, z + length, depth, y, z + length,
                .55F, .75F, -.35F
        };
    }

    @Test
    void emptyAndIncompleteInputsAreTransparent() {
        assertEquals(Old.W, SilhouetteRaster.W);
        assertEquals(Old.H, SilhouetteRaster.H);
        assertEquals(Old.SS, SilhouetteRaster.SS);
        assertEquals(Old.QUAD, SilhouetteRaster.QUAD);
        for (int length = 0; length < Old.QUAD; length++) {
            float[] q = new float[length];
            Arrays.fill(q, Float.NaN);
            assertFalse(nonempty(samePicture(q)));
        }
    }

    @Test
    void degenerateTrianglesAndNanNormalsMatch() {
        float[][] degenerate = {
                new float[15],
                quad(1, -2, -3, 0, 6),
                quad(1, -2, -3, 4, 0),
                {0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 1, 0, 0}
        };
        for (float[] q : degenerate) assertFalse(nonempty(samePicture(q)));
        for (int axis = 12; axis < 15; axis++) {
            float[] q = quad(1, -2, -3, 4, 6);
            q[axis] = Float.intBitsToFloat(0x7fc12345);
            assertFalse(nonempty(samePicture(q)));
        }
        float[] half = quad(1, -2, -3, 4, 6);
        System.arraycopy(half, 3, half, 6, 3);
        assertTrue(nonempty(samePicture(half)));
    }

    @Test
    void equalDepthKeepsTheFirstFace() {
        float[] first = quad(1, -2, -3, 4, 6);
        first[12] = first[13] = first[14] = 0;
        float[] second = first.clone();
        second[12] = 1;
        float[] both = Arrays.copyOf(first, 30);
        System.arraycopy(second, 0, both, 15, 15);
        int[] pixels = samePicture(both);
        assertTrue(nonempty(pixels));
        assertArrayEquals(samePicture(first), pixels);
        assertFalse(Arrays.equals(samePicture(second), pixels));
        System.arraycopy(second, 0, both, 0, 15);
        System.arraycopy(first, 0, both, 15, 15);
        assertArrayEquals(samePicture(second), samePicture(both));
    }

    @Test
    void fourHundredSeededPicturesWithOneThroughFourHundredQuads() {
        Random random = new Random(0x483653494c484f55L);
        int nonempty = 0;
        for (int count = 1; count <= 400; count++) {
            int tail = count % 15;
            float[] quads = new float[count * 15 + tail];
            for (int f = 0; f < count; f++) {
                float depth = random.nextInt(-4, 5);
                float y = random.nextFloat(-4, 4), z = random.nextFloat(-12, 12);
                float[] q = quad(depth, y, z, random.nextFloat(.02F, 1.5F), random.nextFloat(.02F, 3));
                for (int c = 0; c < 4; c++) {
                    if (count % 3 == 0) q[c * 3] += random.nextFloat(-.2F, .2F);
                    if (count % 5 == 0) q[c * 3 + 1] += random.nextFloat(-.1F, .1F);
                }
                for (int n = 12; n < 15; n++) q[n] = random.nextFloat(-1, 1);
                if (f > 0 && f % 7 == 0) {
                    // Exact overlap and depth, with a different shade.
                    System.arraycopy(quads, (f - 1) * 15, q, 0, 12);
                }
                if (f > 0 && f % 11 == 0) q[13] = Float.NaN;
                if (f > 0 && f % 13 == 0) System.arraycopy(q, 0, q, 3, 9);
                System.arraycopy(q, 0, quads, f * 15, 15);
            }
            Arrays.fill(quads, count * 15, quads.length, Float.NaN);
            if (nonempty(samePicture(quads))) nonempty++;
        }
        assertTrue(nonempty >= 250, "nonempty pictures: " + nonempty);
    }

    @Test
    void trianglesClipBeyondEveryImageEdge() throws Exception {
        Method tri = SilhouetteRaster.class.getDeclaredMethod("tri", float[].class, float[].class, float[].class,
                int.class, int.class, int.class, int.class, float[].class, int[].class, int.class, int.class);
        tri.setAccessible(true);
        Random random = new Random(0x4836434c49505045L);
        int w = 37, h = 29, nonempty = 0;
        for (int picture = 0; picture < 320; picture++) {
            float[] expectedDepth = new float[w * h], actualDepth = new float[w * h];
            Arrays.fill(expectedDepth, -Float.MAX_VALUE);
            Arrays.fill(actualDepth, -Float.MAX_VALUE);
            int[] expectedShade = new int[w * h], actualShade = new int[w * h];
            for (int t = 0; t < 8; t++) {
                float[] x = new float[3], y = new float[3], d = new float[3];
                for (int c = 0; c < 3; c++) {
                    x[c] = random.nextFloat(-2F * w, 3F * w);
                    y[c] = random.nextFloat(-2F * h, 3F * h);
                    d[c] = random.nextInt(-2, 3);
                }
                if (t == 0) {
                    x = new float[] {-w, 2F * w, 0};
                    y = new float[] {-h, 0, 2F * h};
                }
                if (t == 1) Arrays.fill(d, 1);
                if (t == 2) x[2] = x[1] = x[0];
                int grey = random.nextInt(150, 256);
                Old.tri(x, y, d, 0, 1, 2, grey, expectedDepth, expectedShade, w, h);
                tri.invoke(null, x, y, d, 0, 1, 2, grey, actualDepth, actualShade, w, h);
                assertArrayEquals(expectedShade, actualShade);
                rawBits(expectedDepth, actualDepth);
            }
            if (nonempty(actualShade)) nonempty++;
        }
        assertEquals(320, nonempty);
    }

    private static Matrix4f matrix(Random random, int mode) {
        return switch (mode % 5) {
            case 0 -> new Matrix4f();
            case 1 -> new Matrix4f().translation(random.nextFloat(-100, 100),
                    random.nextFloat(-100, 100), random.nextFloat(-100, 100));
            case 2 -> new Matrix4f().translation(random.nextFloat(-100, 100),
                    random.nextFloat(-100, 100), random.nextFloat(-100, 100))
                    .rotateXYZ(random.nextFloat(-3, 3), random.nextFloat(-3, 3), random.nextFloat(-3, 3))
                    .scale(random.nextFloat(-3, 3), random.nextFloat(-3, 3), random.nextFloat(-3, 3));
            case 3 -> new Matrix4f().zero();
            default -> {
                float[] elements = new float[16];
                for (int i = 0; i < elements.length; i++) elements[i] = random.nextFloat(-5, 5);
                yield new Matrix4f().set(elements);
            }
        };
    }

    @Test
    void seededGroupsMatricesStridesAndPartialTailsMatchRawBits() {
        Random random = new Random(0x4836515541445354L);
        for (int batch = 0; batch < 500; batch++) {
            int stride = 8 + batch % 24;
            Old.GroupObject.STRIDE = stride;
            Old.GroupObject[] groups = new Old.GroupObject[1 + random.nextInt(9)];
            Matrix4f[] rest = new Matrix4f[groups.length];
            BitSet parts = new BitSet();
            int count = 0;
            for (int p = 0; p < groups.length; p++) {
                int faces = random.nextInt(9), tail = batch % 2 == 0 ? 0 : random.nextInt(1, 4 * stride);
                float[] q = new float[faces * 4 * stride + tail];
                for (int i = 0; i < q.length; i++) q[i] = random.nextFloat(-1000, 1000);
                if (p % 3 == 0 && faces > 0) q[5] = q[6] = q[7] = 0;
                groups[p] = new Old.GroupObject(q);
                rest[p] = p % 2 == 0 ? null : matrix(random, batch + p);
                assertEquals(faces, SilhouetteRaster.quadCount(q, stride));
                if (random.nextBoolean()) {
                    parts.set(p);
                    count += faces;
                }
            }
            Old.GunGeometry geo = new Old.GunGeometry(parts, new Old.Model(groups), matrix(random, batch), rest);
            float[] expected = Old.quads(geo);
            assertEquals(count * 15, expected.length);
            int prefix = random.nextInt(17), suffix = 11;
            float[] actual = new float[prefix + expected.length + suffix];
            Arrays.fill(actual, Float.intBitsToFloat(0x7fc12345));
            float[] guarded = actual.clone();
            System.arraycopy(expected, 0, guarded, prefix, expected.length);
            int o = prefix;
            for (int p = parts.nextSetBit(0); p >= 0; p = parts.nextSetBit(p + 1)) {
                float[] q = groups[p].data, before = q.clone();
                Matrix4f place = Old.place(geo, p);
                float[] beforePlace = place.get(new float[16]);
                int next = SilhouetteRaster.appendQuads(q, stride, place, actual, o);
                assertEquals(o + q.length / stride / 4 * 15, next);
                o = next;
                rawBits(before, q);
                rawBits(beforePlace, place.get(new float[16]));
            }
            assertEquals(prefix + expected.length, o);
            rawBits(guarded, actual);
        }
    }
}
