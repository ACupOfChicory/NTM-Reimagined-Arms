package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A shot goes by the round it was made of, whatever the gun's first barrel has loaded. */
class ShotNameTest {
    // the pair of Lever Actions: black powder in the right one, a round the older table has not in the left
    private static String fired(String round) {
        var reads = new BalanceFinalStep2Test.Reads();
        reads.gun = "maresleg_akimbo";
        reads.ammo = round;
        reads.loaded = "g12_bp";
        Object projectile = new Object();
        BalanceFinalBase.fired0(projectile, reads.shooter, BalanceFinalStep2Test.GUN, BalanceFinalStep2Test.AMMO, reads);
        return BalanceFinalBase.pairOf(projectile);
    }

    @Test
    void theOtherBarrelsRoundIsNotTakenForIt() {
        try {
            HurtDoorBase.open(() -> true);
            assertTrue(HurtDoorBase.on());
            for (String round : new String[] {"g12_rubber_slug", "g12_shock", "g12_anthrax", "g12_slug"}) assertEquals("maresleg_akimbo." + round, fired(round));
        } finally {
            HurtDoorBase.open(null);
        }
        // the older balance has no numbers for such a round: the loaded one's, as before
        assertFalse(HurtDoorBase.on());
        assertEquals("maresleg_akimbo.g12_bp", fired("g12_rubber_slug"));
    }
}
