package acup.gunfeel.fire;

/**
 * VoxelFire's burning ground as it was on 26.2 (ground, warmCell, inView, density), its fuel, pool, view and clocks the
 * test's: FireGroundCoreTest's reference.
 */
final class FireGroundOld {
    interface Pool extends FireSpawn {
        int count();

        int capacity();
    }

    static FireFuel FUEL;
    static Pool SIM;
    static float daylight = 1F, clock;
    static int warmLeft;
    static boolean STAND;
    static double lookX, lookY, lookZ, viewCos = -1;
    static final java.util.List<String> SUPPORT = new java.util.ArrayList<>();

    static void sized(boolean born, float s) {
        SIM.sized(born, s);
    }

    static void standSupport(int kind, double x, double y, double z, double nx, double nz) {
        SUPPORT.add(kind + " " + x + " " + y + " " + z + " " + nx + " " + nz);
    }

    /** Whether a thing {@code r} across at a place is in the view or its margin this frame (near the eye: always). */
    static boolean inView(double x, double y, double z, double r) {
        double dx = x - FireLod.viewX, dy = y - FireLod.viewY, dz = z - FireLod.viewZ, d2 = dx * dx + dy * dy + dz * dz, near = r + 3;
        if (d2 < near * near) return true;
        double d = Math.sqrt(d2);
        return (dx * lookX + dy * lookY + dz * lookZ) / d >= viewCos - r / d;
    }

    /** Fewer cubes born as the pool fills (from three quarters full to full). */
    static float density() {
        float fill = SIM.count() / (float) SIM.capacity();
        return fill < 0.75F ? 1F : Math.max(0F, (1F - fill) * 4F);
    }

    static void ground(float dt, FireRng rng) {
        float per = FireFuel.CUBES * dt * density(), inv = 1F / FireFuel.PER_BLOCK;
        for (int i = 0; i < FUEL.count; i++) {
            float f = FUEL.fuel[i];
            if (f <= 0.02F) continue;
            // out of the view and its margin: none; coming into it (not new): its cubes as they are by now, the frame's
            // budget allowing (else the next frame's)
            if (!inView((FUEL.cx[i] + 0.5) * inv, FUEL.y[i], (FUEL.cz[i] + 0.5) * inv, 0.2)) {
                FUEL.seen[i] = 0;
                continue;
            }
            if (FUEL.seen[i] == 0) {
                if (warmLeft <= 0) continue;
                warmCell(i, rng);
            }
            FUEL.seen[i] = 1;
            float e = per * f;
            int m = (int) e;
            if (rng.next() < e - m) m++;
            if (m == 0) continue;
            double y = FUEL.y[i];
            // the demo's: life by the fuel there, rise and life by the fire's height
            float h = FUEL.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = FUEL.sky[i] * daylight;
            for (int s = 0; s < m; s++) {
                double x = (FUEL.cx[i] + rng.next()) * inv, z = (FUEL.cz[i] + rng.next()) * inv;
                float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
                if (lod == 0F) continue;
                sized(SIM.spawn(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F), rng.range(-0.15F, 0.15F), rng.range(0.5F, 1.3F) * lifeK, y,
                        FUEL.ramp[i], rng.next() * 100F, h, day), lod);
                if (STAND) standSupport(0, x, y, z, 0, 0);
            }
        }
    }

    // a cell's cubes as they are while it burns (their ages even over their lives), within the frame's budget
    static void warmCell(int i, FireRng rng) {
        float inv = 1F / FireFuel.PER_BLOCK, f = FUEL.fuel[i];
        float h = FUEL.rise[i], lifeK = (0.6F + 0.4F * Math.min(f, FireFuel.CAP + FireFuel.FLARE)) * h, day = FUEL.sky[i] * daylight;
        float e = FireFuel.CUBES * density() * f * 0.9F * lifeK;
        int m = (int) e;
        if (rng.next() < e - m) m++;
        double y = FUEL.y[i];
        for (int k = 0; k < m && warmLeft > 0; k++, warmLeft--) {
            float life = rng.range(0.5F, 1.3F) * lifeK;
            double x = (FUEL.cx[i] + rng.next()) * inv, z = (FUEL.cz[i] + rng.next()) * inv;
            float lod = FireLod.thin(FireLod.GROUND, x, y, z, rng);
            if (lod == 0F) continue;
            sized(SIM.spawnAged(x, y + FireCubes.LIFT, z, rng.range(-0.15F, 0.15F), rng.range(0.4F, 1.0F),
                    rng.range(-0.15F, 0.15F), life, y, FUEL.ramp[i], rng.next() * 100F, h, day, rng.next() * life, clock), lod);
        }
    }
}
