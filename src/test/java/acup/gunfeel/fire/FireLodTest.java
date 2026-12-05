package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * FireLod: the far fire's cubes grow with the distance with no jump anywhere (12-04, the owner: «постепенные красивые
 * LOD»), one near, its most far off; a held cube shrinks away, not gone at once; a cube's size kept in its code as it
 * was drawn (one, two and three a side the same as before).
 */
class FireLodTest {
    @Test
    void growsSmoothlyWithNoJump() {
        for (int kind = 0; kind < FireLod.NAMES.length; kind++) {
            assertEquals(1F, FireLod.size(kind, 0), "near: " + kind);
            double start = FireLod.START[kind], band = FireLod.BAND[kind];
            assertEquals(1F, FireLod.size(kind, sq(start - band * 0.5 - 0.01)), "before its first step: " + kind);
            assertEquals((float) FireLod.MAX[kind], FireLod.size(kind, sq(400)), 1e-6F, "far: " + kind);
            float last = 1F;
            for (double d = 0; d < 200; d += 0.05) {
                float s = FireLod.size(kind, d * d);
                assertTrue(s >= last - 1e-6F, "never smaller further: " + kind + " at " + d);
                // the most a twentieth of a block changes it: its band's smoothstep at most 1.5/band a block
                assertTrue(s - last <= 0.05 * 1.5 / band + 1e-4, "no jump: " + kind + " at " + d + ": " + last + " to " + s);
                last = s;
            }
        }
    }

    @Test
    void stepsWhereSet() {
        // the mobs' (e713fde's two from 16 blocks, three from 32): halfway at the step's middle, whole past its band
        int k = FireLod.BODY;
        double start = FireLod.START[k], step = FireLod.STEP[k], band = FireLod.BAND[k];
        assertEquals(1.5F, FireLod.size(k, sq(start)), 1e-4F);
        assertEquals(2F, FireLod.size(k, sq(start + band * 0.5)), 1e-4F);
        assertEquals(2.5F, FireLod.size(k, sq(start + step)), 1e-4F);
        assertEquals(3F, FireLod.size(k, sq(start + step + band * 0.5)), 1e-4F);
    }

    @Test
    void offIsOne() {
        double was = FireLod.ON[FireLod.STREAM];
        try {
            FireLod.ON[FireLod.STREAM] = 0;
            assertEquals(1F, FireLod.size(FireLod.STREAM, sq(500)));
        } finally {
            FireLod.ON[FireLod.STREAM] = was;
        }
    }

    @Test
    void heldCubesShrinkAway() {
        // one in s² kept whole, the one going shrinking smoothly as s grows
        for (float h = 0.01F; h < 1F; h += 0.07F) {
            float last = h < 1F ? 1F : 0F;
            for (float s = 1F; s < 4F; s += 0.001F) {
                float k = FireLod.held(s, h);
                assertTrue(k <= s + 1e-6F);
                if (h <= 1F / (s * s)) assertEquals(s, k, 1e-6F, "kept whole");
                if (h >= 1F / (s * s) + 0.12F) assertEquals(0F, k, "gone");
                assertTrue(Math.abs(k - last) < 0.05F, "no jump at " + s + " for " + h + ": " + last + " to " + k);
                last = k;
            }
        }
    }

    @Test
    void sizeCodes() {
        assertEquals(FireCubes.ONE & 255, FireCubes.code(1F));
        assertEquals(1F, FireCubes.sizeOf(FireCubes.code(1F)));
        assertEquals(2F, FireCubes.sizeOf(FireCubes.code(2F)), 1e-6F);
        assertEquals(3F, FireCubes.sizeOf(FireCubes.code(3F)), 0.01F);
        for (float s = 0.07F; s < 10F; s *= 1.01F)
            assertEquals(1F, FireCubes.sizeOf(FireCubes.code(s)) / s, 0.015F, "within half a step: " + s);
        assertEquals(0, FireCubes.code(0.001F));
        assertEquals(255, FireCubes.code(100F));
    }

    private static double sq(double d) {
        return d * d;
    }
}
