package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class PartMeshTest {
    // a quad moved first and then read has the same own normal, tangent and side as one read first and moved by the draw
    @Test
    void movedAfterIsAsMovedBefore() {
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            float[] quad = new float[4 * PartMesh.SOURCE];
            for (int k = 0; k < quad.length; k++) quad[k] = random.nextFloat() * 2 - 1;
            // its fourth point in the plane of the three, as a model's
            float s = random.nextFloat(), t = random.nextFloat();
            for (int k = 0; k < 5; k++) quad[24 + k] = quad[k] + s * (quad[8 + k] - quad[k]) + t * (quad[16 + k] - quad[k]);
            // any matrix: turned, stretched, mirrored
            float[] m = new float[9];
            for (int k = 0; k < 9; k++) m[k] = random.nextFloat() * 4 - 2;
            float det = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[3] * (m[1] * m[8] - m[2] * m[7]) + m[6] * (m[1] * m[5] - m[2] * m[4]);
            if (Math.abs(det) < 0.3F) continue;
            float[] moved = quad.clone();
            for (int v = 0; v < 4; v++) for (int r = 0; r < 3; r++)
                moved[v * 8 + r] = m[r] * quad[v * 8] + m[3 + r] * quad[v * 8 + 1] + m[6 + r] * quad[v * 8 + 2];
            float[] before = PartMesh.of(moved, 4), after = PartMesh.of(quad, 4), f = new float[9];
            PartMesh.facing(m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], f, 0);
            float[] n = unit(f[0] * after[8] + f[1] * after[9] + f[2] * after[10], f[3] * after[8] + f[4] * after[9] + f[5] * after[10],
                    f[6] * after[8] + f[7] * after[9] + f[8] * after[10]);
            float[] g = unit(m[0] * after[11] + m[3] * after[12] + m[6] * after[13], m[1] * after[11] + m[4] * after[12] + m[7] * after[13],
                    m[2] * after[11] + m[5] * after[12] + m[8] * after[13]);
            for (int k = 0; k < 3; k++) {
                assertEquals(before[8 + k], n[k], 2e-2F, "normal " + i);
                assertEquals(before[11 + k], g[k], 2e-2F, "tangent " + i);
            }
            assertEquals(before[14], after[14], "side " + i);
            assertEquals(before[15], after[15], 0F);
            assertEquals(before[16], after[16], 0F);
        }
    }

    @Test
    void aFlatQuad() {
        float[] quad = { 0, 0, 0, 0, 0, 0, 0, 1, /**/ 1, 0, 0, 1, 0, 0, 0, 1, /**/ 1, 1, 0, 1, 1, 0, 0, 1, /**/ 0, 1, 0, 0, 1, 0, 0, 1 };
        float[] mesh = PartMesh.of(quad, 4);
        assertEquals(4 * PartMesh.FLOATS, mesh.length);
        float[] all = { 1, 1, 0, 1, 1, 0, 0, 1, 0, 0, 1, 1, 0, 0, -1, 0.5F, 0.5F };
        for (int k = 0; k < all.length; k++) assertEquals(all[k], mesh[2 * PartMesh.FLOATS + k], 1e-6F, "float " + k);
    }

    @Test
    void aQuadOfNoSizeHasNoDirections() {
        float[] mesh = PartMesh.of(new float[32], 4);
        for (int k = 8; k < 14; k++) assertEquals(0F, mesh[k]);
    }

    @Test
    void whatIsAPart() {
        assertTrue(PartMesh.fits(new float[64], 8, 8));
        assertFalse(PartMesh.fits(new float[64], 8, 6));
        assertFalse(PartMesh.fits(new float[64], 8, 12));
        assertFalse(PartMesh.fits(new float[64], 9, 4));
        assertFalse(PartMesh.fits(new float[64], 8, 0));
    }

    private static float[] unit(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] { x / l, y / l, z / l };
    }
}
