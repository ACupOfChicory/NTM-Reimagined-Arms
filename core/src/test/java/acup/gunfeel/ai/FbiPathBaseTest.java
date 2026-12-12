package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class FbiPathBaseTest {
    private static boolean rebuild(boolean had, double lx, double ly, double lz, double x, double y, double z, int age, boolean done) {
        return FbiPathBase.rebuild(had, lx, ly, lz, x, y, z, age, done, FbiPathBase.RADIUS, FbiPathBase.MAX_AGE);
    }

    @Test
    void searchesWhenItMust() {
        assertTrue(rebuild(false, 0, 0, 0, 0, 0, 0, 1, false), "no last path");
        assertTrue(rebuild(true, 0, 0, 0, 0, 0, 0, 1, true), "the last path done");
        assertTrue(rebuild(true, 0, 0, 0, 0, 0, 0, FbiPathBase.MAX_AGE, false), "too old");
        assertTrue(rebuild(true, 0, 0, 0, 0, 0, 0, -5, false), "the tick count went back (a new entity's)");
        assertTrue(rebuild(true, 0.5, 64, 0.5, 3.5, 64, 0.5, 1, false), "the point 3 blocks off");
        assertTrue(rebuild(true, 0.5, 64, 0.5, 2.5, 65, 0.5, 1, false), "the point just over 2 blocks off");
        assertFalse(rebuild(true, 0.5, 64, 0.5, 2.5, 64, 0.5, 1, false), "the point 2 blocks off");
        assertFalse(rebuild(true, 0.5, 64, 0.5, 1.5, 65, 0.5, FbiPathBase.MAX_AGE - 1, false), "near and young");
        assertFalse(rebuild(true, 0.5, 64, 0.5, 0.5, 64, 0.5, 0, false), "the same tick");
    }

    // an agent's point walking about tick by tick: what goes back in is never further than RADIUS from the point
    // asked for nor older than MAX_AGE - 1 ticks, and a search is there at least every MAX_AGE ticks
    @Test
    void whatGoesBackInStaysNearAndYoung() {
        Random r = new Random(7);
        for (int run = 0; run < 200; run++) {
            double x = r.nextInt(64) + .5, y = 64, z = r.nextInt(64) + .5, lx = 0, ly = 0, lz = 0;
            int at = 0, searches = 0;
            boolean had = false;
            for (int t = 0; t < 400; t++) {
                double step = r.nextInt(10) == 0 ? 3 + r.nextInt(14) : r.nextInt(3) - 1;
                if (r.nextBoolean()) x += step; else z += step;
                if (r.nextInt(20) == 0) y += r.nextInt(3) - 1;
                boolean done = r.nextInt(50) == 0;
                if (rebuild(had, lx, ly, lz, x, y, z, t - at, done)) {
                    had = true;
                    lx = x;
                    ly = y;
                    lz = z;
                    at = t;
                    searches++;
                } else {
                    double d = Math.sqrt((x - lx) * (x - lx) + (y - ly) * (y - ly) + (z - lz) * (z - lz));
                    assertTrue(d <= FbiPathBase.RADIUS, "put back " + d + " blocks off");
                    assertTrue(t - at < FbiPathBase.MAX_AGE, "put back " + (t - at) + " ticks old");
                    assertFalse(done, "put back done");
                }
            }
            assertTrue(searches >= 400 / FbiPathBase.MAX_AGE, "searches " + searches);
        }
    }
}
