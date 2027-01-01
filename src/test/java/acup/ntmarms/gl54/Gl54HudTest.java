package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// The numbers of the GL-54's HUD (Gl54Hud): the number and its colour, the reserve.
class Gl54HudTest {
    @Test
    void numberIsTheGrenadesInTheGunInTheirColour() {
        Gl54Hud.Model m = Gl54Hud.model(8, "airburst", 21, false);
        assertEquals("008", m.big());
        assertEquals("0021", m.small());
        assertEquals(GrenadeKind.AIRBURST.argb(), m.color());
        assertFalse(m.dim());
        assertEquals("\u221E", Gl54Hud.model(8, "he", acup.ntmarms.host.NtmGunHud.INFINITE_ROUNDS, false).small(), "the universal bag");
    }

    @Test
    void neverRed() {
        for (int n = 1; n <= 3; n++) assertEquals(GrenadeKind.HE.argb(), Gl54Hud.model(n, "he", 5, false).color(), "count " + n);
        assertEquals(0xFFFFFFFF, Gl54Hud.model(0, "he", 5, false).color(), "nothing to fire: white");
    }

    @Test
    void theNumberIsFaintInAReload() {
        assertTrue(Gl54Hud.model(8, "he", 0, true).dim());
        assertEquals("0000", Gl54Hud.model(8, "he", 0, true).small());
    }
}
