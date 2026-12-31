package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

// A lump on a body keeps whose fuel it is (its flamer's pair and who lit it), and a hit that makes it new makes it its own
class StickyLumpsOwnerTest {
    private static StickyLumps.Lump lump(double y, String pair, int shooter) {
        var l = StickyLumps.local(0.5, y, 0, 0, 0, 0, 0, 0.6F, 1.8F);
        l.pair = pair;
        l.shooter = shooter;
        return l;
    }

    @Test
    void aLumpIsItsLastHitters() {
        List<StickyLumps.Lump> on = new ArrayList<>();
        assertTrue(StickyLumps.stick(on, lump(1.0, "flamer.flame_napalm", 3), StickyLumps.NAPALM, 0.6F, 1.8F, 5));
        assertTrue(StickyLumps.stick(on, lump(0.2, "flamer_topaz.flame_napalm", 4), StickyLumps.NAPALM, 0.6F, 1.8F, 5));
        assertFalse(StickyLumps.stick(on, lump(1.1, "flamer_topaz.flame_napalm", 4), StickyLumps.NAPALM, 0.6F, 1.8F, 5));
        assertEquals(2, on.size());
        for (var l : on) {
            assertEquals("flamer_topaz.flame_napalm", l.pair);
            assertEquals(4, l.shooter);
        }
        StickyLumps.burn(on, false);
        // fuel of no flamer's: nobody's, NTM's burning
        assertFalse(StickyLumps.stick(on, lump(1.0, null, -1), StickyLumps.NAPALM, 0.6F, 1.8F, 5));
        var newest = StickyLumps.newest(on);
        assertNull(newest.pair);
        assertEquals(-1, newest.shooter);
    }
}
