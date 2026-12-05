package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** FireOver's choice: a Daybreaker's shell lays its own over burning ground; a stream's bullet makes the nearest burn on. */
class FireOverTest {
    @Test
    void shellOverAStreamsSmallFiresLaysItsOwn() {
        // the owner 11-20: a napalm stream's fires (2.5 across) all round where the shell (6 across) hits, one on its spot
        double[] d2 = {0.5 * 0.5, 1.8 * 1.8, 2.2 * 2.2, 3.0 * 3.0};
        float[] w = {2.5F, 2.5F, 2.5F, 2.5F};
        assertEquals(-1, FireOver.over(d2, w, 4, true, 6F));
    }

    @Test
    void shellOnItsSpotLaysItsOwnUpToThree() {
        double[] d2 = {0.1, 0.2, 0.3};
        float[] w = {6F, 6F, 6F};
        assertEquals(-1, FireOver.over(d2, w, 2, true, 6F));
        // a third as wide on the spot: the nearest of them burns on instead
        assertEquals(0, FireOver.over(d2, w, 3, true, 6F));
        // as wide but off the spot: laid
        double[] off = {1.2 * 1.2, 1.5 * 1.5, 2.0 * 2.0};
        assertEquals(-1, FireOver.over(off, w, 3, true, 6F));
    }

    @Test
    void streamsBulletMakesTheNearestBurnOn() {
        double[] d2 = {4.0, 1.0, 9.0};
        float[] w = {2.5F, 2.5F, 6F};
        assertEquals(1, FireOver.over(d2, w, 3, false, 2.5F));
        assertEquals(-1, FireOver.over(d2, w, 0, false, 2.5F));
    }
}
