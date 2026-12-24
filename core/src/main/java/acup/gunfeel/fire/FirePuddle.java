package acup.gunfeel.fire;

/**
 * A lingering fire of NTM's as the client draws it (VoxelFire's): where it is, its square, whether it is at a wall and
 * that wall's face, its cells on the ground (FireFuel's) and the fuel it laid in each, how far it has burnt up. It
 * burns up from its middle over {@link #SPREAD} (faster for each of the stream's bullets that hits in it), its cells
 * held at that while NTM's fire burns there. Where its cells are laid (the ground, the wall, the sky over them) is the
 * version's.
 */
class FirePuddle {
    /** Seconds a lingering fire takes to burn up from where it was laid to its full size, hit once. */
    static final float SPREAD = 0.7F;
    /** Seconds sooner it is full for each bullet of the stream that hits in it. */
    static final float SPREAD_HIT = 0.04F;

    // where it is drawn (on the face of what it is at), NTM's entity's place when laid
    double x, y, z, top, ex, ez;
    float w, h;
    // a lingering fire at a wall (NTM's puts it where the bullet hit, half in the block): it burns on the wall's face,
    // its fuel run down (sticky: napalm, balefire) to its foot; the way out of the wall, the foot's height
    boolean wall, sticky;
    float nx, nz;
    double foot;
    float carry;
    int ramp = -1;
    // when it last ticked and when its cells were last laid (the client's own ticks, as all its times: the server sets
    // the world's)
    long tick, laid;
    // a wall's face (faceMask): its columns' eighths of a block with the wall behind them (bit r: r eighths down from
    // maskTop), how far down each goes unbroken from where it hit (NaN: no wall there), whether to the foot
    long[] mask;
    double[] bottom;
    boolean[] footOk;
    int cols;
    double maskTop;
    // its own client tick's sweep (unseen); first seen already burning: its cubes put as they would be by now (from
    // cell warmed on), its wall's too
    int swept = -1;
    boolean warm, wallWarm, wallSeen = true;
    // something solid touched its square once (FireBlockWatch.touches); put out (it no longer does: the server's
    // FireSupport puts NTM's out the same tick), its cells and cubes gone then
    boolean held, putOut;
    // a block under it was broken (it still stands on the rest): its fire laid no lower than it is, not down into
    // the hole (NTM's fire burns where it is)
    boolean broken;
    int warmed;
    // its cells: key, column (eighths of a block) and ground, how far out from its middle (0 there, 1 at its edge);
    // those from ground on are at a wall's foot
    long[] keys = new long[0];
    int[] kx = new int[0], kz = new int[0];
    double[] ky = new double[0];
    float[] out = new float[0];
    // the fuel it laid in each (FireFuel.hold: fires over one cell add up)
    float[] fuel = new float[0];
    int n, ground;
    double strength;
    // when it was first seen, the stream's bullets that hit in it since (it burns up the faster)
    long born;
    int hits;

    /**
     * How far burnt up a cell of a lingering fire is (0..1 of its laid fuel), {@code out} of the way from its middle to
     * its edge, {@code tau} seconds into it (the owner 11-19: the fire grows over half a second or so where the stream
     * hits, not all there at once): the burning reaches out from the middle, and burns harder, over SPREAD.
     */
    static float spread(float out, float tau) {
        float r = smooth(tau / SPREAD), reach = 0.2F + 0.9F * r;
        float c = Math.max(0F, Math.min(1F, (reach - out) / 0.25F));
        return c * (0.3F + 0.7F * r);
    }

    static float smooth(float x) {
        x = Math.max(0F, Math.min(1F, x));
        return x * x * (3F - 2F * x);
    }

    /** Whether NTM's fire is gone at tick {@code now}: more than two since its last. */
    boolean gone(long now) {
        return now - tick > 2;
    }

    /** Its time into it at tick {@code now}, seconds (its hits bring it on). */
    float tau(long now) {
        return (now - born) / 20F + SPREAD_HIT * hits;
    }

    /** NTM's lingering fire's type to a ramp, or -1 (oxy: NTM shows nothing for it). */
    static int ramp(int type) {
        return type == 3 ? -1 : type == 1 ? FireCubes.BALEFIRE : type == 4 ? FireCubes.BLACK : FireCubes.FIRE;
    }

    /** Fuel a lingering fire lays when it is first seen: the wide ones (grenades, rockets) more than the stream's. */
    static float firstFuel(float width) {
        // (the Daybreaker's blasts, 6 and 7.5 wide: thinner, so no dearer to draw than NTM's own)
        return width >= 5F ? 0.7F : 0.6F;
    }

    /**
     * A lingering fire's tongues' rise (the demo's "height"): taller the wider it is, the demo's at a 2 block one, half
     * as tall again at 6 (the owner 11-19: taller tongues over the fire, not a carpet of sparks).
     */
    static float rise(float width) {
        return Math.max(1F, Math.min(1.7F, 0.8F + 0.12F * width));
    }

    /** A cell's share of a fire's fuel, 0.7..1.3: its own for the fire (laid again the same). */
    static float jitter(int cx, int cz, long seed) {
        return 0.7F + 0.6F * (float) FireFuel.rnd(seed, (cx * 31 + cz) * 8 + 7);
    }

    /** Cells along a wall's foot at most (FireFuel's per block, its width along, 0.75 out). */
    static int wallCells(float width) {
        int c = FireFuel.PER_BLOCK;
        return (int) Math.ceil(width * c + 2) * (int) Math.ceil(0.75 * c + 1);
    }

    /**
     * A tick of its cells burning in {@code fuel} (tick {@code now}, the fire's {@code clock}): each held at how far
     * it has burnt up (a wall's foot once its fuel has run down there), made again if it went; its strength their fuel.
     */
    void burn(FireFuel fuel, float clock, long now) {
        double sum = 0;
        float tau = tau(now), drop = wall ? (float) Math.max(0.0, y - foot) : 0F;
        for (int k = 0; k < n; k++) {
            int i = fuel.find(keys[k]);
            if (i < 0) i = fuel.touch(kx[k], kz[k], ky[k], ramp);
            // a wall's foot burns once its fuel has run down there
            float t = k >= ground ? tau - 0.25F - 0.3F * drop : tau;
            fuel.hold(i, clock, this.fuel[k], spread(out[k], t), now);
            sum += fuel.fuel[i];
        }
        strength = sum / (FireFuel.PER_BLOCK * FireFuel.PER_BLOCK);
    }
}
