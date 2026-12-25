package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.AmmoLockBaseTest.Gun;
import acup.gunfeel.AmmoLockBaseTest.Log;
import acup.gunfeel.AmmoLockBaseTest.Mag;
import acup.gunfeel.AmmoLockBaseTest.Round;
import acup.gunfeel.AmmoLockBaseTest.Stack;

/**
 * A gun keeps the menu's choice and its belt's round by NTM's number, and the numbers move when NTM adds rounds (1.1.0:
 * the grenades' come first). Such a number may name any round, a grenade's too: one the gun does not take is never
 * loaded, whatever the player carries.
 */
class StaleRoundTest {
    private final Log log = new Log();
    private final Round own = new Round(log, "own", 0, 1), grenade = new Round(log, "grenade", 1, 1);
    private final Stack ownItems = new Stack(log, "own items", 0, 64, null, false), grenades = new Stack(log, "grenades", 1, 64, null, false);

    @Test
    void aSavedChoiceTheGunDoesNotTakeIsPassedOver() {
        Mag mag = new Mag(log, 0, 10, 10, List.of(own));
        Gun gun = new Gun(log);
        gun.next = grenade;
        assertTrue(AmmoLockBase.reload(mag, gun, AmmoLockBaseTest.invOf(log, grenades, ownItems), 10, AmmoLockBaseTest.SHELF));
        assertSame(own, mag.type);
        assertEquals(10, mag.amount);
        assertEquals(64, grenades.count);
    }

    @Test
    void withNothingItTakesNothingIsLoaded() {
        Mag mag = new Mag(log, 0, 10, 10, List.of(own));
        Gun gun = new Gun(log);
        gun.next = grenade;
        assertTrue(AmmoLockBase.reload(mag, gun, AmmoLockBaseTest.invOf(log, grenades), 10, AmmoLockBaseTest.SHELF));
        assertNull(mag.type);
        assertEquals(0, mag.amount);
        assertEquals(64, grenades.count);
    }

    @Test
    void aLockedBeltFeedsOnlyWhatItTakes() {
        Gun gun = new Gun(log);
        gun.lock = true;
        gun.beltFed = grenade;
        assertEquals(List.of(own), AmmoLockBase.belt(List.of(own), gun, AmmoLockBaseTest.SHELF));
    }

    @Test
    void aNumberSentForARoundTheGunDoesNotTakeChangesNothing() {
        var p = (AmmoLockBase.Selection) Proxy.newProxyInstance(StaleRoundTest.class.getClassLoader(), new Class<?>[] {AmmoLockBase.Selection.class},
                (self, m, args) -> switch (m.getName()) {
                    case "mainHand", "gun", "primary" -> m.getName();
                    case "roundCount" -> 218;
                    case "configCount" -> 1;
                    case "idle" -> true;
                    case "round" -> grenade;
                    case "accepted" -> List.of(own);
                    case "count" -> 64;
                    default -> throw new AssertionError(m.getName());
                });
        AmmoLockBase.select("player", 3, p);
    }
}
