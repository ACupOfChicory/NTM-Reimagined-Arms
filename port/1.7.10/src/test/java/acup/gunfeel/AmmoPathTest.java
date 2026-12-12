package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 1.7.10's rounds under 26.2's names, as the rules of the explosive ones read them (NTM itself is not in the tests). */
class AmmoPathTest {
    @Test
    void theRoundsThatBlowUp() {
        String he = AmmoPath.named("ammo_standard", "G40_HE"), rocket = AmmoPath.named("ammo_standard", "ROCKET_HEAT");
        assertEquals("ammo_standard_g40_he", he);
        assertTrue(ExplosiveRule.heavyPath(he));
        assertFalse(ExplosiveRule.rocketPath(he));
        assertTrue(ExplosiveRule.rocketPath(rocket));
        assertFalse(ExplosiveRule.heavyPath(AmmoPath.named("ammo_standard", "G26_FLARE")));
        assertFalse(ExplosiveRule.heavyPath(AmmoPath.named("ammo_standard", null)));
    }

    @Test
    void theJeremysShells() {
        assertTrue(ExplosiveRule.shellPath(AmmoPath.named("ammo_shell", null)));
        assertTrue(ExplosiveRule.shellPath(AmmoPath.named("ammo_shell", "APFSDS_T")));
        assertFalse(ExplosiveRule.shellPath("ammo_standard"));
    }
}
