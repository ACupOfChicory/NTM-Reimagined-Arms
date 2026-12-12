package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** The faces' normals the HUD's picture of a gun is shaded by. */
class SilhouetteTest {
    @Test
    void theNormalOfAFace() {
        int s = GunGeometry.STRIDE;
        float[] q = new float[8 * s];
        // a square facing up, then a face of no area
        float[][] at = {{0, 1, 0}, {0, 1, 2}, {2, 1, 2}, {2, 1, 0}};
        for (int i = 0; i < 4; i++) System.arraycopy(at[i], 0, q, i * s, 3);
        Silhouette.normals(q, s);
        assertArrayEquals(new float[] {0, 1, 0}, Arrays.copyOfRange(q, 5, 8), 1e-6F);
        assertArrayEquals(new float[] {1, 0, 0}, Arrays.copyOfRange(q, 4 * s + 5, 4 * s + 8), 1e-6F);
    }
}
