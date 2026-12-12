package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// The stream's edge (FireStreamWidth.halfAxes) at the F10's defaults: the spread and two of the cone's deviations
class FireStreamWidthTest {
    @Test
    void nothingButSpreadBeforeTheCone() {
        // 3 blocks out the cone has not begun: the edge is the spread alone, the same both ways
        assertArrayEquals(new double[] {0.02F * 3F, 0.02F * 3F}, FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 3), 1e-6);
        assertArrayEquals(new double[] {0, 0}, FireStreamWidth.halfAxes(FireStreamWidth.GAS, false, 0), 1e-9);
    }

    @Test
    void tenBlocksOut() {
        double out = 7.0 / 20.0, fast = Math.pow(out, 1.5);
        double diesel = 1.75 * 0.9 * 0.86 * fast, gas = 2 * 0.5 * 0.86 * fast, napalm = 9 * 0.08 * 0.86 * out;
        assertArrayEquals(new double[] {0.2 + 2 * diesel, 0.2 + diesel}, FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 10), 1e-5);
        assertArrayEquals(new double[] {0.5 + 2 * gas, 0.5 + 2 * gas}, FireStreamWidth.halfAxes(FireStreamWidth.GAS, false, 10), 1e-5);
        assertArrayEquals(new double[] {0.04 + 2 * napalm, 0.04 + napalm}, FireStreamWidth.halfAxes(FireStreamWidth.NAPALM, false, 10), 1e-5);
    }

    @Test
    void topazWidensTheCone() {
        double[] plain = FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 10), topaz = FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, true, 10);
        assertEquals(0.1, topaz[0] - plain[0], 1e-6);
        assertEquals(0.05, topaz[1] - plain[1], 1e-6);
    }
}
