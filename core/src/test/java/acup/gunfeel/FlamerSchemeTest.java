package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FlamerSchemeTest {
    @Test
    void aHitBurnsItsLifeInBatches() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_diesel", 7, 0.1, 100, 0);
        assertTrue(FlamerScheme.journaled(body));
        assertEquals(7, FlamerScheme.shooterOn(body));
        assertEquals(101, FlamerScheme.left(body, 0));
        double sum = 0;
        for (long t = 1; t <= 100; t++) {
            double hp = FlamerScheme.tick(body, true, true, 1000, t);
            if (t % FlamerScheme.BATCH != 0) assertEquals(0, hp, "tick " + t);
            sum += hp;
        }
        assertEquals(10, sum, 1e-9);
        assertEquals(1, FlamerScheme.left(body, 100));
        FlamerScheme.forget(body);
    }

    @Test
    void hitsAddUpAndEndEachInTurn() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_gas", 1, 0.1, 10, 0);
        FlamerScheme.hit(body, "flamer.flame_gas", 1, 0.1, 10, 5);
        double sum = 0;
        for (long t = 1; t <= 15; t++) sum += FlamerScheme.tick(body, true, true, 1000, t);
        // the first: ticks 1-10, the second 6-15, the lit floor (one hit's) never above the sum
        assertEquals(2.0, sum + FlamerScheme.tick(body, true, true, 0, 15), 1e-9);
        FlamerScheme.forget(body);
    }

    @Test
    void outInWaterOrDeadForgets() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_diesel", 1, 0.5, 100, 0);
        assertEquals(0, FlamerScheme.tick(body, false, true, 20, 1));
        assertFalse(FlamerScheme.journaled(body));
        FlamerScheme.hit(body, "flamer.flame_diesel", 1, 0.5, 100, 0);
        assertEquals(0, FlamerScheme.tick(body, true, false, 20, 1));
        assertFalse(FlamerScheme.journaled(body));
    }

    @Test
    void enoughToKillIsDealtAtOnce() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_napalm", 1, 0.5, 100, 0);
        assertEquals(0, FlamerScheme.tick(body, true, true, 20, 1));
        assertEquals(1.0, FlamerScheme.tick(body, true, true, 0.8, 2), 1e-9);
        FlamerScheme.forget(body);
    }

    @Test
    void aPuddleKeepsOneHitBurning() {
        Object body = new Object();
        FlamerScheme.lit(body, "flamer.flame_diesel", 3, 0.2, 0);
        double sum = 0;
        for (long t = 1; t <= 30; t++) sum += FlamerScheme.tick(body, true, true, 1000, t);
        assertEquals(6.0, sum, 1e-9);
        assertEquals(0, FlamerScheme.left(body, 30));
        FlamerScheme.forget(body);
    }

    @Test
    void theBurningHurtIsMarked() {
        Object body = new Object();
        assertFalse(FlamerScheme.burningNow());
        boolean in = FlamerScheme.burnNow(body, () -> FlamerScheme.burningNow(body) && FlamerScheme.burningNow());
        assertTrue(in);
        assertFalse(FlamerScheme.burningNow(body));
    }
}
