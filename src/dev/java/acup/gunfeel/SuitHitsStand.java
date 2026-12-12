package acup.gunfeel;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The suits' hits on the bent limbs (T51, -PsuitHitsStand): a bot in a suit of its own model, frozen in a pose and
 * turned, shot through by a grid of rays from six sides of its own frame; what each ray meets first of the boxes the
 * client took of the drawn model (its part and where), and for some the zone the server gives the point. The same
 * scenes on two builds are compared afterwards (notes/fire/t51), the rays by their number.
 */
final class SuitHitsStand {
    /** the grid's step, blocks (half a pixel), its half width round the bot's middle, and each ray's reach either side */
    static final double STEP = 1.0 / 32, HALF = 1.6, FAR = 3;
    static final int N = (int) Math.round(2 * HALF / STEP) + 1, WAYS = 6, RAYS = WAYS * N * N;
    /** the server's zone is asked of every SERVER_EVERY-th ray across and up (a pixel apart) that the client's boxes meet */
    static final int SERVER_EVERY = 2;

    private SuitHitsStand() {
    }

    /** a scene's shot: each ray's part (an index into {@code parts}, -1 for none) and the share of its way it went in at */
    record Shot(List<String> parts, short[] part, float[] t) {
    }

    /**
     * Ray k's way: from {@code from} along {@code dir} (both world, dir 2 * FAR long). The bot turned {@code yaw}
     * (Minecraft: yaw 0 faces +z), its middle at c.
     */
    static void ray(int k, double cx, double cy, double cz, float yaw, double[] from, double[] dir) {
        int way = k / (N * N), i = (k / N) % N, j = k % N;
        double a = Math.toRadians(yaw);
        double fx = -Math.sin(a), fz = Math.cos(a), rx = -Math.cos(a), rz = -Math.sin(a);
        double s = -HALF + i * STEP, u = -HALF + j * STEP;
        // the way the ray goes, and the two across it the grid runs on
        double wx, wy, wz, ax, ay, az, bx, by, bz;
        switch (way) {
            case 0 -> { wx = -fx; wy = 0; wz = -fz; ax = rx; ay = 0; az = rz; bx = 0; by = 1; bz = 0; } // from the front
            case 1 -> { wx = fx; wy = 0; wz = fz; ax = rx; ay = 0; az = rz; bx = 0; by = 1; bz = 0; } // from behind
            case 2 -> { wx = -rx; wy = 0; wz = -rz; ax = fx; ay = 0; az = fz; bx = 0; by = 1; bz = 0; } // from its right
            case 3 -> { wx = rx; wy = 0; wz = rz; ax = fx; ay = 0; az = fz; bx = 0; by = 1; bz = 0; } // from its left
            case 4 -> { wx = 0; wy = -1; wz = 0; ax = rx; ay = 0; az = rz; bx = fx; by = 0; bz = fz; } // from above
            default -> {
                // from the front and above, 45 degrees down
                double h = Math.sqrt(0.5);
                wx = -fx * h; wy = -h; wz = -fz * h;
                ax = rx; ay = 0; az = rz;
                bx = -fx * h; by = h; bz = -fz * h;
            }
        }
        from[0] = cx + ax * s + bx * u - wx * FAR;
        from[1] = cy + ay * s + by * u - wy * FAR;
        from[2] = cz + az * s + bz * u - wz * FAR;
        dir[0] = wx * 2 * FAR;
        dir[1] = wy * 2 * FAR;
        dir[2] = wz * 2 * FAR;
    }

    /** every ray against the boxes: the first each meets */
    static Shot shoot(List<ModelBox> boxes, double cx, double cy, double cz, float yaw) {
        int n = boxes.size();
        // each box's bounds, to pass a ray by without its own test
        double[] lo = new double[n * 3], hi = new double[n * 3];
        Map<String, Integer> index = new LinkedHashMap<>();
        int[] of = new int[n];
        for (int b = 0; b < n; b++) {
            ModelBox m = boxes.get(b);
            for (int d = 0; d < 3; d++) {
                lo[b * 3 + d] = Double.POSITIVE_INFINITY;
                hi[b * 3 + d] = Double.NEGATIVE_INFINITY;
            }
            for (int c = 0; c < 8; c++) {
                double x = m.x() + (c & 1) * m.ux() + ((c >> 1) & 1) * m.vx() + ((c >> 2) & 1) * m.wx();
                double y = m.y() + (c & 1) * m.uy() + ((c >> 1) & 1) * m.vy() + ((c >> 2) & 1) * m.wy();
                double z = m.z() + (c & 1) * m.uz() + ((c >> 1) & 1) * m.vz() + ((c >> 2) & 1) * m.wz();
                double[] p = { x, y, z };
                for (int d = 0; d < 3; d++) {
                    lo[b * 3 + d] = Math.min(lo[b * 3 + d], p[d] - 1e-6);
                    hi[b * 3 + d] = Math.max(hi[b * 3 + d], p[d] + 1e-6);
                }
            }
            of[b] = index.computeIfAbsent(m.part(), k -> index.size());
        }
        short[] part = new short[RAYS];
        float[] t = new float[RAYS];
        double[] from = new double[3], dir = new double[3];
        for (int k = 0; k < RAYS; k++) {
            ray(k, cx, cy, cz, yaw, from, dir);
            double best = Double.POSITIVE_INFINITY;
            int hit = -1;
            for (int b = 0; b < n; b++) {
                if (!slab(from, dir, lo, hi, b * 3, best)) continue;
                double s = boxes.get(b).clip(from[0], from[1], from[2], from[0] + dir[0], from[1] + dir[1], from[2] + dir[2]);
                if (s >= 0 && s < best) {
                    best = s;
                    hit = b;
                }
            }
            part[k] = (short) (hit < 0 ? -1 : of[hit]);
            t[k] = hit < 0 ? 0 : (float) best;
        }
        return new Shot(new ArrayList<>(index.keySet()), part, t);
    }

    /** whether the ray's way from 0 to {@code best} of it crosses the bounds at {@code o} */
    private static boolean slab(double[] from, double[] dir, double[] lo, double[] hi, int o, double best) {
        double a = 0, b = Math.min(best, 1);
        for (int d = 0; d < 3; d++) {
            if (Math.abs(dir[d]) < 1e-12) {
                if (from[d] < lo[o + d] || from[d] > hi[o + d]) return false;
                continue;
            }
            double p = (lo[o + d] - from[d]) / dir[d], q = (hi[o + d] - from[d]) / dir[d];
            a = Math.max(a, Math.min(p, q));
            b = Math.min(b, Math.max(p, q));
            if (b < a) return false;
        }
        return true;
    }

    /** the rays the server is asked of: met on the client, a pixel apart */
    static int[] serverRays(Shot shot) {
        int count = 0;
        int[] out = new int[RAYS];
        for (int k = 0; k < RAYS; k++) {
            int i = (k / N) % N, j = k % N;
            if (shot.part()[k] >= 0 && i % SERVER_EVERY == 0 && j % SERVER_EVERY == 0) out[count++] = k;
        }
        return java.util.Arrays.copyOf(out, count);
    }

    /** a scene into the file: its name, whether the boxes held still, the parts, each ray, the server's zones */
    static void write(DataOutputStream out, String scene, boolean still, Shot shot, int[] asked, byte[] zones) throws IOException {
        out.writeUTF(scene);
        out.writeBoolean(still);
        out.writeInt(shot.parts().size());
        for (String p : shot.parts()) out.writeUTF(p);
        out.writeInt(RAYS);
        for (int k = 0; k < RAYS; k++) {
            out.writeShort(shot.part()[k]);
            if (shot.part()[k] >= 0) out.writeFloat(shot.t()[k]);
        }
        out.writeInt(asked.length);
        for (int i = 0; i < asked.length; i++) {
            out.writeInt(asked[i]);
            out.writeByte(zones[i]);
        }
    }
}
