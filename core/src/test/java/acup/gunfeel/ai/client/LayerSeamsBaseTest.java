package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

// A layer's piece above the cut drawn on the lower half out of the upper half's box: loose where the upper half's last
// row above the joint is clear in that column, at the corner where it is not; a face that is not a quad is passed by.
class LayerSeamsBaseTest {
    /** a lower half's front face, 4 px wide and 6 down from the joint, on the texture's columns 40..43, rows 20..25 */
    static float[][] face() {
        float u0 = 40 / 64F, u1 = 44 / 64F, v0 = 20 / 32F, v1 = 26 / 32F;
        return new float[][] { { 0, 6, 0, u0, v0 }, { 4, 6, 0, u1, v0 }, { 4, 12, 0, u1, v1 }, { 0, 12, 0, u0, v1 } };
    }

    static float[] upper() {
        float[] box = LayerSeamsBase.box();
        LayerSeamsBase.grow(box, 0, 0, 0);
        LayerSeamsBase.grow(box, 4, 6, 0);
        return box;
    }

    @Test
    void looseAndCorner() {
        float[][][] faces = { { { 0, 0, 0, 0, 0 } }, face() };
        var corner = LayerSeamsBase.lower(upper(), new Matrix4f(), faces, 16, 6F, 64, 32, (x, y) -> true);
        assertEquals(new LayerSeamsBase.Count(0, 24), corner, "the piece goes on over the joint: every texel fills the corner");
        var loose = LayerSeamsBase.lower(upper(), new Matrix4f(), faces, 16, 6F, 64, 32, (x, y) -> y != 25);
        assertEquals(new LayerSeamsBase.Count(20, 0), loose, "the last row above the joint clear: the texels hang on nothing");
        // turned back up into the upper half, nothing is out of it
        var inside = LayerSeamsBase.lower(upper(), new Matrix4f().translate(0, -6 / 16F, 0), new float[][][] { face() }, 16, 6F, 64, 32, (x, y) -> true);
        assertEquals(new LayerSeamsBase.Count(0, 0), inside);
        assertEquals(new LayerSeamsBase.Count(1, 2), new LayerSeamsBase.Count(1, 0).plus(new LayerSeamsBase.Count(0, 2)));
    }
}
