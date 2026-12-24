package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CoverOrderTest {
    private static final float WALL = 0.9F;

    @Test
    void nothingCameOverIt() {
        assertFalse(CoverOrder.again(0.5F, WALL, WALL, WALL), "drawn once: twice would be brighter");
        assertFalse(CoverOrder.again(0.95F, WALL, WALL, WALL), "behind the wall");
    }

    @Test
    void waterOrGlass() {
        assertTrue(CoverOrder.again(0.5F, WALL, 0.7F, WALL), "before the pane");
        assertFalse(CoverOrder.again(0.8F, WALL, 0.7F, WALL), "behind the pane");
        assertFalse(CoverOrder.again(0.7F, WALL, 0.7F, WALL), "at the pane");
    }

    // a cloud's near edge is not in the frame's depth
    @Test
    void aCloud() {
        assertTrue(CoverOrder.again(0.5F, WALL, WALL, 0.7F));
        assertFalse(CoverOrder.again(0.8F, WALL, WALL, 0.7F));
    }

    @Test
    void theNearestOfTheTwoDecides() {
        assertFalse(CoverOrder.again(0.65F, WALL, 0.7F, 0.6F), "before the water, behind the cloud");
        assertFalse(CoverOrder.again(0.65F, WALL, 0.6F, 0.7F), "before the cloud, behind the water");
        assertTrue(CoverOrder.again(0.5F, WALL, 0.7F, 0.6F));
    }

    // the sky: nothing solid at all behind
    @Test
    void overTheSky() {
        assertTrue(CoverOrder.again(0.5F, 1F, 0.99F, 1F));
        assertFalse(CoverOrder.again(0.5F, 1F, 1F, 1F));
    }

    // 26.2's buffer: near is 1, far is 0
    @Test
    void aReversedDepthGoesInNegated() {
        float[] at = {0F, 0.1F, 0.3F, 0.5F, 0.7F, 1F};
        for (float mine : at) for (float before : at) for (float now : at) for (float cloud : at)
            assertEquals(CoverOrder.again(1F - mine, 1F - before, 1F - now, 1F - cloud), CoverOrder.again(-mine, -before, -now, -cloud));
    }

    @Test
    void theShadersTextSaysTheSame() {
        assertTrue(CoverOrder.GLSL.contains("float front = min(now, cloud);"));
        assertTrue(CoverOrder.GLSL.contains("return front < before && mine < front;"));
    }
}
