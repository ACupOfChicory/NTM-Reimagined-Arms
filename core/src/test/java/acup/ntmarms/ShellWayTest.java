package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShellWayTest {
    // as ShellsInHand of 26.2 had it: null, the shell is not moved
    private static Double old(double z) {
        if (!(z < -2.1)) return null;
        double left = Math.min(1, (-2.1 - z) / (-2.1 - -3));
        left *= left * (3 - 2 * left);
        return left;
    }

    @Test
    void theShellGoesAsItDid() {
        for (int i = -5000; i <= 1000; i++) {
            Double was = old(i / 1000.0);
            assertEquals(was == null ? 0 : was, ShellWay.left(i / 1000.0), 0, "at " + i / 1000.0);
        }
        assertEquals(0, ShellWay.left(Double.NaN));
        assertEquals(1, ShellWay.left(-3));
        assertEquals(0, ShellWay.left(-2.1));
    }
}
