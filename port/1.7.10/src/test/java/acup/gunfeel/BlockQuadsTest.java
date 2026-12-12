package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;

/** A block's faces read back from the Tessellator's buffer, and the pixels under them. */
class BlockQuadsTest {
    private static final float[] TOP = {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, UV = {0, 0, 0, 1, 1, 1, 1, 0};

    private static int[] buffer(int stride) {
        int[] raw = new int[stride * 8 + 5];
        for (int c = 0; c < 4; c++) {
            for (int k = 0; k < 3; k++) raw[c * stride + k] = Float.floatToRawIntBits(TOP[c * 3 + k]);
            for (int k = 0; k < 2; k++) raw[c * stride + 3 + k] = Float.floatToRawIntBits(UV[c * 2 + k]);
        }
        return raw;
    }

    @Test
    void facesComeBackAsWritten() {
        // the game's corner is 8 ints, a mod's may be more
        for (int stride : new int[] {8, 11}) {
            List<float[][]> q = BlockQuads.quads(buffer(stride), 4, 4 * stride);
            assertEquals(1, q.size());
            assertArrayEquals(TOP, q.get(0)[0]);
            assertArrayEquals(UV, q.get(0)[1]);
        }
        assertTrue(BlockQuads.quads(buffer(8), 0, 0).isEmpty());
    }

    @Test
    void aFacesAxis() {
        assertEquals(1, new BlockQuad(TOP, UV, null).axis());
        assertEquals(2, new BlockQuad(new float[] {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}, UV, null).axis());
        assertEquals(0, new BlockQuad(new float[] {1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1}, UV, null).axis());
        // a triangle given as a quad, its first two corners one
        assertEquals(1, new BlockQuad(new float[] {0, 1, 0, 0, 1, 0, 1, 1, 1, 1, 1, 0}, UV, null).axis());
    }

    @Test
    void aSpritesFirstFrame() {
        BufferedImage strip = new BufferedImage(16, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) strip.setRGB(x, y, x == 3 && y == 5 ? 0 : 0xFF112233);
        BlockSprites.Pixels p = BlockSprites.of(SpritePixels.frame(strip));
        assertEquals(16, p.height());
        assertTrue(p.seeThrough());
        assertTrue(p.transparent(3, 5));
        assertFalse(p.transparent(5, 3));
        assertEquals(3, SpritePixels.pixel(0.25F + 3.5F / 64F, 0.25F, 0.5F, 16));
        assertEquals(15, SpritePixels.pixel(0.5F, 0.25F, 0.5F, 16));
        assertEquals(-1, SpritePixels.pixel(0.5F, 0.25F, 0.25F, 16));
    }
}
