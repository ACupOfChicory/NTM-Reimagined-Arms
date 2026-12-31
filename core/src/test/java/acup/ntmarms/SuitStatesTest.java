package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A shock and a held flight, by ticks; the most a set's wearer runs. */
class SuitStatesTest {
    private static final HurtNumbers N = HurtNumbers.get();
    private final UUID one = new UUID(1, 1), two = new UUID(2, 2);

    @AfterEach
    void clear() {
        SuitStates.clear();
    }

    @Test
    void twoBoltsAreOneShock() {
        assertFalse(SuitStates.shocked(one, 100));
        assertTrue(SuitStates.shock(one, N, 100));
        assertFalse(SuitStates.shock(one, N, 110), "the second bolt");
        assertTrue(SuitStates.shocked(one, 100 + N.shockTicks() - 1));
        assertFalse(SuitStates.shocked(one, 100 + N.shockTicks()), "it does not last longer for it");
        assertFalse(SuitStates.shock(one, N, 100 + N.shockTicks() + N.shockFree() - 1));
        assertTrue(SuitStates.shock(one, N, 100 + N.shockTicks() + N.shockFree()));
        assertFalse(SuitStates.shocked(two, 100), "another's");
    }

    @Test
    void aNewBodyHasNoShock() {
        SuitStates.shock(one, N, 100);
        SuitStates.hold(one, 100);
        SuitStates.forget(one);
        assertFalse(SuitStates.shocked(one, 101));
        assertFalse(SuitStates.held(one, 101));
    }

    @Test
    void aHitHoldsTheFlightFiveSeconds() {
        assertTrue(SuitStates.hold(one, 100));
        assertFalse(SuitStates.hold(one, 105), "a stream of bullets is no stream of packets");
        assertTrue(SuitStates.hold(one, 110));
        assertTrue(SuitStates.held(one, 209));
        assertFalse(SuitStates.held(one, 210));
        assertTrue(SuitStates.hold(one, 5), "another world's clock");
    }

    @Test
    void aHeldFlightIsTenBlocksASecond() {
        assertEquals(1, SuitStates.held(0.3));
        assertEquals(0.5, 2.0 * SuitStates.held(2.0), 1e-9);
    }

    @Test
    void theServerSeesOneWhoDoesNotHeedIt() {
        var honest = new SuitStates.Watch();
        for (int i = 0; i < 200; i++) assertFalse(honest.tick(i * 0.55, 100, 0), "tick " + i);
        var late = new SuitStates.Watch();
        for (int i = 0; i < 200; i++) assertFalse(late.tick(i / 5 * 5 * 0.5, 100, 0), "five ticks' moves in one, tick " + i);
        var teleported = new SuitStates.Watch();
        for (int i = 0; i < 10; i++) assertFalse(teleported.tick(i < 5 ? 0 : 500, 100, 0));
        var fast = new SuitStates.Watch();
        int at = 0;
        while (at < 40 && !fast.tick(7 + at * 2.0, 100, 3)) at++;
        assertTrue(at < SuitStates.Watch.TICKS, "caught at " + at);
        assertEquals(7, fast.x());
        assertEquals(3, fast.z());
    }

    @Test
    void theBoostsTogetherAreAThirdMore() {
        // Speed II
        assertEquals(1.35, 1.4 * ArmorAbilitiesBase.paceCut(0.1, 0, 0, 1.4), 1e-9);
        // the DNS suit's sprint adds two and a half times the pace, with Speed III on top
        assertEquals(1.35, 3.5 * 1.6 * ArmorAbilitiesBase.paceCut(0.1, 0.25, 0, 1.6), 1e-9);
        assertEquals(1, ArmorAbilitiesBase.paceCut(0.1, 0, 0.1, 1.2));
        assertEquals(1, ArmorAbilitiesBase.paceCut(0, 1, 0, 1));
    }
}
