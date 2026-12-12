package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** NTM's gun keys round the open ammo menu. */
class RadialKeysTest {
    @Test
    void heldThroughTheMenuStaysUpUntilPressedAgain() {
        RadialKeys k = new RadialKeys();
        assertTrue(k.pressed(RadialKeys.SECONDARY, true, false));
        assertFalse(k.pressed(RadialKeys.SECONDARY, true, true), "the menu opened");
        assertFalse(k.pressed(RadialKeys.SECONDARY, true, false), "closed, still held");
        assertFalse(k.pressed(RadialKeys.SECONDARY, false, false));
        assertTrue(k.pressed(RadialKeys.SECONDARY, true, false));
    }

    @Test
    void theClickThatTookTheAmmoDoesNotShoot() {
        RadialKeys k = new RadialKeys();
        k.mute(RadialKeys.PRIMARY);
        assertFalse(k.pressed(RadialKeys.PRIMARY, true, false));
        assertTrue(k.pressed(RadialKeys.RELOAD, true, false), "the others are as they are");
        k.pressed(RadialKeys.PRIMARY, false, false);
        assertTrue(k.pressed(RadialKeys.PRIMARY, true, false));
    }
}
