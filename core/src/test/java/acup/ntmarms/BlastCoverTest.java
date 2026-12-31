package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** What the cover of a body taken whole leaves of a blast, beside what NTM's own damage says of it. */
class BlastCoverTest {
    private static final BlastPartsBase.Damage WEAPON = (scaled, seen, push) -> seen < 0.125 ? 0F : (float) (20 * (1 - scaled));
    // NTM's own blast: the share seen is in the push, and the push in the damage
    private static final BlastPartsBase.Damage PLAIN = (scaled, seen, push) -> (float) ((int) ((push * push + push) / 2 * 8 * 10 + 1));

    private static double left(BlastPartsBase.Damage calc, double seen) {
        return BlastPartsBase.uncovered(calc.of(0.3, seen, 0.7 * seen), seen, 0.3, calc, k -> k);
    }

    @Test
    void aWeaponsBlastDoesNotSayHowMuchItSees() {
        assertEquals(1, left(WEAPON, 1));
        assertEquals(0.5, left(WEAPON, 0.5), 1e-6);
        assertEquals(0.2, left(WEAPON, 0.2), 1e-6);
        assertEquals(1, left(WEAPON, 0.1), "nothing is left to take from");
    }

    @Test
    void aPlainOneHasItInItsDamage() {
        for (double seen = 0.2; seen < 1; seen += 0.1) assertEquals(1, left(PLAIN, seen), 1e-9, "" + seen);
    }

    @Test
    void noNumberIsNoCover() {
        assertEquals(1, BlastPartsBase.uncovered(5F, Double.NaN, 0.3, WEAPON, k -> k));
        assertEquals(1, BlastPartsBase.uncovered(Float.NaN, 0.5, 0.3, WEAPON, k -> k));
    }
}
