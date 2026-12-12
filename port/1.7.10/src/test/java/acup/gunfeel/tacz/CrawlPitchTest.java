package acup.gunfeel.tacz;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The view of a lying player stays within the angles, a turn of the mouse being 0.15 degrees a unit, down positive. */
class CrawlPitchTest {
    private static double turned(double pitch, double by) {
        return pitch + CrawlPitch.clamp(by, pitch, 30F, 10F) * 0.15F;
    }

    @Test
    void theViewStopsAtTheAngles() {
        assertEquals(-30.0, turned(0, -1000), 1e-6);
        assertEquals(10.0, turned(0, 1000), 1e-6);
        assertEquals(3.0, turned(0, 20), 1e-6);
    }

    // lying down while looking higher or lower than the angles let: no jump, only the way back
    @Test
    void aViewPastThemOnlyComesBack() {
        assertEquals(-60.0, turned(-60, -100), 1e-6);
        assertEquals(-45.0, turned(-60, 100), 1e-6);
        assertEquals(50.0, turned(50, 100), 1e-6);
        assertEquals(47.0, turned(50, -20), 1e-6);
    }
}
