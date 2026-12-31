package acup.ntmarms.fire;

/**
 * A drop's tick, shared by the server and the client's prediction. Velocities are blocks a tick. The blocks through
 * {@link FireCubes.Walls} (26.2: FireWalls.walls); a face is Minecraft's Direction's 3D value (0 down, 1 up, 2 north,
 * 3 south, 4 west, 5 east).
 */
final class FireLumpsMotion {
    static final double TICKS = 20, GRAVITY = 8.0 / 400, SLIDE_GRAVITY = 0.15 / 400;
    static final double SLIDE_START = -0.015, BREAK_SPEED = 0.008;
    static final double SUPPORT_DOWN = 0.04, SUPPORT_REACH = 0.1, FACE_GAP = 0.03, CEILING_GAP = 0.05;
    static final float CORRECT_SECONDS = 0.2F;
    static final double CORRECT_STEP = 0.1;

    // a side face's step out of its block, by its value
    private static final int[] FACE_X = {0, 0, 0, 0, -1, 1}, FACE_Z = {0, 0, -1, 1, 0, 0};

    static class Body {
        double x, y, z, vx, vy, vz;
        int face = -1;
        boolean sliding;

        void set(Body b) {
            x = b.x; y = b.y; z = b.z;
            vx = b.vx; vy = b.vy; vz = b.vz;
            face = b.face;
            sliding = b.sliding;
        }
    }

    private FireLumpsMotion() {}

    /** A face's value by its normal (one step along one axis). */
    static int face(int stepX, int stepY, int stepZ) {
        return stepY < 0 ? 0 : stepY > 0 ? 1 : stepZ < 0 ? 2 : stepZ > 0 ? 3 : stepX < 0 ? 4 : 5;
    }

    /**
     * Advances one tick; true when its sweep met a block (the server's mob and water checks go along it before it lands):
     * {@code hit} that block's face then.
     */
    static boolean step(Body b, FireCubes.Walls world, FireCubes.Hit hit) {
        if (b.sliding) {
            int sx = FACE_X[b.face], sz = FACE_Z[b.face];
            double ax = b.x, ay = b.y - SUPPORT_DOWN, az = b.z;
            if (!world.clip(ax, ay, az, ax + -sx * SUPPORT_REACH, ay + 0, az + -sz * SUPPORT_REACH, hit)) {
                b.sliding = false;
                b.face = -1;
                b.vx = sx * BREAK_SPEED;
                b.vz = sz * BREAK_SPEED;
            }
        }
        b.vy -= b.sliding ? SLIDE_GRAVITY : GRAVITY;
        double fx = b.x, fy = b.y, fz = b.z;
        boolean met = world.clip(fx, fy, fz, fx + b.vx, fy + b.vy, fz + b.vz, hit);
        if (met) {
            b.x = hit.x; b.y = hit.y; b.z = hit.z;
        } else {
            b.x = fx + b.vx; b.y = fy + b.vy; b.z = fz + b.vz;
        }
        if (met && !hit.inside) {
            b.x += hit.stepX * FACE_GAP;
            b.z += hit.stepZ * FACE_GAP;
            b.vx = b.vy = b.vz = 0;
            if (hit.stepY < 0) b.y -= CEILING_GAP;
            else {
                b.face = face(hit.stepX, hit.stepY, hit.stepZ);
                b.sliding = false;
            }
        }
        return met;
    }
}
