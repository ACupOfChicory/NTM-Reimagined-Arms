package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** NTM's mob test a tick at a time along a line, with the mod's "a way begun inside is a hit" (MixinThrowableHit). */
class HitOnceTest {
    /** a creature's box on the line, 0.3 wider as NTM tests it */
    private record Mob(double from, double to) {
        boolean inside(double x) {
            return x >= from - .3 && x <= to + .3;
        }

        boolean entered(double a, double b) {
            double lo = from - .3, hi = to + .3;
            return !inside(a) && (a < lo ? b >= lo : b <= hi);
        }
    }

    private static int hits(double start, double step, Mob mob, boolean once) {
        var went = new HitOnce<Mob>();
        int hits = 0;
        for (double x = start; x < 40; x += step) {
            boolean met = mob.inside(x) || mob.entered(x, x + step);
            if (met && (!once || went.first(mob))) hits++;
        }
        return hits;
    }

    @Test void aSlowBoltHitsABodyOnce() {
        Mob player = new Mob(20, 20.6);
        int most = 0;
        for (double step : new double[] {.5, 1, 1.6, 3, 16}) for (int i = 0; i < 50; i++) {
            assertEquals(1, hits(i / 50.0 * step, step, player, true), step + " blocks a tick from " + i);
            most = Math.max(most, hits(i / 50.0 * step, step, player, false));
        }
        assertTrue(most >= 3, "with no memory of it: " + most + " times");
    }

    @Test void aShotPointBlankHits() {
        assertEquals(1, hits(20.3, .5, new Mob(20, 20.6), true));
    }

    @Test void eachOfARowIsHit() {
        var went = new HitOnce<Mob>();
        // two alike are two
        Mob a = new Mob(5, 6), b = new Mob(5, 6);
        assertTrue(went.first(a));
        assertTrue(went.first(b));
        assertFalse(went.first(a));
        assertTrue(went.had(b));
    }

    @Test void turnedBackItMeetsAgainOnlyTheOnesItLeft() {
        var went = new HitOnce<Mob>();
        Mob left = new Mob(5, 6), around = new Mob(9, 10);
        went.first(left);
        went.first(around);
        went.turned(m -> m.inside(9.5)); // the wall it bounced off is in the second one's box
        assertTrue(went.first(left));
        assertFalse(went.first(around));
    }
}
