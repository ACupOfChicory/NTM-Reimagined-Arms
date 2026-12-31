package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// When a lingering fire is let go: by the client's own ticks, a third one without its own.
class FirePuddleGoneTest {
    @Test
    void goneAThirdTickWithoutItsOwn() {
        var p = new FirePuddle();
        for (long now = 1; now < 100; now++) {
            p.tick = now;
            assertFalse(p.gone(now), "in its tick");
            assertFalse(p.gone(now + 1), "drawn after it");
        }
        assertFalse(p.gone(p.tick + 2));
        assertTrue(p.gone(p.tick + 3));
    }

    @Test
    void itsTimeRunsWithTheSameTicks() {
        var p = new FirePuddle();
        p.born = 1 - 40;
        assertEquals(2F, p.tau(1), 0F);
        assertEquals(2.05F, p.tau(2), 1e-6F);
    }
}
