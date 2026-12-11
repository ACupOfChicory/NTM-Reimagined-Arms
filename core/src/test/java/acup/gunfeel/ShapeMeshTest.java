package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// The shapes' list: a quad with no colour at its corners adds nothing, the others four corners in the winding the GUI
// shows, the box round them; colours by alpha and mix.
class ShapeMeshTest {
    @Test
    void quadsKeepOneWindingAndTheBox() {
        ShapeMesh m = new ShapeMesh();
        m.quad(0, 0, 0x00FFFFFF, 1, 0, 0x00FFFFFF, 1, 1, 0, 0, 1, 0);
        assertEquals(0, m.n, "nothing seen");
        m.line(0, 0, 10, 0, 2, 0xFF000000);
        assertEquals(4, m.n);
        m.quad(0, 0, -1, 0, 1, -1, 1, 1, -1, 1, 0, -1); // the other way round: turned
        m.quad(0, 0, -1, 1, 0, -1, 1, 1, -1, 0, 1, -1);
        assertEquals(12, m.n);
        assertEquals(m.xy[4 * 2], m.xy[8 * 2 + 6]);
        assertEquals(m.xy[4 * 2 + 1], m.xy[8 * 2 + 7]);
        assertEquals(-1F, m.minY);
        assertEquals(10F, m.maxX);
    }

    @Test
    void colours() {
        assertEquals(0x80123456, ShapeMesh.argb(0xAB123456, 0.5F));
        assertEquals(0xFF123456, ShapeMesh.argb(0x123456, 2));
        assertEquals(0x40FFFFFF, ShapeMesh.alpha(0x80FFFFFF, 0.5F));
        assertEquals(0x808080, ShapeMesh.mix(0x000000, 0xFFFFFF, 0.5F));
    }

    @Test
    void aRingIsClosed() {
        ShapeMesh m = new ShapeMesh();
        m.feather = 0;
        m.ring(0, 0, 10, 20, -1, -1);
        assertEquals(0, m.n % 4);
        assertEquals(-20F, m.minX, 0.05F); // the nearest corner to straight left
        assertEquals(20F, m.maxY, 0.05F);
    }

    // GuiShapes.bounds as it was, over its pose's six numbers
    private static int[] former(ShapeMesh m, float m00, float m01, float m10, float m11, float m20, float m21) {
        int x = 0, y = 0, w = 0, h = 0;
        if (m.n != 0) {
            float ax = m00 * m.minX + m10 * m.minY + m20, ay = m01 * m.minX + m11 * m.minY + m21;
            float bx = m00 * m.maxX + m10 * m.maxY + m20, by = m01 * m.maxX + m11 * m.maxY + m21;
            float cx = m00 * m.minX + m10 * m.maxY + m20, cy = m01 * m.minX + m11 * m.maxY + m21;
            float dx = m00 * m.maxX + m10 * m.minY + m20, dy = m01 * m.maxX + m11 * m.minY + m21;
            float x0 = Math.min(Math.min(ax, bx), Math.min(cx, dx)), y0 = Math.min(Math.min(ay, by), Math.min(cy, dy));
            float x1 = Math.max(Math.max(ax, bx), Math.max(cx, dx)), y1 = Math.max(Math.max(ay, by), Math.max(cy, dy));
            x = (int) Math.floor(x0);
            y = (int) Math.floor(y0);
            w = (int) Math.ceil(x1 - x0) + 1;
            h = (int) Math.ceil(y1 - y0) + 1;
        }
        return new int[] {x, y, w, h};
    }

    @Test
    void theCoverIsGuiShapesBoundsAsItWas() {
        ShapeMesh m = new ShapeMesh();
        int[] box = {9, 9, 9, 9};
        m.cover(1, 0, 0, 1, 0, 0, box);
        assertEquals(java.util.Arrays.toString(new int[4]), java.util.Arrays.toString(box), "no shapes");
        java.util.Random r = new java.util.Random(7);
        for (int k = 0; k < 2000; k++) {
            m.reset();
            m.feather = r.nextFloat();
            m.ring(r.nextFloat() * 400 - 200, r.nextFloat() * 300 - 150, r.nextFloat() * 20, 20 + r.nextFloat() * 40, 0xFF102030, 0x80FFFFFF);
            float a = (float) (r.nextFloat() * Math.PI * 2), sc = 0.5F + r.nextFloat() * 3;
            float m00 = (float) Math.cos(a) * sc, m01 = (float) Math.sin(a) * sc, m10 = -m01, m11 = m00;
            float m20 = r.nextFloat() * 800, m21 = r.nextFloat() * 600;
            m.cover(m00, m01, m10, m11, m20, m21, box);
            assertEquals(java.util.Arrays.toString(former(m, m00, m01, m10, m11, m20, m21)), java.util.Arrays.toString(box), "pose " + k);
        }
    }
}
