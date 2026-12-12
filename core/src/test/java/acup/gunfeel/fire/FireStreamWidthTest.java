package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// The stream's edge (FireStreamWidth.halfAxes) at the code's defaults, the owner's F10 numbers (12-04): diesel opening
// from the nozzle 1.25 times as fast, the gas from 2.5 blocks with a width of 0.05, napalm with 0.02, balefire X2223's
class FireStreamWidthTest {
    @Test
    void atTheNozzleTheirOwnWidthOnly() {
        // no way flown: no spread, no cone; the gas and napalm their own width (half of it, two deviations)
        assertArrayEquals(new double[] {0, 0}, FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 0), 1e-9);
        assertArrayEquals(new double[] {0.05, 0.05}, FireStreamWidth.halfAxes(FireStreamWidth.GAS, false, 0), 1e-6);
        assertArrayEquals(new double[] {0.02, 0.02}, FireStreamWidth.halfAxes(FireStreamWidth.NAPALM, false, 0), 1e-6);
        assertArrayEquals(new double[] {0, 0}, FireStreamWidth.halfAxes(FireStreamWidth.BALEFIRE, false, 0), 1e-9);
    }

    @Test
    void dieselOpensFromTheNozzle() {
        // 3 blocks out: X2223's would be the spread alone; the owner's has opened from 0, 1.25 times as fast
        double spread = 0.02 * 3 * 1.25, cone = 1.75 * 0.9 * 0.86 * Math.pow(3.0 / 20.0, 1.5) * 1.25;
        assertArrayEquals(new double[] {spread + 2 * cone, spread + cone}, FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 3), 1e-5);
    }

    @Test
    void tenBlocksOut() {
        double diesel = 1.75 * 0.9 * 0.86 * Math.pow(10.0 / 20.0, 1.5) * 1.25;
        assertArrayEquals(new double[] {0.25 + 2 * diesel, 0.25 + diesel}, FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 10), 1e-5);
        double gas = 2 * 0.5 * 0.86 * Math.pow(7.5 / 20.0, 1.5) + 0.025;
        assertArrayEquals(new double[] {0.5 + 2 * gas, 0.5 + 2 * gas}, FireStreamWidth.halfAxes(FireStreamWidth.GAS, false, 10), 1e-5);
        double napalm = 9 * 0.08 * 0.86 * (7.0 / 20.0);
        assertArrayEquals(new double[] {0.04 + 2 * (napalm + 0.01), 0.04 + 2 * (napalm / 2 + 0.01)},
                FireStreamWidth.halfAxes(FireStreamWidth.NAPALM, false, 10), 1e-5);
        double bale = 9 * 0.08 * 0.86 * (7.0 / 20.0);
        assertArrayEquals(new double[] {0.04 + 2 * bale, 0.04 + bale}, FireStreamWidth.halfAxes(FireStreamWidth.BALEFIRE, false, 10), 1e-5);
    }

    @Test
    void theShellsEdge() {
        // the owner's: diesel 0.17 not growing, cubes 0.57; the gas none; napalm 0.1 growing 0.02, cubes 0.4; balefire 0.4
        assertEquals(0.17 * 0.3 * 1.35 + 3 * 0.57 / 32, FireStreamWidth.shellEdge(FireStreamWidth.DIESEL, 0), 1e-6);
        assertEquals(0.17 * 1.35 + 3 * 0.57 / 32, FireStreamWidth.shellEdge(FireStreamWidth.DIESEL, 1), 1e-6);
        assertEquals(0.17 * 1.35 + 3 * 0.57 / 32, FireStreamWidth.shellEdge(FireStreamWidth.DIESEL, 10), 1e-6);
        assertEquals(0, FireStreamWidth.shellEdge(FireStreamWidth.GAS, 3), 0);
        assertEquals((0.1 + 0.02 * 2) * 1.35 + 3 * 0.4 / 32, FireStreamWidth.shellEdge(FireStreamWidth.NAPALM, 3), 1e-6);
        assertEquals((0.4 + 0.05 * 2) * 1.35 + 3.0 / 32, FireStreamWidth.shellEdge(FireStreamWidth.BALEFIRE, 3), 1e-6);
    }

    @Test
    void topazWidensTheCone() {
        double[] plain = FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, false, 10), topaz = FireStreamWidth.halfAxes(FireStreamWidth.DIESEL, true, 10);
        assertEquals(0.1, topaz[0] - plain[0], 1e-6);
        assertEquals(0.05, topaz[1] - plain[1], 1e-6);
    }
}
