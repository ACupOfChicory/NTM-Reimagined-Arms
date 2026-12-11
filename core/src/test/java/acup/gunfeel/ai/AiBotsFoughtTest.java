package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

// A foe fallen in a building (AiBotsBase.foughtPlace) is a place searched for where it fell; one fallen in the open is
// none.
class AiBotsFoughtTest {
    @Test
    void aPlaceUnderARoofOnly() {
        AiEntryBaseTest.Grid g = AiEntryBaseTest.house().build();
        TargetMemory.Contact c = AiBotsBase.foughtPlace(g, 7, 7.5, 0, 6.25, 300);
        assertNotNull(c, "in the house");
        assertEquals(7, c.id);
        assertTrue(c.place);
        assertEquals(TargetMemory.State.SEARCH, c.state);
        assertEquals(7.5, c.x);
        assertEquals(7.5, c.lostX);
        assertEquals(0, c.lostY);
        assertEquals(6.25, c.lostZ);
        assertEquals(300, c.seenTick);
        assertEquals(300, c.lostTick);
        assertNull(AiBotsBase.foughtPlace(g, 7, 20.5, 0, 20.5, 300), "in the open");
        // its feet a little in the floor: the cell above them (y + 0.2)
        assertNotNull(AiBotsBase.foughtPlace(g, 7, 7.5, -0.1, 6.25, 300));
    }

    @Test
    void wantedWithTheEntryOrTheClearingAndCountedWhenThere() {
        try {
            assertTrue(AiBotsBase.foughtWanted(false), "the entry on");
            AiEntryBase.on = false;
            assertFalse(AiBotsBase.foughtWanted(false));
            assertTrue(AiBotsBase.foughtWanted(true), "the clearing on");
            AiBotsBase.foughtOn = false;
            assertFalse(AiBotsBase.foughtWanted(true));
        } finally {
            AiEntryBase.on = true;
            AiBotsBase.foughtOn = true;
        }
        var g = AiEntryBaseTest.house().build();
        int n = AiBotsBase.foughtPlaces;
        assertNull(AiBotsBase.fought(g, 7, 20.5, 0, 20.5, 300));
        assertEquals(n, AiBotsBase.foughtPlaces, "none in the open");
        assertNotNull(AiBotsBase.fought(g, 7, 7.5, 0, 6.25, 300));
        assertEquals(n + 1, AiBotsBase.foughtPlaces);
    }
}
