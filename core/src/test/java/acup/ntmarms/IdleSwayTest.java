package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IdleSwayTest {
    private static final float DT = 1F / 60F;

    private static float[] parts(WalkSprintBase.Pose p) {
        return new float[] {p.pitch(), p.yaw(), p.roll(), p.x(), p.y(), p.z()};
    }

    // {least, most, mean} of each part over a cycle
    private static float[][] cycle(boolean pistol) {
        float[][] r = new float[6][];
        for (int k = 0; k < 6; k++) r[k] = new float[] {Float.MAX_VALUE, -Float.MAX_VALUE, 0F};
        int n = 2000;
        for (int i = 0; i < n; i++) {
            float[] v = parts(IdleSway.at(IdleSway.PERIOD * i / n, pistol, 1F));
            for (int k = 0; k < 6; k++) {
                r[k][0] = Math.min(r[k][0], v[k]);
                r[k][1] = Math.max(r[k][1], v[k]);
                r[k][2] += v[k] / n;
            }
        }
        return r;
    }

    // the span of each part over a cycle against the measured one: degrees, then the gun's length
    @Test
    void spansAsMeasured() {
        float[][] measured = {{1.49F, 1.00F, 1.66F, 0.0057F, 0.0165F, 0.0017F}, {1.49F, 1.00F, 1.66F, 0.0041F, 0.0066F, 0.0009F}};
        for (int c = 0; c < 2; c++) {
            float[][] r = cycle(c == 0);
            for (int k = 0; k < 6; k++)
                assertEquals(measured[c][k], r[k][1] - r[k][0], measured[c][k] * 0.25F, "class " + c + " part " + k);
        }
    }

    // it does not move the gun from where it is held
    @Test
    void aboutTheRest() {
        for (boolean pistol : new boolean[] {true, false}) {
            float[][] r = cycle(pistol);
            for (int k = 0; k < 6; k++) assertEquals(0F, r[k][2], 0.05F * (r[k][1] - r[k][0]) + 1e-5F, "part " + k);
        }
    }

    // no jump from frame to frame, over the end of the cycle too: the jolt's quickest turn is under 0.6 degrees a frame
    @Test
    void nothingJumps() {
        IdleSway s = new IdleSway();
        float[] last = null;
        for (int i = 0; i < 60 * 16; i++) {
            s.step(DT, true, 0F, 0F);
            float[] v = parts(s.pose(false, 0F, 1F));
            if (last != null) for (int k = 0; k < 6; k++) assertTrue(Math.abs(v[k] - last[k]) < (k < 3 ? 0.6F : 0.002F), "frame " + i + " part " + k);
            last = v;
        }
    }

    // comes in from nothing, gives way to the walk and the run as they come in, and starts over after them
    @Test
    void whatTheWalkAndTheRunLeave() {
        IdleSway s = new IdleSway();
        s.step(DT, true, 0F, 0F);
        assertTrue(s.share() > 0F && s.share() < 0.02F);
        for (int i = 0; i < 60; i++) s.step(DT, true, 0F, 0F);
        assertEquals(1F, s.share());
        s.step(DT, true, 0.5F, 0F);
        assertEquals(0.5F, s.share(), 1e-6F);
        s.step(DT, true, 0F, 0.5F);
        assertEquals(0.5F, s.share(), 1e-6F);
        assertTrue(s.time() > 1F);
        for (float[] w : new float[][] {{1F, 0F}, {0F, 1F}}) {
            s.step(DT, true, w[0], w[1]);
            assertEquals(0F, s.share());
            assertEquals(0F, s.time());
        }
    }

    // a gun not yet measured, or the setting off
    @Test
    void off() {
        IdleSway s = new IdleSway();
        for (int i = 0; i < 60; i++) s.step(DT, false, 0F, 0F);
        assertEquals(0F, s.share());
        for (float v : parts(s.pose(true, 0F, 1F))) assertEquals(0F, v, 1e-9F);
    }

    @Test
    void almostStillAimed() {
        IdleSway s = new IdleSway();
        while (s.time() < 3.5F) s.step(DT, true, 0F, 0F);
        float[] hip = parts(s.pose(false, 0F, 1F)), aimed = parts(s.pose(false, 1F, 1F));
        assertTrue(hip[2] > 1F, "the jolt is on");
        for (int k = 0; k < 6; k++) assertEquals(hip[k] * IdleSway.AIMED, aimed[k], Math.abs(hip[k]) * 0.02F + 1e-6F, "part " + k);
    }
}
