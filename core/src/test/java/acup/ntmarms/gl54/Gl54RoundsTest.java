package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Gl54RoundsTest {
    // no two of them in one place: a grenade is 0.22 thick
    @Test
    void theyLieSideBySide() {
        for (int i = 0; i < Gl54Hud.CAPACITY; i++) for (int j = 0; j < i; j++)
            assertTrue(Math.hypot(Gl54Rounds.x(i) - Gl54Rounds.x(j), Gl54Rounds.y(i) - Gl54Rounds.y(j)) > 0.22, i + " and " + j);
    }

    // the case's bottom and the nose are as far from the middle, and the two parts meet
    @Test
    void theTwoPartsMakeOneGrenade() {
        for (float half : new float[] {0.937F, 1F, 1.124F}) {
            float bottom = Gl54Rounds.caseZ(half) - 0.525F * Gl54Rounds.CASE_SIZE, nose = Gl54Rounds.shellZ(half) + half * Gl54Rounds.SHELL_SIZE;
            assertEquals(-1.921F, (bottom + nose) / 2, 1e-4);
            assertEquals(Gl54Rounds.length(half), nose - bottom, 1e-4);
            float mouth = Gl54Rounds.caseZ(half) + 0.525F * Gl54Rounds.CASE_SIZE, tail = Gl54Rounds.shellZ(half) - half * Gl54Rounds.SHELL_SIZE;
            assertEquals(0.25F * Gl54Rounds.SHELL_SIZE, mouth - tail, 1e-4);
        }
    }

    @Test
    void aReloadFillsItAsFarAsThereAre() {
        assertEquals(12, Gl54Rounds.filled(0, 40));
        assertEquals(7, Gl54Rounds.filled(3, 4));
        assertEquals(12, Gl54Rounds.filled(5, Integer.MAX_VALUE));
        assertEquals(12, Gl54Rounds.filled(5, acup.ntmarms.host.NtmGunHud.INFINITE_ROUNDS), "the universal bag");
        assertEquals(5, Gl54Rounds.filled(5, 0));
    }
}
