package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

/** What the drawn meshes are read with, where neither the game nor GL is needed. */
class MeshReadTest {
    private static PlaneCut.Poly square() {
        return new PlaneCut.Poly(new float[] {0, 0, 0, 0, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 1, 0, 1, 0, 0, 1}, new int[] {255, 255, 255, 255}, 4);
    }

    @Test
    void aPlaneOfTheEyeIsTakenIntoThePart() {
        // the part stands 2 along x and is turned a quarter about y; GL keeps x >= 2.25 of the block entity's space
        Matrix4f pose = new Matrix4f().translate(2, 0, 0).rotateY((float) (Math.PI / 2));
        float[] plane = PlaneCut.local(pose, 1, 0, 0, -2.25, new Vector4f());
        // the part's z is the block entity's x - 2
        assertArrayEquals(new float[] {0, 0, 1, .25F}, plane, 1e-5F);
    }

    @Test
    void aPolygonIsCutWithItsTexture() {
        PlaneCut.Poly whole = square();
        assertSame(whole, PlaneCut.cut(whole, null));
        assertSame(whole, PlaneCut.cut(whole, new float[][] {{1, 0, 0, 0}}));
        assertEquals(0, PlaneCut.cut(whole, new float[][] {{1, 0, 0, 2}}).n);
        PlaneCut.Poly half = PlaneCut.cut(whole, new float[][] {{1, 0, 0, .25F}});
        assertEquals(4, half.n);
        for (int i = 0; i < half.n; i++) {
            assertTrue(half.v[i * 5] >= .25F - 1e-6F);
            assertEquals(half.v[i * 5], half.v[i * 5 + 3], 1e-6F);
            assertEquals(255, half.alpha[i]);
        }
    }

    @Test
    void everyWayOfVerticesGivesItsFaces() {
        float[] data = new float[6 * 5];
        for (int i = 0; i < 6; i++) data[i * 5] = i;
        assertEquals(List.of("0123"), faces(GL11.GL_QUADS, data));
        assertEquals(List.of("012", "345"), faces(GL11.GL_TRIANGLES, data));
        assertEquals(List.of("012", "213", "234", "435"), faces(GL11.GL_TRIANGLE_STRIP, data));
        assertEquals(List.of("0132", "2354"), faces(GL11.GL_QUAD_STRIP, data));
        assertEquals(List.of("012", "023", "034", "045"), faces(GL11.GL_TRIANGLE_FAN, data));
        assertEquals(List.of(), faces(GL11.GL_LINES, data));
    }

    private static List<String> faces(int mode, float[] data) {
        List<String> out = new ArrayList<>();
        new DrawCapture.Raw(mode, data, null).faces((v, n, alpha) -> {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < n; i++) b.append((int) v[i * 5]);
            out.add(b.toString());
        });
        return out;
    }

    @Test
    void texturesAreNamedAsTheListsHaveThem() {
        assertEquals("hbm:textures/block/models/doors/a.png", TextureNames.of26("hbm", "textures/models/doors/a.png"));
        assertEquals("hbm:textures/block/a.png", TextureNames.of26("hbm", "textures/blocks/a.png"));
        assertEquals("hbm:textures/item/a.png", TextureNames.of26("hbm", "textures/items/a.png"));
        assertEquals("hbm:textures/other/a.png", TextureNames.of26("hbm", "textures/other/a.png"));
    }

    @Test
    void aPaneHasABarToEachSideItJoins() {
        assertEquals(2, MeshShapes.paneBoxes(0).size());
        assertArrayEquals(new double[] {0, 0, .4375, 1, 1, .5625}, MeshShapes.paneBoxes(1 | 8).get(0));
        assertEquals(1, MeshShapes.paneBoxes(1 | 8).size());
        assertArrayEquals(new double[] {.5, 0, .4375, 1, 1, .5625}, MeshShapes.paneBoxes(1 | 2).get(0));
        assertArrayEquals(new double[] {.4375, 0, 0, .5625, 1, .5}, MeshShapes.paneBoxes(1 | 2).get(1));
    }

    @Test
    void aTriangleGivenAsAFaceFillsItsCells() {
        // NTM's triangles come into a chunk as quads with the last corner twice
        var quad = new ShapeFill.Quad(new float[] {0, .5F, 0, 1, .5F, 1, 1, .5F, 0, 1, .5F, 0}, new float[4], new float[4], null);
        long[] cells = ShapeFill.cells(List.of(quad), List.of(new double[] {0, 0, 0, 1, 1, 1}), new ShapeFill.Pixels() {
            @Override public boolean opaque(Object sprite, float u, float v) { return true; }
            @Override public ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass) {
                return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1}, glass);
            }
        });
        assertFalse(ShapeCells.shell(cells));
        assertTrue(ModelSurfaceBase.valid(cells));
        // down through the middle of the triangle, and past its missing half
        assertNotNull(ModelSurfaceBase.hit(cells, .75, 1.5, .25, 0, -2, 0, false, false, 0));
        assertEquals(null, ModelSurfaceBase.hit(cells, .25, 1.5, .75, 0, -2, 0, false, false, 0));
    }
}
