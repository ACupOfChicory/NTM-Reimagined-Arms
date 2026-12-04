package acup.gunfeel.fire;

/** The fire's cheap random (xorshift64*): each user its own, on its own thread. */
final class FireRng {
    private long s;

    FireRng(long seed) {
        s = seed == 0 ? 1 : seed;
    }

    long nextLong() {
        s ^= s >>> 12;
        s ^= s << 25;
        s ^= s >>> 27;
        return s * 0x2545F4914F6CDD1DL;
    }

    /** 0..1 */
    float next() {
        return (nextLong() >>> 40) * 0x1.0p-24F;
    }

    float range(float a, float b) {
        return a + next() * (b - a);
    }

    int nextInt(int n) {
        return (int) ((nextLong() >>> 33) % n);
    }
}
