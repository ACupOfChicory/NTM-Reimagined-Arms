package acup.ntmarms.gl54.frag;

/**
 * How many of a burst's fragments a creature stops, without flying them: how many go its way by how far off it is and
 * which way it lies from the flight, times the part of it the burst sees past the blocks, and a throw of the dice about
 * that. Numbers only; a creature is its box (min x, y, z, max x, y, z at {@code o}).
 */
public final class FragSpread {
    /** the points of a body the burst looks for: two by two across at three heights */
    public static final int POINTS = 12;
    // directions tried in the cone ahead; what it leaves of a body smaller than that between them is nothing to speak of
    private static final int TRIES = 256;
    private static final long AHEAD = 0x5EED_A4EA_D000_0001L;
    /** fewer than this to come are none: not worth looking for it behind blocks */
    static final double FEWEST = 0.05;

    /** can a fragment get from the burst to the point */
    public interface Sight {
        boolean open(double x, double y, double z);
    }

    private FragSpread() {
    }

    /** Point {@code i} of the box, of {@link #POINTS}. */
    public static void point(double[] box, int o, int i, double[] out) {
        out[0] = box[o] + (box[o + 3] - box[o]) * ((i & 1) == 0 ? 0.25 : 0.75);
        out[1] = box[o + 1] + (box[o + 4] - box[o + 1]) * ((i >> 2) * 2 + 1) / 6.0;
        out[2] = box[o + 2] + (box[o + 5] - box[o + 2]) * ((i & 2) == 0 ? 0.25 : 0.75);
    }

    /**
     * The fragments to be expected in the box from a burst at (px, py, pz) flying along the unit (dx, dy, dz), nothing
     * between them but what {@code sight} tells of.
     */
    public static double expected(FragSpec spec, double px, double py, double pz, double dx, double dy, double dz, double[] box, int o, Sight sight) {
        double[] at = new double[3];
        // every way alike: the part of the sphere the body takes, each of its points its share of it
        double even = 0;
        double sx = box[o + 3] - box[o], sy = box[o + 4] - box[o + 1], sz = box[o + 5] - box[o + 2];
        for (int i = 0; i < POINTS; i++) {
            point(box, o, i, at);
            double x = at[0] - px, y = at[1] - py, z = at[2] - pz, far2 = x * x + y * y + z * z;
            if (far2 > spec.range() * spec.range()) continue;
            double far = Math.max(Math.sqrt(far2), 1e-6);
            double side = (Math.abs(x) * sy * sz + Math.abs(y) * sx * sz + Math.abs(z) * sx * sy) / far;
            // never more than the half of the sphere, however near
            even += side / (far2 + side / (2 * Math.PI)) / POINTS;
        }
        double hits = spec.even() * even / (4 * Math.PI);
        if (spec.ahead() > 0) {
            double least = Math.cos(Math.toRadians(spec.aheadDegrees() / 2));
            int met = 0;
            for (int i = 0; i < TRIES; i++) {
                FragPattern.turned(AHEAD, i, i, TRIES, least, 2, dx, dy, dz, at);
                if (FragBursts.crosses(px, py, pz, at[0], at[1], at[2], box, o, spec.range())) met++;
            }
            hits += spec.ahead() * (double) met / TRIES;
        }
        if (hits < FEWEST) return 0;
        int seen = 0;
        for (int i = 0; i < POINTS; i++) {
            point(box, o, i, at);
            if (sight.open(at[0], at[1], at[2])) seen++;
        }
        return hits * seen / POINTS;
    }

    /** A throw about {@code expected} (Poisson's, as so many fragments each on its own way fall), for creature {@code i} of the seed's burst. */
    public static int thrown(double expected, long seed, int i) {
        if (!(expected > 0)) return 0;
        if (expected > 30) {
            // many: the bell about it
            double u = 1 - FragPattern.unit(seed, i, 2), v = FragPattern.unit(seed, i, 3);
            return (int) Math.max(0, Math.round(expected + Math.sqrt(expected) * Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * v)));
        }
        double u = FragPattern.unit(seed, i, 2), p = Math.exp(-expected), sum = p;
        int k = 0;
        while (u >= sum && k < 200) sum += p *= expected / ++k;
        return k;
    }
}
