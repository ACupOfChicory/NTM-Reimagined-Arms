package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Gl54SelectorTest {
    static final long MS = 1_000_000L;

    @Test
    void itGoesOverInTheHandAndStays() {
        Gl54Selector s = new Gl54Selector();
        long t = 5_000 * MS;
        assertEquals(0F, s.turned(true, t));
        float before = 0F;
        for (int ms = 10; ms < 90; ms += 10) {
            float a = s.turned(false, t + ms * MS);
            assertTrue(a > before && a < Gl54Selector.OFF, ms + " ms: " + a);
            before = a;
        }
        assertEquals(Gl54Selector.OFF, s.turned(false, t + 100 * MS));
        assertEquals(Gl54Selector.OFF, s.turned(false, t + 110 * MS));
        assertTrue(s.turned(true, t + 120 * MS) < Gl54Selector.OFF);
        assertEquals(0F, s.turned(true, t + 210 * MS));
    }

    @Test
    void aGunTakenIntoTheHandHasItInPlace() {
        Gl54Selector s = new Gl54Selector();
        s.turned(true, 1_000 * MS);
        assertEquals(Gl54Selector.OFF, s.turned(false, 2_000 * MS));
    }
}
