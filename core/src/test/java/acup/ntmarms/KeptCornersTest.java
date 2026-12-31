package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KeptCornersTest {
    @Test
    void onlyWholeShapesThatTheDrawColours() {
        assertTrue(KeptCorners.fits(KeptCorners.TRIANGLES, 6, false, false));
        assertTrue(KeptCorners.fits(KeptCorners.QUADS, 8, false, false));
        assertFalse(KeptCorners.fits(KeptCorners.TRIANGLES, 4, false, false), "a triangle and a corner");
        assertFalse(KeptCorners.fits(KeptCorners.QUADS, 6, false, false), "a quad and a half");
        assertFalse(KeptCorners.fits(KeptCorners.TRIANGLES, 0, false, false), "nothing to draw");
        assertFalse(KeptCorners.fits(-1, 3, false, false), "a part with no faces has no shape");
        assertFalse(KeptCorners.fits(9, 12, false, false), "a polygon");
        assertFalse(KeptCorners.fits(KeptCorners.QUADS, 4, true, false), "a colour of its own");
        assertFalse(KeptCorners.fits(KeptCorners.QUADS, 4, false, true), "a light of its own");
    }

    @Test
    void placeTextureAndNormalAreKept() {
        int[] raw = new int[32];
        for (int i = 0; i < raw.length; i++) raw[i] = 100 + i;
        assertArrayEquals(new int[] {100, 101, 102, 103, 104, 106, 108, 109, 110, 111, 112, 114}, KeptCorners.of(raw, 2));
    }
}
