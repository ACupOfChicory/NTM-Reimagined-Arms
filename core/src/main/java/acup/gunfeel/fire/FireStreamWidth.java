package acup.gunfeel.fire;

/**
 * The flamethrowers' stream's width across its way, by the blocks it has flown: what FireStreamDrops lays its drops off
 * the line by, and the edge of what is seen of it for whoever reckons with that (the server's damage: the stream's
 * axis is FireFlight.at from where NTM lets the bullets out, along the aim, with no bullet's spread). The F10 numbers
 * (FireStreamDrops.TUNE_*) are taken in as they are now in this game.
 */
public final class FireStreamWidth {
    private FireStreamWidth() {
    }

    /**
     * A drop's even spread off the line {@code d} blocks out (each way, across its way and up): its fuel's spread
     * times the way flown (the F10's opening too opens it, from as much later or earlier as the cone).
     */
    public static float spread(int fuel, double d) {
        double out = Math.max(0.0, d - Math.max(0.0, FireStreamDrops.TUNE_OPEN_FROM[fuel] - FireStreamDrops.CONE_FROM));
        return FireStreamDrops.SPREAD[fuel] * (float) (out * FireStreamDrops.TUNE_OPEN[fuel]);
    }

    /**
     * The cone {@code d} blocks out: about the sideways standard deviation of the drops off the line (up: times
     * {@link #round}), past where it begins opening (F10: TUNE_OPEN_FROM, 3 blocks).
     */
    public static float cone(int fuel, boolean topaz, double d) {
        double out = Math.max(0.0, d / FireFlight.SHAPE_SPEED - FireStreamDrops.TUNE_OPEN_FROM[fuel] / FireFlight.SHAPE_SPEED);
        // its growth past its start (in the first stream's seconds): straight for the thick fuels, faster for the rest
        double grown = FireStreamDrops.STICK[fuel] ? out : Math.pow(out, 1.5);
        return FireStreamDrops.WIDER[fuel] * FireStreamDrops.CONE[fuel] * 0.86F * (float) (grown * FireStreamDrops.TUNE_OPEN[fuel]) + (topaz ? 0.05F : 0F);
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
        float spread = spread(fuel, d), cone = cone(fuel, topaz, d), width = width(fuel);
        return new double[] {spread + 2.0 * (cone + width), spread + 2.0 * (cone * round(fuel) + width)};
    }

    /**
     * The edge of the flame shell about the stream's line {@code d} blocks out (FireMuzzleLook.shell: out from near the
     * jet at the nozzle to its whole width a block out, wider on by its growth; its bulges going round it, ragged), and
     * the half of its biggest cube; 0 for a fuel with no shell (the gas).
     */
    public static double shellEdge(int fuel, double d) {
        if (FireMuzzleLook.SHELL[fuel] < 0.5) return 0;
        double r = FireMuzzleLook.SHELL_R[fuel], wide = r + FireMuzzleLook.SHELL_GROW[fuel] * Math.max(0, d - 1);
        double r0 = wide - r * 0.7 * (1 - Math.min(1, Math.max(0, d)));
        double chaos = FireMuzzleLook.RAGGED[fuel] >= 0.5 ? FireMuzzleLook.CHAOS[fuel] : 0;
        // a lump of up to three cubes a side (ragged), each SHELL_SIZE sixteenths
        int lump = chaos > 0 ? 3 : 1;
        return r0 * (1 + 0.7 * chaos) + lump * FireMuzzleLook.SHELL_SIZE[fuel] * FireCubes.SIZE / 2;
    }

    /** The fuels' numbers: diesel, gas, napalm, balefire. */
    public static final int DIESEL = FireStreamDrops.DIESEL, GAS = FireStreamDrops.GAS, NAPALM = FireStreamDrops.NAPALM, BALEFIRE = FireStreamDrops.BALEFIRE;
}
