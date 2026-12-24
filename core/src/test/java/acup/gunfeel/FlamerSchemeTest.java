package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FlamerSchemeTest {
    // a tick of a living body, NTM's fires on: the HP dealt
    private static double tick(Object body, double health, long now) {
        var hurt = FlamerScheme.tick(body, true, true, true, health, now);
        return hurt == null ? 0 : hurt.hp();
    }

    @Test
    void aHitBurnsItsLifeInBatches() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_diesel", 7, 0.1, 100, 0);
        assertTrue(FlamerScheme.journaled(body));
        assertEquals(101, FlamerScheme.left(body, 0));
        double sum = 0;
        for (long t = 1; t <= 100; t++) {
            double hp = tick(body, 1000, t);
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
        for (long t = 1; t <= 15; t++) sum += tick(body, 1000, t);
        // the first: ticks 1-10, the second 6-15, the lit floor (one hit's) never above the sum
        assertEquals(2.0, sum + tick(body, 0, 15), 1e-9);
        FlamerScheme.forget(body);
    }

    // a player respawned at once: another body with the dead one's id, equal to it as the game's entities are
    private record Body(int id, Object self) {
        @Override public boolean equals(Object o) { return o instanceof Body b && b.id == id; }
        @Override public int hashCode() { return id; }
    }

    @Test
    void theRespawnedDoesNotBurnOnWithTheDead() {
        Body dead = new Body(5, new Object()), respawned = new Body(5, new Object());
        FlamerScheme.hit(dead, "flamer.flame_napalm", 1, 0.5, 100, 0);
        assertFalse(FlamerScheme.journaled(respawned));
        assertEquals(0, FlamerScheme.left(respawned, 1));
        assertEquals(0, tick(respawned, 20, 20));
        // lit itself: its own burning alone, and the dead one's gone
        FlamerScheme.hit(respawned, "flamer.flame_gas", 2, 0.1, 10, 30);
        assertEquals("flamer.flame_gas", FlamerScheme.streamOn(respawned));
        assertEquals(11, FlamerScheme.left(respawned, 30));
        assertFalse(FlamerScheme.journaled(dead));
        FlamerScheme.forget(dead);
        assertTrue(FlamerScheme.journaled(respawned));
        FlamerScheme.forget(respawned);
        assertFalse(FlamerScheme.journaled(respawned));
    }

    @Test
    void outInWaterOrDeadForgets() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_diesel", 1, 0.5, 100, 0);
        assertNull(FlamerScheme.tick(body, false, false, true, 20, 1));
        assertFalse(FlamerScheme.journaled(body));
        FlamerScheme.hit(body, "flamer.flame_diesel", 1, 0.5, 100, 0);
        assertNull(FlamerScheme.tick(body, true, true, false, 20, 1));
        assertFalse(FlamerScheme.journaled(body));
    }

    @Test
    void enoughToKillIsDealtAtOnce() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_napalm", 1, 0.5, 100, 0);
        assertEquals(0, tick(body, 20, 1));
        assertEquals(1.0, tick(body, 0.8, 2), 1e-9);
        FlamerScheme.forget(body);
    }

    @Test
    void aPuddleBurnsAsLongAsNtmsFireIsKept() {
        Object body = new Object();
        for (long t = 0; t < 30; t++) FlamerScheme.stand(body, "flamer.flame_diesel", 3, 0.2, 60, t);
        assertEquals(0, FlamerScheme.left(body, 30));
        double sum = 0;
        long t = 1;
        // out of it at tick 29: sixty more
        for (; FlamerScheme.journaled(body); t++) sum += tick(body, 1000, t);
        assertEquals(90, t);
        assertEquals(89 * 0.2, sum, 1e-9);
    }

    @Test
    void firesDoNotAddUp() {
        Object body = new Object();
        double sum = 0;
        String who = "";
        for (long t = 0; t < 100; t++) {
            // two puddles of one flamer, another's as strong, a weaker; from tick 50 a stronger lump
            FlamerScheme.stand(body, "flamer.flame_diesel", 3, 0.2, 60, t);
            FlamerScheme.stand(body, "flamer.flame_diesel", 3, 0.2, 60, t);
            FlamerScheme.stand(body, "flamer_topaz.flame_gas", 4, 0.2, 60, t);
            FlamerScheme.stand(body, "flamer.flame_gas", 5, 0.1, 60, t);
            if (t >= 50) FlamerScheme.stand(body, "flamer.flame_balefire", 6, 0.3, 20, t);
            var hurt = FlamerScheme.tick(body, true, true, true, 1000, t + 1);
            if (hurt == null) continue;
            sum += hurt.hp();
            who += hurt.shooter();
        }
        assertEquals(50 * 0.2 + 50 * 0.3, sum, 1e-9);
        assertEquals("3333366666", who);
        FlamerScheme.forget(body);
    }

    @Test
    void aWeakerFireTakesOverWhenTheStrongerIsOut() {
        Object body = new Object();
        FlamerScheme.stand(body, "flamer.flame_balefire", 6, 0.3, 20, 0);
        double sum = 0;
        FlamerScheme.Hurt last = null;
        for (long t = 0; t < 60; t++) {
            FlamerScheme.stand(body, "flamer.flame_diesel", 3, 0.2, 60, t);
            var hurt = FlamerScheme.tick(body, true, true, true, 1000, t + 1);
            if (hurt == null) continue;
            sum += hurt.hp();
            last = hurt;
        }
        assertEquals(20 * 0.3 + 40 * 0.2, sum, 0.3 + 1e-9);
        assertEquals("flamer.flame_diesel", last.pair());
        assertEquals(3, last.shooter());
        FlamerScheme.forget(body);
    }

    @Test
    void aPuddleWaitsForTheStreamToStop() {
        Object body = new Object();
        double sum = 0;
        // a stream's hit each tick to tick 40 in a puddle, then the puddle alone
        for (long t = 0; t <= 100; t++) {
            if (t <= 40) FlamerScheme.hit(body, "flamer.flame_gas", 1, 0.001, 1, t);
            FlamerScheme.stand(body, "flamer.flame_diesel", 3, 0.2, 60, t);
            if (t == 60) assertEquals(0.041, sum, 1e-9);
            sum += tick(body, 1000, t + 1);
        }
        assertEquals(0.041 + 0.2 * 41, sum + tick(body, 0, 101), 1e-9);
        FlamerScheme.forget(body);
    }

    @Test
    void waterPutsOutEachFireByItsFuel() {
        Object body = new Object();
        FlamerScheme.hit(body, "flamer.flame_balefire", 1, 0.1, 300, 0);
        FlamerScheme.stand(body, "flamer.flame_napalm", 3, 0.5, 60, 0);
        for (long t = 1; t <= 30; t++) tick(body, 1000, t);
        // wet: the napalm is out, the balefire's hit burns on
        double sum = 0;
        for (long t = 31; t <= 40; t++) {
            var hurt = FlamerScheme.tick(body, true, false, true, 1000, t);
            if (hurt != null) sum += hurt.hp();
        }
        assertEquals(10 * 0.1, sum, 1e-9);
        assertNull(FlamerScheme.standingOn(body));
        assertEquals("flamer.flame_balefire", FlamerScheme.streamOn(body));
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
