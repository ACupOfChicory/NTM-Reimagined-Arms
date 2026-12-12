package acup.gunfeel.gas.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasRules;

class GasHudTest {
    @Test
    void aMarkForEachGasThatWorks() {
        assertTrue(GasHud.marks(0F, 0F, 0F).isEmpty());
        var marks = GasHud.marks(GasRules.CHLORINE_COUGH_DOSE, GasRules.MUSTARD_L3 * 2F, 0.05F);
        assertEquals(3, marks.size());
        assertEquals("CL", marks.get(0).label());
        assertEquals(1F, marks.get(1).fill());
        assertEquals("K 5%", marks.get(2).label());
    }

    @Test
    void theAimKeyIsAsItIsWithoutACough() {
        assertFalse(GasClient.aimKey(false));
        assertTrue(GasClient.aimKey(true));
        assertFalse(GasClient.aimKey(false));
    }
}
