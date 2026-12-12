package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** NTM 1.7.10's versions by their build. */
class CompatRangeTest {
    @Test
    void theBuildIsTheVersion() {
        assertEquals("5894", CompatRange.build("1.0.27 BETA (5894)"));
        assertEquals("5894", CompatRange.build("1.0.27_X5894"));
        assertNull(CompatRange.build("1.0.27"));
        assertNull(CompatRange.build(""));
    }

    @Test
    void theTestedRange() {
        assertTrue(CompatRange.inRange("1.0.27 BETA (5894)", CompatRange.TESTED));
        assertFalse(CompatRange.inRange("1.0.27 BETA (5863)", CompatRange.TESTED));
        assertFalse(CompatRange.inRange("1.0.27 BETA (5895)", CompatRange.TESTED));
        assertTrue(CompatRange.inRange("1.0.27 BETA (5863)", "[5808,5894]"));
        assertFalse(CompatRange.inRange("1.0.27 BETA (10000)", "[5808,5894]"));
        // nothing is said for what does not parse
        assertTrue(CompatRange.inRange("a version", CompatRange.TESTED));
        assertTrue(CompatRange.inRange("1.0.27 BETA (5863)", ""));
        assertTrue(CompatRange.inRange("1.0.27 BETA (5863)", "[5894"));
    }

    @Test
    void theNewestOfTheRange() {
        assertEquals("5894", CompatRange.lastSupported("[5894]"));
        assertEquals("5894", CompatRange.lastSupported("[5808,5894]"));
        assertEquals("5808", CompatRange.lastSupported("[5808,)"));
    }
}
