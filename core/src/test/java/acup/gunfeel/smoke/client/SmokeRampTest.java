package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The picture of the slices under a shader pack: read back, it gives the corners' own opacity, colour and shade. */
class SmokeRampTest {
    // the picture read as the card does, evenly between its texels: alpha, red, green, blue
    private static float[] read(SmokeRamp ramp, float u, float v) {
        float x = Math.clamp(u * SmokeRamp.WIDTH - 0.5F, 0F, SmokeRamp.WIDTH - 1F), y = Math.clamp(v * SmokeRamp.ROWS - 0.5F, 0F, SmokeRamp.ROWS - 1F);
        int x0 = (int) x, x1 = Math.min(x0 + 1, SmokeRamp.WIDTH - 1), y0 = (int) y, y1 = Math.min(y0 + 1, SmokeRamp.ROWS - 1);
        // the row next to a colour's last is another's, or not painted
        if (y - y0 < 1e-3F) y1 = y0;
        float[] out = new float[4];
        for (int c = 0; c < 4; c++) {
            int s = 24 - 8 * c;
            float up = (ramp.pixel(x0, y0) >>> s & 255) * (1 - x + x0) + (ramp.pixel(x1, y0) >>> s & 255) * (x - x0);
            float down = (ramp.pixel(x0, y1) >>> s & 255) * (1 - x + x0) + (ramp.pixel(x1, y1) >>> s & 255) * (x - x0);
            out[c] = up + (down - up) * (y - y0);
        }
        return out;
    }

    @Test
    void everyOpacityComesBackAtCornersAndBetween() {
        SmokeRamp ramp = new SmokeRamp();
        float v = SmokeRamp.v(ramp.row(0xFF123456), 1F);
        for (int a = 0; a <= 255; a++) assertEquals(a, read(ramp, SmokeRamp.u(a), v)[0], 0.51F);
        for (int k = 0; k <= 100; k++) {
            float t = k / 100F, u = SmokeRamp.u(6) + (SmokeRamp.u(40) - SmokeRamp.u(6)) * t;
            assertEquals(6 + 34 * t, read(ramp, u, v)[0], 0.51F);
        }
        assertEquals(0F, read(ramp, SmokeRamp.u(0), v)[0]);
        assertEquals(255F, read(ramp, SmokeRamp.u(255), v)[0]);
    }

    @Test
    void everyShadeOfEachColourComesBackWithoutSteps() {
        SmokeRamp ramp = new SmokeRamp();
        int[] colours = {0xB4B6B8, 0x80A040, 0x102030};
        for (int rgb : colours) ramp.row(rgb);
        for (int c = 0; c < colours.length; c++) for (int k = 0; k <= 100; k++) {
            float shade = SmokeSliceMesh.SHADE_MAX * k / 100F;
            float[] p = read(ramp, SmokeRamp.u(128), SmokeRamp.v(c, shade));
            for (int ch = 0; ch < 3; ch++) {
                float full = (colours[c] >> 16 - 8 * ch & 255) * shade;
                // past white the last rows bend a little early
                assertEquals(Math.min(255F, full), p[ch + 1], full > 215 ? 12F : 0.6F, "colour " + c + " at " + shade);
            }
        }
    }

    @Test
    void aColourKeepsItsPlaceAndOnlyNewOnesArePainted() {
        SmokeRamp ramp = new SmokeRamp();
        ramp.frame();
        int a = ramp.row(0x808080), b = ramp.row(0x80C040);
        assertTrue(a != b);
        assertEquals(0, ramp.unpainted());
        assertEquals(2, ramp.used());
        ramp.painted();
        ramp.frame();
        assertEquals(a, ramp.row(0x808080));
        assertEquals(ramp.used(), ramp.unpainted());
        ramp.row(0x010101);
        assertEquals(2, ramp.unpainted());
    }

    @Test
    void withEveryColourTakenTheNearestStandsInAndTheNextFrameStartsOver() {
        SmokeRamp ramp = new SmokeRamp();
        for (int i = 0; i < SmokeRamp.COLOURS; i++) assertEquals(i, ramp.row(i * 3 << 8));
        ramp.painted();
        assertEquals(10, ramp.row(10 * 3 + 1 << 8));
        ramp.frame();
        assertEquals(0, ramp.row(0xABCDEF));
        assertEquals(0, ramp.unpainted());
    }
}
