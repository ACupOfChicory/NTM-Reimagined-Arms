package acup.gunfeel.fire;

import net.minecraft.world.phys.Vec3;

/**
 * VoxelFire's burning body's cubes as it was on 26.2 (in mobs: the cubes due, warmed up, each off the model's skin or the
 * hitbox's sides and top; cube), its pool, random, clocks and the stand's count the test's: FireBurningCoreTest's
 * reference.
 */
final class FireBurningOld {
    static FireSpawn SIM;
    static FireRng RNG;
    static float clock;
    static int warmLeft;
    static final float MOB_CUBES = 1800F, MOB_AREA = 4.68F, LUMPED_BODY = 0.3F;
    private static final float MOB_LIFE = 0.575F;
    private static final double[] PT = new double[6];
    static java.util.List<String> STAND = new java.util.ArrayList<>();
    static boolean standOn;

    static final class Burn {
        float carry;
        boolean inView = true;
    }

    static void sized(boolean born, float s) {
        SIM.sized(born, s);
    }

    static void standCube(boolean model, Vec3 p, double x, double y, double z) {
        STAND.add("stand " + model + " " + p + " " + x + " " + y + " " + z);
    }

    // the cubes due this frame (the start of mobs' each body); then, when {@code body} is asked for, the body
    static int[] due(Burn b, float w, float h, float size, float density, boolean stuck, float dt) {
            float area = 4F * w * h + w * w, rate = MOB_CUBES * Math.min(4F, area / MOB_AREA) * density * (stuck ? LUMPED_BODY : 1F)
                    / (size * size);
            b.carry += rate * dt;
            int k = (int) b.carry, aged = 0;
            b.carry -= k;
            if (!b.inView && warmLeft > 0) {
                aged = Math.min(warmLeft, (int) (rate * MOB_LIFE));
                warmLeft -= aged;
            }
            b.inView = true;
            return new int[] {k, aged};
    }

    // its cubes (the rest of mobs' each body)
    static void emit(int k, int aged, boolean[] on, int active, Vec3 p, float w, float h, float day, float size, FireBody body, int id, long now) {
            float half = w * 0.5F;
            for (int i = 0; i < k + aged; i++) {
                float life = RNG.range(0.35F, 0.8F), age = i >= k ? RNG.next() * life : -1F;
                // a ramp among those burning in it
                int r = 0, pick = RNG.nextInt(active);
                for (int t = 0; t < 3; t++) if (on[t] && pick-- == 0) r = t;
                if (body != null) {
                    // evenly over its outer skin (FireBody.even), by its faces' area its first frame
                    if (!body.even(id, now, RNG, PT)) body.sample(RNG.next(), RNG.next(), RNG.next(), PT);
                    // as the demo's off its sides: out across the face a fifth of a block a second, along it as much
                    float sx = (float) PT[3] * 0.2F + RNG.range(-0.1F, 0.1F), sz = (float) PT[5] * 0.2F + RNG.range(-0.1F, 0.1F);
                    cube(PT[0] + PT[3] * 0.02, PT[1] + PT[4] * 0.02, PT[2] + PT[5] * 0.02, sx, RNG.range(0.5F, 1.0F) + (float) Math.max(0, PT[4]) * 0.2F, sz, life,
                            p.y, r, day, age, size);
                    if (standOn) standCube(true, p, PT[0], PT[1], PT[2]);
                    continue;
                }
                int face = RNG.nextInt(5);
                float u = RNG.range(-half, half), yy = RNG.range(0.05F, h);
                float px, py = yy, pz;
                switch (face) {
                    case 0 -> {
                        px = half;
                        pz = u;
                    }
                    case 1 -> {
                        px = -half;
                        pz = u;
                    }
                    case 2 -> {
                        px = u;
                        pz = half;
                    }
                    case 3 -> {
                        px = u;
                        pz = -half;
                    }
                    default -> {
                        px = u;
                        py = h;
                        pz = RNG.range(-half, half);
                    }
                }
                cube(p.x + px, p.y + py, p.z + pz, px * 0.6F, RNG.range(0.5F, 1.0F), pz * 0.6F, life, p.y, r, day, age, size);
                if (standOn) standCube(false, p, p.x + px, p.y + py, p.z + pz);
            }
    }

    // a flame cube: new ({@code age} below 0), or {@code age} seconds into its life (warmed up)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age) {
        cube(x, y, z, vx, vy, vz, life, floor, ramp, day, age, 1);
    }

    // (size: cubes a side, FireLod's: 12-03 a day's burning zombies were a third of the fire's cubes)
    private static void cube(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float day, float age, float size) {
        boolean put = age < 0F ? SIM.spawn(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day)
                : SIM.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, RNG.next() * 100F, 1F, day, age, clock);
        sized(put, size);
    }

}
