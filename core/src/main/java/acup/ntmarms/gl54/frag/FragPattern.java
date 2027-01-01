package acup.ntmarms.gl54.frag;

// The directions of the fragments of one burst that fly for real, made from a seed alone: the server casts them and the
// client draws them, and both get the same ones. Of n of them the first go every way alike, the rest inside the cone
// ahead, as many of each as the burst has (FragSpec). Each group is spread evenly by solid angle (the cosine to the
// flight is taken in equal strata with a jitter; the turn round the flight goes by the golden angle from a start the seed
// gives), so that they cover the sphere instead of clumping. Nothing is allocated: the answer goes into a caller's array.
public final class FragPattern {
    private static final double GOLDEN = 0.6180339887498949;

    private FragPattern() {
    }

    // SplitMix64's finalizer: a well mixed number from a counter
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // a number in [0, 1) for this seed, ray and purpose
    static double unit(long seed, int ray, int salt) {
        long z = mix(seed + 0x9E3779B97F4A7C15L * (ray * 4L + salt + 1));
        return (z >>> 11) * 0x1.0p-53;
    }

    /** how many of {@code n} rays go every way alike; the rest go ahead */
    static int even(FragSpec spec, int n) {
        return (int) Math.round(n * (double) spec.even() / spec.fragments());
    }

    // ray `i` of `n` of the burst as a unit vector into out[0..2], for the flight direction (fx, fy, fz) (any length but zero)
    public static void direction(FragSpec spec, long seed, int i, int n, double fx, double fy, double fz, double[] out) {
        int even = even(spec, n);
        if (i < even) turned(seed, i, i, even, -1, 1, fx, fy, fz, out);
        else turned(seed, i, i - even, n - even, Math.cos(Math.toRadians(spec.aheadDegrees() / 2)), 2, fx, fy, fz, out);
    }

    // direction k of n spread evenly over the directions whose cosine to the flight is `least` or more
    static void turned(long seed, int ray, int k, int n, double least, int group, double fx, double fy, double fz, double[] out) {
        double len = Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= len;
        fy /= len;
        fz /= len;
        // e1 = normalize(h x f), e2 = f x e1: two axes across the flight
        double hx = 0, hy = 1, hz = 0;
        if (Math.abs(fy) > 0.99) {
            hx = 1;
            hy = 0;
        }
        double e1x = hy * fz - hz * fy, e1y = hz * fx - hx * fz, e1z = hx * fy - hy * fx;
        double l1 = Math.sqrt(e1x * e1x + e1y * e1y + e1z * e1z);
        e1x /= l1;
        e1y /= l1;
        e1z /= l1;
        double e2x = fy * e1z - fz * e1y, e2y = fz * e1x - fx * e1z, e2z = fx * e1y - fy * e1x;
        // along: the part of the ray along the flight; across: the rest
        double along = 1 - (k + unit(seed, ray, 0)) / n * (1 - least), across = Math.sqrt(Math.max(0, 1 - along * along));
        // the turn round the flight: the golden angle from a start the seed gives for the group
        double turn = 2 * Math.PI * ((k * GOLDEN + unit(seed, -group, 1)) % 1.0);
        double c = across * Math.cos(turn), s = across * Math.sin(turn);
        out[0] = fx * along + e1x * c + e2x * s;
        out[1] = fy * along + e1y * c + e2y * s;
        out[2] = fz * along + e1z * c + e2z * s;
    }
}
