package acup.gunfeel.fire;

/**
 * The flamethrowers' stream's width across its way, by the blocks it has flown: what FireStreamDrops lays its drops off
 * the line by, and the edge of what is seen of it for whoever reckons with that (the server's damage: the stream's
 * axis is FireFlight.at from where NTM lets the bullets out, along the aim, with no bullet's spread). The F10 numbers
 * (FireStreamDrops.TUNE_*) are taken in as they are now in this game; the damage's edge (…OfCode) by the code's own.
 */
public final class FireStreamWidth {
    private FireStreamWidth() {
    }

    /**
     * A drop's even spread off the line {@code d} blocks out (each way, across its way and up): its fuel's spread
     * times the way flown (the F10's opening too opens it, from as much later or earlier as the cone).
     */
    public static float spread(int fuel, double d) {
        return spread(fuel, d, FireStreamDrops.TUNE_OPEN_FROM, FireStreamDrops.TUNE_OPEN);
    }

    private static float spread(int fuel, double d, double[] openFrom, double[] open) {
        double out = Math.max(0.0, d - Math.max(0.0, openFrom[fuel] - FireStreamDrops.CONE_FROM));
        return FireStreamDrops.SPREAD[fuel] * (float) (out * open[fuel]);
    }

    /**
     * The cone {@code d} blocks out: about the sideways standard deviation of the drops off the line (up: times
     * {@link #round}), past where it begins opening (F10: TUNE_OPEN_FROM, 3 blocks).
     */
    public static float cone(int fuel, boolean topaz, double d) {
        return cone(fuel, topaz, d, FireStreamDrops.TUNE_OPEN_FROM, FireStreamDrops.TUNE_OPEN);
    }

    private static float cone(int fuel, boolean topaz, double d, double[] openFrom, double[] open) {
        double out = Math.max(0.0, d / FireFlight.SHAPE_SPEED - openFrom[fuel] / FireFlight.SHAPE_SPEED);
        // its growth past its start (in the first stream's seconds): straight for the thick fuels, faster for the rest
        double grown = FireStreamDrops.STICK[fuel] ? out : Math.pow(out, 1.5);
        return FireStreamDrops.WIDER[fuel] * FireStreamDrops.CONE[fuel] * 0.86F * (float) (grown * open[fuel]) + (topaz ? 0.05F : 0F);
    }

    /** The stream's own width from the nozzle on, half of it (F10's, by default 0). */
    public static float width(int fuel) {
        return (float) (FireStreamDrops.TUNE_WIDTH[fuel] / 2);
    }

    /** The cone's height to its width: the gas's round, the others' half as high as wide. */
    public static float round(int fuel) {
        return FireStreamDrops.ROUND[fuel];
    }

    /**
     * The stream's edge {@code d} blocks out, its half axes across its way: {sideways, up}. The spread and two of the
     * cone's deviations (the drops' offset sums three even randoms: it never goes past three), and its own width.
     * Fuel: {@link FireStreamDrops#DIESEL}, GAS, NAPALM, BALEFIRE (FireStream's fuel of a bullet).
     */
    public static double[] halfAxes(int fuel, boolean topaz, double d) {
        return halfAxes(fuel, topaz, d, FireStreamDrops.TUNE_WIDTH, FireStreamDrops.TUNE_OPEN_FROM, FireStreamDrops.TUNE_OPEN);
    }

    /**
     * The same by the code's own numbers, whatever F10 or the tune file set (the coordinator 12-12: the look's
     * settings do not change the damage): the server's stream's edge.
     */
    public static double[] halfAxesOfCode(int fuel, boolean topaz, double d) {
        return halfAxes(fuel, topaz, d, FireStreamDrops.CODE_WIDTH, FireStreamDrops.CODE_OPEN_FROM, FireStreamDrops.CODE_OPEN);
    }

    private static double[] halfAxes(int fuel, boolean topaz, double d, double[] width, double[] openFrom, double[] open) {
        float spread = spread(fuel, d, openFrom, open), cone = cone(fuel, topaz, d, openFrom, open), w = (float) (width[fuel] / 2);
        return new double[] {spread + 2.0 * (cone + w), spread + 2.0 * (cone * round(fuel) + w)};
    }

    /**
     * The edge of the flame shell about the stream's line {@code d} blocks out (FireMuzzleLook.shell: out from near the
     * jet at the nozzle to its whole width a block out, wider on by its growth; its bulges going round it, ragged), and
     * the half of its biggest cube; 0 for a fuel with no shell (the gas).
     */
    public static double shellEdge(int fuel, double d) {
        return shellEdge(fuel, d, FireMuzzleLook.SHELL, FireMuzzleLook.SHELL_R, FireMuzzleLook.SHELL_GROW, FireMuzzleLook.RAGGED, FireMuzzleLook.CHAOS,
                FireMuzzleLook.SHELL_SIZE);
    }

    /** The same by the code's own numbers (the server's damage edge; F10 and the tune file only the look's). */
    public static double shellEdgeOfCode(int fuel, double d) {
        return shellEdge(fuel, d, FireMuzzleLook.CODE_SHELL, FireMuzzleLook.CODE_SHELL_R, FireMuzzleLook.CODE_SHELL_GROW, FireMuzzleLook.CODE_RAGGED,
                FireMuzzleLook.CODE_CHAOS, FireMuzzleLook.CODE_SHELL_SIZE);
    }

    private static double shellEdge(int fuel, double d, double[] shell, double[] shellR, double[] grow, double[] ragged, double[] chaosOf, double[] size) {
        if (shell[fuel] < 0.5) return 0;
        double r = shellR[fuel], wide = r + grow[fuel] * Math.max(0, d - 1);
        double r0 = wide - r * 0.7 * (1 - Math.min(1, Math.max(0, d)));
        double chaos = ragged[fuel] >= 0.5 ? chaosOf[fuel] : 0;
        // a lump of up to three cubes a side (ragged), each SHELL_SIZE sixteenths
        int lump = chaos > 0 ? 3 : 1;
        return r0 * (1 + 0.7 * chaos) + lump * size[fuel] * FireCubes.SIZE / 2;
    }

    /** The fuels' numbers: diesel, gas, napalm, balefire. */
    public static final int DIESEL = FireStreamDrops.DIESEL, GAS = FireStreamDrops.GAS, NAPALM = FireStreamDrops.NAPALM, BALEFIRE = FireStreamDrops.BALEFIRE;
}
