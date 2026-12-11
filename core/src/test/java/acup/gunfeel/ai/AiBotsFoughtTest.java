package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
