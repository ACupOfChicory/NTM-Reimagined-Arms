package acup.gunfeel.fire;

/**
 * A burning mob's fire's cubes (the demo's burning mob): as many a second as its box's sides and top are big (fewer on a
 * body fuel is stuck to: its lumps burn too), fewer as the pool fills and far off (FireLod's bigger cubes); a body
 * coming into the view with those a second's fire would have now, within the frame's budget (FireGround.warmLeft).
 * Each in one of the fires burning in it, evenly over its model's outer skin when its pose is known (FireBody.even),
 * else off its hitbox's four sides and top; outwards and up. Which mobs burn, where they are, their sky and the stand's
 * count are the version's.
 */
final class FireBurning {
    /** Cubes a second off a body the size of {@link #MOB_AREA} (its sides and top, square blocks): the demo's. */
    static final float MOB_CUBES = 1800F, MOB_AREA = 4.68F;
    /** A body's fire's cubes' mean life (s). */
    static final float MOB_LIFE = 0.575F;
    /** A body with burning fuel stuck to it: its own fire's share (its lumps burn the rest). */
    static final float LUMPED_BODY = 0.3F;
    private static final double[] PT = new double[6];

    /** A body's fire: its cubes owed, whether it was in the view last frame, this frame's due (new, warmed up). */
    static class Fire {
        float carry;
        boolean inView = true;
        int due, aged;
    }

    /** The stand's: a cube born on a body (off its model or its hitbox) at a place. */
    interface Stand {
        void cube(boolean model, double x, double y, double z);
    }

    private FireBurning() {
    }

    /**
     * This frame's cubes due on a body {@code w} by {@code h} ({@code size} FireLod's, {@code density} the pool's,
     * {@code stuck} fuel stuck to it), {@code dt} seconds on: {@code b.due} new, {@code b.aged} warmed up.
     */
    static void due(Fire b, float w, float h, float size, float density, boolean stuck, float dt) {
        float area = 4F * w * h + w * w, rate = MOB_CUBES * Math.min(4F, area / MOB_AREA) * density * (stuck ? LUMPED_BODY : 1F)
                / (size * size);
        b.carry += rate * dt;
        int k = (int) b.carry, aged = 0;
        b.carry -= k;
        if (!b.inView && FireGround.warmLeft > 0) {
            aged = Math.min(FireGround.warmLeft, (int) (rate * MOB_LIFE));
            FireGround.warmLeft -= aged;
        }
        b.inView = true;
        b.due = k;
        b.aged = aged;
    }

    /**
     * The cubes {@link #due} into {@code sim}: each in one of the {@code active} fires {@code on} in it (NTM's fire,
     * balefire, black fire), off {@code body} (null: its hitbox, w by h, at its feet at {@code px, py, pz}), its day
     * {@code day}; {@code id} the body's, {@code now} the game tick, {@code clock} the fire's; {@code stand} or null.
     */
    static void emit(Fire b, boolean[] on, int active, double px, double py, double pz, float w, float h, float day, float size, FireBody body, int id,
            long now, FireSpawn sim, FireRng rng, float clock, Stand stand) {
        int k = b.due, aged = b.aged;
        float half = w * 0.5F;
        for (int i = 0; i < k + aged; i++) {
            float life = rng.range(0.35F, 0.8F), age = i >= k ? rng.next() * life : -1F;
            // a ramp among those burning in it
            int r = 0, pick = rng.nextInt(active);
            for (int t = 0; t < 3; t++) if (on[t] && pick-- == 0) r = t;
            if (body != null) {
                // evenly over its outer skin (FireBody.even), by its faces' area its first frame
                if (!body.even(id, now, rng, PT)) body.sample(rng.next(), rng.next(), rng.next(), PT);
                // as the demo's off its sides: out across the face a fifth of a block a second, along it as much
                float sx = (float) PT[3] * 0.2F + rng.range(-0.1F, 0.1F), sz = (float) PT[5] * 0.2F + rng.range(-0.1F, 0.1F);
                cube(sim, rng, clock, PT[0] + PT[3] * 0.02, PT[1] + PT[4] * 0.02, PT[2] + PT[5] * 0.02, sx, rng.range(0.5F, 1.0F) + (float) Math.max(0, PT[4]) * 0.2F, sz,
                        life, py, r, day, age, size);
                if (stand != null) stand.cube(true, PT[0], PT[1], PT[2]);
                continue;
            }
            int face = rng.nextInt(5);
            float u = rng.range(-half, half), yy = rng.range(0.05F, h);
            float ox, oy = yy, oz;
            switch (face) {
                case 0 -> {
                    ox = half;
                    oz = u;
                }
                case 1 -> {
                    ox = -half;
                    oz = u;
                }
                case 2 -> {
                    ox = u;
                    oz = half;
                }
                case 3 -> {
                    ox = u;
                    oz = -half;
                }
                default -> {
                    ox = u;
                    oy = h;
                    oz = rng.range(-half, half);
                }
            }
            cube(sim, rng, clock, px + ox, py + oy, pz + oz, ox * 0.6F, rng.range(0.5F, 1.0F), oz * 0.6F, life, py, r, day, age, size);
            if (stand != null) stand.cube(false, px + ox, py + oy, pz + oz);
        }
    }

    // a flame cube: new ({@code age} below 0), or {@code age} seconds into its life (warmed up); {@code size} FireLod's
    private static void cube(FireSpawn sim, FireRng rng, float clock, double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp,
            float day, float age, float size) {
        boolean put = age < 0F ? sim.spawn(x, y, z, vx, vy, vz, life, floor, ramp, rng.next() * 100F, 1F, day)
                : sim.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, rng.next() * 100F, 1F, day, age, clock);
        sim.sized(put, size);
    }
}
