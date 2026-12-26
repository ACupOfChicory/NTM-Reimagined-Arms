package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Two loaded one-shot guns, one after the other. */
class HurtPauseTest {
    private static final UUID ONE = new UUID(0, 1), TWO = new UUID(0, 2);

    private static int delay(String gun, String ammo) {
        return HurtNumbers.get().shot(gun, ammo, null).delay();
    }

    @AfterEach
    void forget() {
        HurtPause.forget();
    }

    @Test
    void aBeltOfLaunchersWaits() {
        int rocket = delay("panzerschreck", "rocket_he"), stinger = delay("stinger", "rocket_he"), rifle = delay("g3", "r556_ap");
        assertEquals(40, rocket);
        assertFalse(HurtPause.held(ONE, rocket, 100));
        HurtPause.fired(ONE, rocket, 100);
        assertFalse(HurtPause.held(ONE, rocket, 100), "a double barrel's second barrel is the same press");
        assertTrue(HurtPause.held(ONE, stinger, 101));
        assertTrue(HurtPause.held(ONE, stinger, 139));
        assertFalse(HurtPause.held(ONE, stinger, 140));
        assertFalse(HurtPause.held(ONE, rifle, 101), "a rifle after a rocket is another matter");
        assertFalse(HurtPause.held(TWO, stinger, 101));
    }

    @Test
    void theSuitsRocketIsItsOwners() {
        assertFalse(HurtPause.shoulderHeld(ONE, 100));
        HurtPause.shoulderFired(ONE, 100);
        assertTrue(HurtPause.shoulderHeld(ONE, 100));
        assertTrue(HurtPause.shoulderHeld(ONE, 179));
        assertFalse(HurtPause.shoulderHeld(ONE, 180));
        assertFalse(HurtPause.shoulderHeld(TWO, 101));
        assertFalse(HurtPause.held(ONE, 40, 101), "a launcher in the hand is another matter");
        HurtPause.sweep(179);
        assertTrue(HurtPause.shoulderHeld(ONE, 179));
        HurtPause.sweep(180);
        assertFalse(HurtPause.shoulderHeld(ONE, 179));
    }

    @Test
    void aRifleHoldsNothing() {
        HurtPause.fired(ONE, delay("amat", "bmg50_ap"), 100);
        assertFalse(HurtPause.held(ONE, delay("panzerschreck", "rocket_he"), 101));
        HurtPause.fired(ONE, delay("amat", "bmg50_nuclear"), 100);
        assertTrue(HurtPause.held(ONE, delay("amat", "bmg50_nuclear"), 125));
        assertFalse(HurtPause.held(ONE, delay("amat", "bmg50_ap"), 125));
        HurtPause.sweep(130);
        assertTrue(HurtPause.held(ONE, 40, 130));
        // another world's clock
        HurtPause.sweep(5);
        assertFalse(HurtPause.held(ONE, 40, 130));
    }
}
