package acup.ntmarms.scope;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.ntmarms.tacz.ScopeZoom;
import org.junit.jupiter.api.Test;

class ScopeZoomTest {
    @Test
    void theZoomIsWholeAtTheEyeAndNoneAtTheHip() {
        for (double fov : new double[] {30, 70, 110}) {
            assertEquals(fov, ScopeZoom.zoomed(3.3, 0, fov), 1e-9);
            assertEquals(Math.tan(Math.toRadians(fov / 2)) / 3.3, Math.tan(Math.toRadians(ScopeZoom.zoomed(3.3, 1, fov) / 2)), 1e-9);
            assertEquals(1, ScopeZoom.sensitivity(3.3, 0, fov), 1e-9);
        }
    }

    @Test
    void theMouseSlowsAsTheZoomGrows() {
        double before = 1;
        for (int i = 1; i <= 20; i++) {
            double now = ScopeZoom.sensitivity(3.3, i / 20D, 70);
            assertTrue(now < before && now > 1 / 3.6, i + ": " + now);
            before = now;
        }
    }
}
