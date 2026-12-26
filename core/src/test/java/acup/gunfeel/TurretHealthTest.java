package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.TurretHealth.How;
import acup.gunfeel.TurretHealth.Look;

/** What a turret stands, what takes it down and what mends it. */
class TurretHealthTest {
    private static final HurtNumbers N = HurtNumbers.get();

    private static int hits(String turret, How how, double damage) {
        TurretHealth h = TurretHealth.sound(TurretHealth.whole(N, turret));
        int n = 0;
        while (!h.broken()) {
            h = h.hit(TurretHealth.taken(how, damage), n);
            n++;
        }
        return n;
    }

    @Test
    void theTablesNineHaveHealthAndTheSiegeOnesNone() {
        Map<String, Integer> shown = Map.of("sentry", 98, "friendly", 178, "chekhov", 249, "fritz", 253, "tauon", 316, "richard", 320, "howard", 350, "jeremy", 373,
                "maxwell", 440);
        shown.forEach((turret, hp) -> assertEquals(hp, TurretHealth.sound(TurretHealth.whole(N, "turret_" + turret)).shownWhole(), turret));
        for (String none : new String[] {"turret_arty", "turret_himars", "turret_of_another_mod", "sentry_gun"}) assertEquals(0, TurretHealth.whole(N, none), none);
        assertEquals(0, TurretHealth.whole(N, null));
    }

    @Test
    void aRuinStandsHalf() {
        for (String turret : new String[] {"turret_sentry", "turret_howard"})
            assertEquals(TurretHealth.whole(N, turret) / 2, TurretHealth.whole(N, turret + "_damaged"), 1e-3, turret);
    }

    @Test
    void theHousingHoldsAWeakBulletBetterThanAStrongOne() {
        assertEquals(0.8, TurretHealth.taken(How.SHOT, 3), 1e-9);
        assertEquals(4.4, TurretHealth.taken(How.SHOT, 7.5), 1e-9);
        assertEquals(28.4, TurretHealth.taken(How.SHOT, 37.5), 1e-9);
        // a Panzerschreck's HEAT straight in: 12.5 thrice, its blast apart
        assertEquals(28.4, TurretHealth.taken(How.SHOT, 12.5 * TurretHealth.JET), 1e-9);
        // under the threshold a fifth still comes through
        assertEquals(0.2, TurretHealth.taken(How.SHOT, 1), 1e-9);
        assertEquals(0, TurretHealth.taken(How.SHOT, 0));
        assertEquals(0, TurretHealth.taken(How.SHOT, Double.NaN));
    }

    @Test
    void aBlastComesWholeAndABladeALittle() {
        assertEquals(40, TurretHealth.taken(How.BLAST, 40), 1e-9);
        assertEquals(0.5, TurretHealth.taken(How.BLAST, 0.5), 1e-9);
        assertEquals(3, TurretHealth.taken(How.BLOW, 10), 1e-9);
    }

    @Test
    void itFallsAtItsLastPoint() {
        assertEquals(23, hits("turret_sentry", How.SHOT, 7.5));
        assertEquals(57, hits("turret_chekhov", How.SHOT, 7.5));
        assertEquals(12, hits("turret_sentry_damaged", How.SHOT, 7.5));
        assertEquals(5, hits("turret_sentry", How.BLAST, 20));
        // an instant kill's infinite damage
        assertEquals(1, hits("turret_maxwell", How.BLAST, Double.POSITIVE_INFINITY));
    }

    @Test
    void nothingTakenIsNoHit() {
        TurretHealth h = TurretHealth.sound(100).hit(10, 50);
        assertSame(h, h.hit(0, 90));
        assertEquals(50, h.hitAt());
    }

    @Test
    void mendingTakesAQuarterAndQuiet() {
        TurretHealth h = TurretHealth.sound(100).hit(60, 1000);
        assertEquals(200, h.quiet(1000));
        assertEquals(1, h.quiet(1199));
        assertFalse(h.mendable(1199));
        assertTrue(h.mendable(1200));
        h = h.mend();
        assertEquals(35, h.lost(), 1e-9);
        // one quiet is enough for the whole of it, a new hit starts another
        assertTrue(h.mendable(1200));
        assertFalse(h.hit(1, 1201).mendable(1210));
        h = h.mend().mend();
        assertEquals(0, h.lost());
        assertFalse(h.mendable(5000));
        assertFalse(TurretHealth.sound(100).hit(100, 0).mendable(5000), "a broken one is gone");
    }

    @Test
    void fourMendingsMakeAnyTurretWhole() {
        for (String turret : new String[] {"sentry", "friendly", "chekhov", "jeremy", "richard", "fritz", "howard", "tauon", "maxwell"}) {
            double whole = TurretHealth.whole(N, "turret_" + turret);
            TurretHealth h = TurretHealth.sound(whole).hit(whole - 1e-7, 0);
            for (int i = 0; i < 4; i++) h = h.mend();
            assertFalse(h.hurt(), turret);
        }
    }

    @Test
    void anotherWorldsClockDoesNotHoldTheTorch() {
        assertEquals(0, TurretHealth.standing(100, 50, 900_000).quiet(20));
        assertEquals(0, TurretHealth.standing(100, 50, TurretHealth.NEVER).quiet(0));
    }

    @Test
    void oneReadFromAWorldStands() {
        assertFalse(TurretHealth.standing(100, 250, 0).broken(), "the table gave it more when it was hit");
        assertEquals(0, TurretHealth.standing(100, Double.NaN, 0).lost());
        assertEquals(0, TurretHealth.standing(100, -5, 0).lost());
        assertEquals(40, TurretHealth.standing(100, 40, 7).lost());
        assertThrows(IllegalArgumentException.class, () -> TurretHealth.sound(0));
    }

    @Test
    void whatAPlayerIsTold() {
        TurretHealth h = TurretHealth.sound(TurretHealth.whole(N, "turret_chekhov"));
        assertEquals(249, h.shownLeft());
        assertEquals(248, h.hit(0.2, 0).shownLeft(), "hurt, so not the whole");
        assertEquals(1, h.hit(h.whole() - 0.01, 0).shownLeft(), "stands, so not 0");
        assertEquals(0, h.hit(h.whole(), 0).shownLeft());
        TurretHealth t = TurretHealth.sound(100);
        assertEquals(Look.SOUND, t.hit(49, 0).look());
        assertEquals(Look.SMOKING, t.hit(50, 0).look());
        assertEquals(Look.SPARKING, t.hit(75, 0).look());
    }
}
