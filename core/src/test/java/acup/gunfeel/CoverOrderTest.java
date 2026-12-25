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

    // the fire: the ice behind it takes nothing from it, the ice before it its cover, and never more than the whole
    @Test
    void whatIsDrawnOnceAfterThemAll() {
        assertEquals(1F, CoverOrder.share(0.5F, 0.7F, 1F, 0.6F, 0F), "before the ice");
        assertEquals(0.4F, CoverOrder.share(0.8F, 0.7F, 1F, 0.6F, 0F), 1e-6F, "behind it");
        assertEquals(1F, CoverOrder.share(0.8F, WALL, 1F, 0F, 0F), "nothing about it");
        assertEquals(0F, CoverOrder.share(0.8F, WALL, 0.7F, 1F, 1F), "behind the thick of a cloud");
        assertEquals(1F, CoverOrder.share(0.6F, WALL, 0.7F, 1F, 1F), "before the cloud");
    }

    // glass that lets a half through, a cloud that lets a fifth: a tenth in all
    @Test
    void aCloudAndGlassAreToldApart() {
        assertEquals(0.5F, CoverOrder.share(0.8F, 0.7F, 0.9F, 0.9F, 0.8F), 1e-5F, "glass, it, the cloud");
        assertEquals(0.2F, CoverOrder.share(0.6F, 0.7F, 0.5F, 0.9F, 0.8F), 1e-5F, "the cloud, it, glass");
        assertEquals(0.1F, CoverOrder.share(0.8F, 0.7F, 0.5F, 0.9F, 0.8F), 1e-5F, "behind both");
        assertEquals(1F, CoverOrder.share(0.4F, 0.7F, 0.5F, 0.9F, 0.8F), "before both");
    }

    // smoke between a streak and water, laid by one depth: under both covers, or over the streak
    @Test
    void theDepthForTheSmokeIsTheLesserFault() {
        for (float mine = 0.02F; mine < 1F; mine += 0.02F) for (float water = 0F; water < 1F; water += 0.05F) {
            float cover = 1F - (1F - mine) * (1F - water);
            float lost = cover - mine, over = mine;
            if (Math.abs(lost - over) > 0.01F) assertEquals(lost < over, CoverOrder.leads(mine, cover), mine + " " + water);
        }
        assertTrue(CoverOrder.leads(0F, 1F / 255F), "nothing behind it: an alpha's last bit decides nothing");
    }

    @Test
    void theShadersTextSaysTheSame() {
        assertTrue(CoverOrder.LEADS_GLSL.contains("return mine * 2.0 + 0.004 >= cover;"));
        assertTrue(CoverOrder.SHARE_GLSL.contains("return (mine < cloud ? 1.0 : through) * (mine < now ? 1.0 : rest);"));
        assertTrue(CoverOrder.GLSL.contains("float front = min(now, cloud);"));
        assertTrue(CoverOrder.GLSL.contains("return front < before && mine < front;"));
    }
}
