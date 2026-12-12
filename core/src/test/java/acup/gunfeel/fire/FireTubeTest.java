package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.gunfeel.Vec3d;
import org.junit.jupiter.api.Test;

// The stream's touch of a mob's box (FireTube): how far off the axis, by the ellipse of its edge
class FireTubeTest {
    // a tick's way along +x at y = 1.5 (a zombie's box 0.6 wide, 1.95 high, its centre 5 blocks on)
    private static final Vec3d A = new Vec3d(4, 1.5, 0), B = new Vec3d(5, 1.5, 0);

    private static FireTube.Touch box(double dz, double dy, double ru, double rw) {
        return FireTube.touch(A, B, ru, rw, 4.7, 0 + dy, -0.3 + dz, 5.3, 1.95 + dy, 0.3 + dz);
    }

    @Test
    void throughTheBoxIsTheCentre() {
        var t = box(0, 0, 0.5, 0.5);
        assertNotNull(t);
        assertEquals(0, t.rho(), 1e-9);
        assertTrue(t.along() >= 0.7 - FireTube.STEP && t.along() <= 0.7 + 1e-9, "the first slice inside the box");
    }

    @Test
    void besideTheBoxBySideways() {
        // its near side 0.25 off the axis, the stream 0.5 wide sideways: halfway out
        var t = box(0.55, 0, 0.5, 0.2);
        assertNotNull(t);
        assertEquals(0.5, t.rho(), 1e-6);
        assertEquals(0.25, t.onBox().z(), 1e-6);
        assertEquals(1.5, t.onBox().y(), 1e-6);
        // past the edge: none
        assertNull(box(0.85, 0, 0.5, 0.2));
    }

    @Test
    void aboveTheBoxByUp() {
        // its top 0.1 under the axis: the stream 0.2 high there, halfway
        var t = box(0, -0.55, 0.05, 0.2);
        assertNotNull(t);
        assertEquals(0.5, t.rho(), 1e-6);
        assertNull(box(0, -0.75, 0.05, 0.2));
    }

    @Test
    void aCornerByTheEllipse() {
        // the box's corner 0.3 aside and 0.1 under: (0.3/0.6)² + (0.1/0.2)² = 0.5
        var t = FireTube.touch(A, B, 0.6, 0.2, 4.7, 0, 0.3, 5.3, 1.4, 1.0);
        assertNotNull(t);
        assertEquals(Math.sqrt(0.5), t.rho(), 1e-6);
    }

    @Test
    void notPastTheTicksWay() {
        // the box 1 block past the way's end, on the axis: the next tick's
        assertNull(FireTube.touch(A, B, 0.5, 0.5, 6.0, 0, -0.3, 6.6, 1.95, 0.3));
    }

    @Test
    void aSlantedWay() {
        // down at 45° toward the box's top, ending 0.15 over it: the slice there meets the top 0.15·√2 off the axis
        var t = FireTube.touch(new Vec3d(4.5, 2.8, 0), new Vec3d(5.2, 2.1, 0), 0.3, 0.3, 4.7, 0, -0.3, 5.3, 1.95, 0.3);
        assertNotNull(t);
        assertEquals(0.15 * Math.sqrt(2) / 0.3, t.rho(), 1e-6);
    }

    @Test
    void theCentreBurnsMoreAndTheMeanIsOne() {
        assertEquals(1 / 0.7, FireTube.share(0), 1e-9);
        assertEquals(0.4 / 0.7, FireTube.share(1), 1e-9);
        // over an even disk
        double sum = 0;
        int n = 0;
        for (double x = -1; x <= 1; x += 0.002)
            for (double y = -1; y <= 1; y += 0.002) {
                double r = Math.hypot(x, y);
                if (r > 1) continue;
                sum += FireTube.share(r);
                n++;
            }
        assertEquals(1.0, sum / n, 1e-3);
    }

    @Test
    void theLooksSettingsDoNotMoveTheDamage() {
        double[] before = FireTube.radius(FireStreamWidth.NAPALM, false, 6);
        double[] look = FireStreamWidth.halfAxes(FireStreamWidth.NAPALM, false, 6);
        double open = FireStreamDrops.TUNE_OPEN[FireStreamWidth.NAPALM], width = FireStreamDrops.TUNE_WIDTH[FireStreamWidth.NAPALM];
        double shell = FireMuzzleLook.SHELL_R[FireStreamWidth.NAPALM];
        try {
            FireStreamDrops.TUNE_OPEN[FireStreamWidth.NAPALM] = 3;
            FireStreamDrops.TUNE_WIDTH[FireStreamWidth.NAPALM] = 1;
            FireMuzzleLook.SHELL_R[FireStreamWidth.NAPALM] = 2;
            assertTrue(FireStreamWidth.halfAxes(FireStreamWidth.NAPALM, false, 6)[0] > look[0] + 0.5);
            assertArrayEquals(before, FireTube.radius(FireStreamWidth.NAPALM, false, 6), 0);
        } finally {
            FireStreamDrops.TUNE_OPEN[FireStreamWidth.NAPALM] = open;
            FireStreamDrops.TUNE_WIDTH[FireStreamWidth.NAPALM] = width;
            FireMuzzleLook.SHELL_R[FireStreamWidth.NAPALM] = shell;
        }
    }
}
