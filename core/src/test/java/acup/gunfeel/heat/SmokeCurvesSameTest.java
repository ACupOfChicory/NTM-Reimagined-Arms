package acup.gunfeel.heat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import acup.gunfeel.smoke.SmokeFogBase;

// 26.2's SmokeLight.brightness and OverheatSmoke.extraMillis as they were (main d700e9a, word for word but the game's
// reads: the cell's raw light, the gun's heat) against core's SmokeFogBase.brightness and OverheatBase.smokeExtraMillis
class SmokeCurvesSameTest {
    static float oldBrightness(int v) {
        float b = Math.clamp(v / 15F, 0F, 1F);
        // the vanilla curve of light level to brightness, with no dimension ambient light
        return b / (4F - 3F * b);
    }

    static final int EXTRA = 8000;

    static int oldExtraMillis(float h) {
        return Math.round(EXTRA * OverheatBase.ramp(h, OverheatBase.SMOKE_FROM, 1F));
    }

    @Test
    void lightAsBefore() {
        for (int v = -20; v <= 40; v++) assertEquals(Float.floatToRawIntBits(oldBrightness(v)), Float.floatToRawIntBits(SmokeFogBase.brightness(v)), "raw " + v);
    }

    @Test
    void smokeAsBefore() {
        float[] edges = {Float.NaN, Float.NEGATIVE_INFINITY, -1F, 0F, Math.nextDown(0.5F), 0.5F, Math.nextUp(0.5F), 1F, Math.nextUp(1F), 3F, Float.POSITIVE_INFINITY};
        for (float h : edges) assertEquals(oldExtraMillis(h), OverheatBase.smokeExtraMillis(h), "heat " + h);
        for (int i = 0; i <= 1_000_000; i++) {
            float h = -0.25F + i * 1.5e-6F;
            assertEquals(oldExtraMillis(h), OverheatBase.smokeExtraMillis(h), "heat " + h);
        }
    }
}
