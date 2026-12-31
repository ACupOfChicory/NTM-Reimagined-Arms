package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The ribbons under a shader pack: read back out of the picture, a quad has its own places, opacity and colour. */
class PackQuadsTest {
    // the picture read as the card does: alpha, red, green, blue
    private static float[] read(float u, float v) {
        float x = u * PackQuads.WIDTH - 0.5F, y = v * PackQuads.HEIGHT - 0.5F;
        assertEquals(Math.round(y), y, 1e-3F, "between two rows");
        int x0 = (int) Math.floor(x + 1e-4F), x1 = Math.min(x0 + 1, PackQuads.WIDTH - 1);
        float f = Math.max(0, x - x0);
        int a = PackQuads.pixel(x0, Math.round(y)), b = PackQuads.pixel(x1, Math.round(y));
        float[] out = new float[4];
        for (int i = 0; i < 4; i++) {
            int s = 24 - 8 * i;
            out[i] = (a >>> s & 255) * (1 - f) + (b >>> s & 255) * f;
        }
        return out;
    }

    private static List<float[]> quad(int c0, int c1, int c2, int c3) {
        List<float[]> out = new ArrayList<>();
        PackQuads q = new PackQuads();
        PackQuads.Out o = (x, y, z, u, v) -> out.add(new float[] {x, y, z, u, v});
        q.corner(0, 0, 5, c0, o);
        q.corner(1, 0, 5, c1, o);
        q.corner(1, 2, 5, c2, o);
        assertEquals(0, out.size());
        q.corner(0, 2, 5, c3, o);
        return out;
    }

    @Test
    void aQuadOfOneColourStaysOneQuad() {
        int[] c = {0xFF204060, 0xC0204060, 0x01204060, 0x00204060};
        List<float[]> q = quad(c[0], c[1], c[2], c[3]);
        assertEquals(4, q.size());
        float[][] at = {{0, 0, 5}, {1, 0, 5}, {1, 2, 5}, {0, 2, 5}};
        for (int i = 0; i < 4; i++) {
            float[] v = q.get(i), p = read(v[3], v[4]);
            assertArrayEquals(at[i], new float[] {v[0], v[1], v[2]}, 1e-6F);
            assertEquals(c[i] >>> 24, p[0], 0.3F);
            for (int k = 1; k < 4; k++) assertEquals(c[i] >>> 24 - 8 * k & 255, p[k], 4.2F);
        }
    }

    @Test
    void everyColourIsInThePictureClearAndFull() {
        for (int i = 0; i < 4096; i++) {
            int rgb = (i >> 8) * 17 << 16 | (i >> 4 & 15) * 17 << 8 | (i & 15) * 17;
            for (int a : new int[] {0, 48, 255}) {
                float[] v = quad(a << 24 | rgb, a << 24 | rgb, a << 24 | rgb, a << 24 | rgb).getFirst(), p = read(v[3], v[4]);
                assertEquals(a, p[0], 0.3F);
                for (int k = 1; k < 4; k++) assertEquals(rgb >> 16 - 8 * (k - 1) & 255, p[k], 4.2F);
            }
        }
    }

    // the sight's light: an opaque core as it is, a glow over black as bright as it was, a coating a little more opaque
    @Test
    void lightKeepsItsBrightness() {
        assertEquals(0, PackQuads.straight(0));
        assertEquals(0xFFFF2010, PackQuads.straight(0xFFFF2010));
        for (int glow : new int[] {0x00640C08, 0x08020306, 0x00010000, 0x40302010}) {
            int s = PackQuads.straight(glow), a = s >>> 24;
            assertTrue(a >= glow >>> 24);
            for (int shift = 0; shift < 24; shift += 8) assertEquals(glow >> shift & 255, (s >> shift & 255) * a / 255F, 1F);
        }
    }

    @Test
    void aCornerOfNothingTakesTheOthersColour() {
        List<float[]> q = quad(0xFFFF2010, 0xFFFF2010, 0, 0);
        assertEquals(4, q.size(), "one colour, one piece");
        float[] end = q.get(2), p = read(end[3], end[4]);
        assertEquals(0, p[0], 0.3F);
        assertEquals(255, p[1], 4.2F);
    }

    // a tracer: bright and full at the head, dark and faint at the tail
    @Test
    void aFadeRunsEvenlyAndLeavesNoGap() {
        int head = 0xFFFFE0A0, tail = 0x30803010;
        List<float[]> q = quad(head, head, tail, tail);
        assertEquals(0, q.size() % 4);
        float end = 0;
        for (int i = 0; i < q.size(); i += 4) {
            assertEquals(end, q.get(i)[1], "a gap");
            assertEquals(q.get(i)[1], q.get(i + 1)[1]);
            end = q.get(i + 2)[1];
            assertEquals(end, q.get(i + 3)[1]);
            for (int j = 0; j < 4; j++) {
                float[] v = q.get(i + j), p = read(v[3], v[4]);
                float t = v[1] / 2;
                for (int k = 0; k < 4; k++) {
                    float want = (head >>> 24 - 8 * k & 255) * (1 - t) + (tail >>> 24 - 8 * k & 255) * t;
                    assertEquals(want, p[k], k == 0 ? 0.3F : 11F);
                }
            }
        }
        assertEquals(2F, end);
    }
}
