package acup.gunfeel.fire;

import acup.gunfeel.GameMath;

/**
 * A lump of thick fuel the server told of (FireLumps), as the client draws it: its drawn place, its way (a second) while
 * it falls, the face it lies on (a face's value, FireLumpsMotion's; -1 falling), its ramp, its day; when it was told
 * of, its own beat, its fire's cubes owed. Its fall between the server's words is the server's own (FireLumpsMotion, a
 * tick at a time, the next one met for any frame rate), a word from the server put in at once and the drawn place eased
 * onto it; lying or falling, its own small fire. Where it is told of and the blocks it meets are the version's.
 */
class FireDrawnLump {
    /** The colour (its ramp's age) a lump of thick fuel is drawn in: yellow going orange. */
    static final float HELD = 0.22F;
    /** Cubes a second off a lump lying: its own small fire. */
    static final float FIRE = 40F;
    // a side face's step out of its block, by its value (Direction's 3D data value)
    private static final int[] FACE_X = {0, 0, 0, 0, -1, 1}, FACE_Z = {0, 0, -1, 1, 0, 0};

    double x, y, z;
    float vx, vy, vz;
    int face = -1;
    boolean sliding;
    int ramp;
    float day, born, seed, carry;
    final FireLumpsMotion.Body motion = new FireLumpsMotion.Body(), next = new FireLumpsMotion.Body();
    double phase, errorX, errorY, errorZ;
    float correcting;
    boolean nextReady;

    /**
     * The server told where it is now (falling, sliding down a wall or lying on {@code face}): put in in place of the
     * fall foreseen, its old drawn place kept as an offset, then eased to the new path ({@code fresh}: its first word,
     * drawn there at once).
     */
    void event(double x, double y, double z, double vx, double vy, double vz, int face, boolean sliding, boolean fresh) {
        errorX = fresh ? 0 : this.x - x;
        errorY = fresh ? 0 : this.y - y;
        errorZ = fresh ? 0 : this.z - z;
        correcting = fresh ? 0 : FireLumpsMotion.CORRECT_SECONDS;
        motion.x = x;
        motion.y = y;
        motion.z = z;
        motion.vx = vx;
        motion.vy = vy;
        motion.vz = vz;
        motion.face = face;
        motion.sliding = sliding;
        this.face = motion.face;
        this.sliding = motion.sliding;
        phase = 0;
        nextReady = false;
        if (fresh) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** {@code dt} seconds on: the server's fixed ticks, the next one met for any frame rate, by the same sweeps. */
    void advance(float dt, FireCubes.Walls walls) {
        phase += dt * FireLumpsMotion.TICKS;
        for (;;) {
            if (!nextReady) {
                next.set(motion);
                if (next.face < 0 || next.sliding) FireLumpsMotion.step(next, walls, new FireCubes.Hit());
                nextReady = true;
            }
            if (phase < 1) break;
            motion.set(next);
            phase -= 1;
            nextReady = false;
        }
        double length = Math.sqrt(errorX * errorX + errorY * errorY + errorZ * errorZ);
        if (length > 0) {
            double share = correcting > 0 ? Math.min(1, dt / correcting) : 1;
            // a large discrepancy takes longer rather than moving the correction more than a tenth in one frame
            share = Math.min(share, FireLumpsMotion.CORRECT_STEP / length);
            errorX *= 1 - share;
            errorY *= 1 - share;
            errorZ *= 1 - share;
        }
        correcting = Math.max(0, correcting - dt);
        x = motion.x + (next.x - motion.x) * phase + errorX;
        y = motion.y + (next.y - motion.y) * phase + errorY;
        z = motion.z + (next.z - motion.z) * phase + errorZ;
        vx = (float) (motion.vx * FireLumpsMotion.TICKS);
        vy = (float) (motion.vy * FireLumpsMotion.TICKS);
        vz = (float) (motion.vz * FireLumpsMotion.TICKS);
        face = motion.face;
        sliding = motion.sliding;
    }

    /**
     * A lump's colour flickering about {@code held} (yellow to orange, its own beat) at the fire's {@code clock}, as
     * burning fuel's glow does (the owner 11-19: they did not change colour as the fire round them does).
     */
    static float glow(float seed, float held, float clock) {
        float beat = 3F + seed * 4F, phase = (seed * 7.31F) % 1F * 6.2832F;
        return held + 0.05F * GameMath.sin(clock * beat + phase);
    }

    /**
     * Its own small fire for {@code dt} seconds into {@code sim} (fewer as the pool fills: {@code density}); falling or
     * sliding half as many, trailing behind it. {@code lod}: far off bigger and fewer (FireLod); the probe's without.
     * Returns how many were born.
     */
    int flames(FireSpawn sim, FireRng rng, float dt, float density, boolean lod) {
        float size = lod ? FireLod.size(FireLod.LUMP, x, y, z) : 1F;
        boolean moving = face < 0 || sliding;
        boolean up = face == 1;
        int d = Math.max(0, face);
        float nx = up ? 0 : FACE_X[d], nz = up ? 0 : FACE_Z[d];
        double ly = up ? y + FireCubes.LIFT : y, floor = up ? y : y - 2;
        carry += (moving ? FIRE * 0.5F : FIRE) * dt * density / (size * size);
        int k = (int) carry;
        carry -= k;
        int emitted = 0;
        for (int i = 0; i < k; i++)
            if (sim.spawn(x + nx * 0.04 + rng.range(-0.06F, 0.06F), ly + rng.range(0F, 0.05F), z + nz * 0.04 + rng.range(-0.06F, 0.06F),
                    (moving ? -vx * 0.08F : nx * 0.25F) + rng.range(-0.1F, 0.1F),
                    rng.range(0.5F, 1.0F) + (moving ? Math.min(0.4F, -vy * 0.04F) : 0F),
                    (moving ? -vz * 0.08F : nz * 0.25F) + rng.range(-0.1F, 0.1F),
                    moving ? rng.range(0.2F, 0.4F) : rng.range(0.35F, 0.8F), floor, ramp,
                    rng.next() * 100F, 1F, day)) {
                emitted++;
                sim.sized(true, size);
            }
        return emitted;
    }
}
