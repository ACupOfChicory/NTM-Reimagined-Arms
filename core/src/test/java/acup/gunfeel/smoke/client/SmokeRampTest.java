package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The picture of the slices under a shader pack: read back, it gives the corners' own opacity and colour. */
class SmokeRampTest {
    // the picture read as the card does, evenly between two texels of the row
    private static float[] read(SmokeRamp ramp, float u, float v) {
        float y = v * SmokeRamp.ROWS - 0.5F;
        assertEquals(Math.round(y), y, 1e-4F, "between two rows");
        float x = Math.clamp(u * SmokeRamp.WIDTH - 0.5F, 0F, SmokeRamp.WIDTH - 1F);
        int x0 = (int) x, x1 = Math.min(x0 + 1, SmokeRamp.WIDTH - 1);
        int a = ramp.pixel(x0, Math.round(y)), b = ramp.pixel(x1, Math.round(y));
        float alpha = (a >>> 24) + ((b >>> 24) - (a >>> 24)) * (x - x0);
        assertEquals(a & 0xFFFFFF, b & 0xFFFFFF);
        return new float[] {alpha, a & 0xFFFFFF};
    }

    @Test
    void everyOpacityComesBackAtCornersAndBetween() {
        SmokeRamp ramp = new SmokeRamp();
        int row = ramp.row(0xFF123456);
        for (int a = 0; a <= 255; a++) {
            float[] p = read(ramp, SmokeRamp.u(a), SmokeRamp.v(row));
            assertEquals(a, p[0], 0.51F);
            assertEquals(0x123456, (int) p[1]);
        }
        for (int k = 0; k <= 100; k++) {
            float t = k / 100F, u = SmokeRamp.u(6) + (SmokeRamp.u(40) - SmokeRamp.u(6)) * t;
            assertEquals(6 + 34 * t, read(ramp, u, SmokeRamp.v(row))[0], 0.51F);
        }
        assertEquals(0F, read(ramp, SmokeRamp.u(0), SmokeRamp.v(row))[0]);
        assertEquals(255F, read(ramp, SmokeRamp.u(255), SmokeRamp.v(row))[0]);
    }

    @Test
    void aColourKeepsItsRowAndOnlyNewOnesArePainted() {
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
    void withEveryRowTakenTheNearestStandsInAndTheNextFrameStartsOver() {
        SmokeRamp ramp = new SmokeRamp();
        for (int i = 0; i < SmokeRamp.ROWS; i++) assertEquals(i, ramp.row(i * 3 << 8));
        ramp.painted();
        assertEquals(10, ramp.row(10 * 3 + 1 << 8));
        ramp.frame();
        assertEquals(0, ramp.row(0xABCDEF));
        assertEquals(0, ramp.unpainted());
        assertEquals(0xABCDEF, ramp.pixel(0, 0) & 0xFFFFFF);
    }
}
