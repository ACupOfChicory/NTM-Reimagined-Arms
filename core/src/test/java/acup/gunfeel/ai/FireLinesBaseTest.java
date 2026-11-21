package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// A friend's line of fire off the game (FireLinesBase): it reaches a block past the aim, a cell is asked at its middle.
class FireLinesBaseTest {
    // a friend at x 0.5 (eye 1.6 up) firing along +x at 20.5
    private static final double[] ALONG_X = {0.5, 65.6, 0.5, 20.5, 65.6, 0.5};

    @Test
    void theLineGoesABlockPastTheAim() {
        // its end 21.5 with PAST: 1.4 from 22.9, within the widened reach there (1.70); at the aim's own end it is not
        assertTrue(FireLinesBase.near(ALONG_X, 0, 22.9, 64, 0.5));
        assertFalse(FireLinesBase.near(ALONG_X, 0, 23.5, 64, 0.5));
    }

    @Test
    void aCellIsAskedAtItsMiddle() {
        // a friend firing along +z at x 0.5: the cell x 1 has its middle 1 off the line near the friend, out of reach
        FireLinesBase alongZ = new FireLinesBase(new double[] {0.5, 65.6, 0.5, 0.5, 65.6, 20.5});
        assertEquals(0F, alongZ.extra(1, 64, 2));
        assertEquals(FireLinesBase.CROSS, alongZ.extra(0, 64, 2));
    }
}
