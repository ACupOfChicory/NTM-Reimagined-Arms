package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.AmmoKeyClock;

/** The GL-54's crosshair is away as long as its ammo menu is open, and back by every way the menu closes. */
class Gl54CrosshairTest {
    private enum Hand { GL54, OTHER_GUN, NOTHING }

    private final AmmoKeyClock clock = new AmmoKeyClock();
    private Hand hand = Hand.GL54, openedWith;
    private boolean screen;
    private long now;

    private final AmmoKeyClock.Menu menu = new AmmoKeyClock.Menu() {
        @Override public boolean isOpen() { return openedWith != null; }
        @Override public boolean sameGun() { return hand == openedWith; }
        @Override public boolean screenOpen() { return screen; }
    };

    // a client tick, as AmmoLockKey's
    private void tick(boolean key) {
        boolean down = key && !screen, gun = hand != Hand.NOTHING;
        now += 50;
        if (clock.close(gun, menu) == AmmoKeyClock.CLOSE) openedWith = null;
        if (clock.press(down, gun, now) == AmmoKeyClock.OPEN) openedWith = hand;
        if (clock.release(down, gun, menu) == AmmoKeyClock.CLOSE) openedWith = null;
        clock.finish(down);
    }

    private boolean hidden() {
        return Gl54Hud.hidesCrosshair(menu.isOpen(), hand == Hand.GL54);
    }

    private void hold() {
        for (int i = 0; i < 10; i++) tick(true);
    }

    @BeforeEach
    void open() {
        assertFalse(hidden(), "before the key");
        tick(true);
        assertFalse(hidden(), "a tap opens no menu");
        hold();
        assertTrue(menu.isOpen());
        assertTrue(hidden());
    }

    @Test
    void backAsTheKeyIsLetGo() {
        tick(false);
        assertFalse(hidden());
    }

    @Test
    void backAsAnAmmoIsTaken() {
        // the click closes the menu itself, the key still down
        openedWith = null;
        assertFalse(hidden());
        hold();
        assertFalse(hidden());
    }

    @Test
    void backAsAScreenOpens() {
        screen = true;
        tick(true);
        assertFalse(hidden());
        screen = false;
        tick(false);
        assertFalse(hidden());
    }

    @Test
    void backAsThePlayerDies() {
        hand = Hand.NOTHING;
        tick(true);
        assertFalse(menu.isOpen());
        hand = Hand.GL54;
        assertFalse(hidden(), "the gun in the hand again after it");
    }

    @Test
    void anotherGunHasItsCrosshairBeforeTheMenuIsShut() {
        hand = Hand.OTHER_GUN;
        assertTrue(menu.isOpen());
        assertFalse(hidden());
        tick(true);
        assertFalse(menu.isOpen());
    }

    @Test
    void theOtherGunsKeepTheirsInTheirMenu() {
        tick(false);
        hand = Hand.OTHER_GUN;
        tick(true);
        hold();
        assertEquals(Hand.OTHER_GUN, openedWith);
        assertFalse(hidden());
    }
}
