package acup.gunfeel.fire;

import net.minecraft.world.phys.Vec3;

/**
 * The fires' lights: the burning places of a frame gathered into lights (those within {@link #MERGE} blocks of each
 * other one light, at most {@link #MAX}), each a block light level 0..15 by how much burns there. They light the world
 * through LambDynamicLights when it is in the game ({@link FireLdl}), else through our own block light
 * ({@link FireBlockLight}).
 */
final class FireLight {
    static final int MAX = 8;
    /** Fires this close (blocks) are one light. */
    static final double MERGE = 4.0;
    /** Numbers a light: x, y, z (world), level. */
    static final int STRIDE = 4;

    // the lights picked this frame
    private static final double[] LIGHTS = new double[MAX * STRIDE];
    private static int count;
    // candidates this frame: x, y, z, strength, ramp
    private static double[] cand = new double[64 * 5];
    private static int candidates;

    private FireLight() {
    }

    /** A burning place this frame: {@code strength} as blocks of full fuel (a burning mob 1.5). */
    static void candidate(double x, double y, double z, double strength, int ramp) {
        if (strength <= 0.01) return;
        if ((candidates + 1) * 5 > cand.length) cand = java.util.Arrays.copyOf(cand, cand.length * 2);
        int o = candidates++ * 5;
        cand[o] = x;
        cand[o + 1] = y;
        cand[o + 2] = z;
        cand[o + 3] = strength;
        cand[o + 4] = ramp;
    }

    /** A light's block level from its strength: a small fire a torch (14), a big one a fire block (15). */
    static int level(double strength) {
        return (int) Math.max(1, Math.min(15, Math.round(11 + 2 * Math.log(1 + strength) / Math.log(2))));
    }

    /** The candidates gathered into at most {@link #MAX} lights, the strongest (for the camera) first. */
    static void pick(Vec3 cam) {
        count = 0;
        // strongest first, a far one counting for less
        Integer[] order = new Integer[candidates];
        for (int i = 0; i < candidates; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Double.compare(weight(b, cam), weight(a, cam)));
        double[] sum = new double[MAX * 4];
        for (int idx : order) {
            int o = idx * 5;
            int k = 0;
            for (; k < count; k++) {
                double dx = sum[k * 4] / sum[k * 4 + 3] - cand[o], dy = sum[k * 4 + 1] / sum[k * 4 + 3] - cand[o + 1], dz = sum[k * 4 + 2] / sum[k * 4 + 3] - cand[o + 2];
                if (dx * dx + dy * dy + dz * dz < MERGE * MERGE) break;
            }
            if (k == count) {
                if (count == MAX) continue;
                count++;
            }
            double s = cand[o + 3];
            sum[k * 4] += cand[o] * s;
            sum[k * 4 + 1] += cand[o + 1] * s;
            sum[k * 4 + 2] += cand[o + 2] * s;
            sum[k * 4 + 3] += s;
        }
        candidates = 0;
        for (int k = 0; k < count; k++) {
            int o = k * STRIDE;
            double s = sum[k * 4 + 3];
            LIGHTS[o] = sum[k * 4] / s;
            LIGHTS[o + 1] = sum[k * 4 + 1] / s;
            LIGHTS[o + 2] = sum[k * 4 + 2] / s;
            LIGHTS[o + 3] = level(s);
        }
    }

    private static double weight(int i, Vec3 cam) {
        int o = i * 5;
        double dx = cand[o] - cam.x, dy = cand[o + 1] - cam.y, dz = cand[o + 2] - cam.z;
        return cand[o + 3] / (1 + (dx * dx + dy * dy + dz * dz) * 0.002);
    }

    /** The lights picked last (FireLdl and FireBlockLight read them on the client tick): {@link #STRIDE} numbers each. */
    static double[] lights() {
        return java.util.Arrays.copyOf(LIGHTS, count * STRIDE);
    }

    static int count() {
        return count;
    }

    /** The grid in use (the stand; -1: lights gathered by their order, no grid). */
    static int grid() {
        return -1;
    }

    static void clear() {
        count = 0;
        candidates = 0;
    }
}
