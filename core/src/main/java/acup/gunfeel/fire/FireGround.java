package acup.gunfeel.fire;

/**
 * The burning ground's cubes (FireFuel's cells, the demo's): each cell in the view a frame, as many as its fuel, living
 * and rising by its fire's height, its day its open sky; a cell coming into the view (or a fire first seen already
 * burning) with its cubes as they would be by now, within the frame's budget ({@link #warmLeft}, the mobs' and the
 * walls' too). The view is FireLod's; the stand's count of cubes born on the ground is the version's.
 */
final class FireGround {
    /** Cubes warmed up a frame at most. */
    static final int WARM = 2000;
    /** What is left of this frame's {@link #WARM}. */
    static int warmLeft;

    /** The stand's: a cube born on the ground at a place. */
    interface Support {
        void at(double x, double y, double z);
    }

    private FireGround() {
    }

    /**
     * {@code dt} seconds of the burning ground into {@code sim} ({@code daylight} the sky's now, {@code clock} the fire's;
     * {@code support} the stand's, or null).
     */
    static void ground(FireFuel fuel, FireSpawn sim, FireRng rng, float dt, float daylight, float clock, Support support) {
        float per = FireFuel.CUBES * dt * sim.density(), inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < fuel.count; i++) {
            float f = fuel.fuel[i];
            if (f <= 0.02F) continue;
            // out of the view and its margin: none; coming into it (not new): its cubes as they are by now, the frame's
            // budget allowing (else the next frame's)
            if (!FireLod.inView((fuel.cx[i] + 0.5) * inv, fuel.y[i], (fuel.cz[i] + 0.5) * inv, 0.2)) {
                fuel.seen[i] = 0;
                continue;
            }
            if (fuel.seen[i] == 0) {
                if (warmLeft <= 0) continue;
                warmCell(fuel, i, sim, rng, daylight, clock);
            }
            fuel.seen[i] = 1;
            float e = per * f;
            int m = (int) e;
            if (rng.next() < e - m) m++;
            if (m == 0) continue;
            double y = fuel.y[i];
            // the demo's: life by the fuel there, rise and life by the fire's height
            float h = fuel.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = fuel.sky[i] * daylight;
            for (int s = 0; s < m; s++) {
                double x = (fuel.cx[i] + rng.next()) * inv, z = (fuel.cz[i] + rng.next()) * inv;
                float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
                if (lod == 0F) continue;
                sim.sized(sim.spawn(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F), rng.range(-0.15F, 0.15F), rng.range(0.5F, 1.3F) * lifeK, y,
                        fuel.ramp[i], rng.next() * 100F, h, day), lod);
                if (support != null) support.at(x, y, z);
            }
        }
    }

    /** Cell {@code i}'s cubes as they are while it burns (their ages even over their lives), within the frame's budget. */
    static void warmCell(FireFuel fuel, int i, FireSpawn sim, FireRng rng, float daylight, float clock) {
        float inv = 1F / FireFuel.PER_BLOCK, f = fuel.fuel[i];
        float h = fuel.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = fuel.sky[i] * daylight;
        float e = FireFuel.CUBES * sim.density() * f * 0.9F * lifeK;
        int m = (int) e;
        if (rng.next() < e - m) m++;
        double y = fuel.y[i];
        for (int k = 0; k < m && warmLeft > 0; k++, warmLeft--) {
            float life = rng.range(0.5F, 1.3F) * lifeK;
            double x = (fuel.cx[i] + rng.next()) * inv, z = (fuel.cz[i] + rng.next()) * inv;
            float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
            if (lod == 0F) continue;
            sim.sized(sim.spawnAged(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F),
                    rng.range(-0.15F, 0.15F), life, y, fuel.ramp[i], rng.next() * 100F, h, day, rng.next() * life, clock), lod);
        }
    }
}
