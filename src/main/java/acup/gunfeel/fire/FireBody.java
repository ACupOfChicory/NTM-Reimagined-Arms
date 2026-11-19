package acup.gunfeel.fire;

import java.util.Arrays;
import java.util.List;

import acup.gunfeel.ModelBox;
import acup.gunfeel.ModelHits;
import acup.gunfeel.ModelMesh;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * A body's parts as it is drawn, for the fire on it (the owner 11-19: fire on a mob follows its head, arms, legs and
 * body, not its hitbox): the model hitboxes' capture read as it is ({@link ModelHits#worldBoxes}, every frame's pose
 * of the model drawn, in the world), each part a box of a corner and three edges. A burning body's cubes are born on
 * the parts' faces (by their area, none off a face looking down); a lump of burning fuel sits on a part, at a place in
 * its edges, and goes where the part goes. None ({@link #of} null) when there is no pose (a model not caught, a body
 * past the capture's 96 blocks, model hitboxes off, its first frame): the hitbox then, as before.
 * <p>
 * A part drawn from a mesh (NTM's OBJ mobs) is its mesh's bounds within its box.
 */
final class FireBody {
    /** A face looking down more than this (its normal's y) gets no fire: cubes would be born into the ground or the body. */
    private static final double DOWN = -0.7;

    final int n;
    /** Per part: corner, u, v, w (12). */
    final double[] box;
    final String[] part;
    /** The faces' areas summed so far, 6 a part: 0/1 the faces across u (at 0, at 1), 2/3 across v, 4/5 across w. */
    private final double[] sum;

    private FireBody(List<ModelBox> boxes) {
        n = boxes.size();
        box = new double[n * 12];
        part = new String[n];
        sum = new double[n * 6];
        double total = 0;
        for (int i = 0; i < n; i++) {
            ModelBox b = boxes.get(i);
            part[i] = b.part();
            double[] q = frame(b);
            System.arraycopy(q, 0, box, i * 12, 12);
            for (int f = 0; f < 6; f++) {
                double[] nrm = normal(i, f);
                double a = nrm[3];
                if (nrm[1] < DOWN) a = 0;
                total += a;
                sum[i * 6 + f] = total;
            }
        }
    }

    /** The body's parts now; null when there is no pose. */
    static FireBody of(Entity e) {
        List<ModelBox> boxes = ModelHits.worldBoxes(e);
        if (boxes.isEmpty()) return null;
        FireBody b = new FireBody(boxes);
        return b.total() > 1e-6 ? b : null;
    }

    double total() {
        return n == 0 ? 0 : sum[n * 6 - 1];
    }

    // a part's box: the box itself, a mesh's its bounds in it
    private static double[] frame(ModelBox b) {
        double[] q = b.numbers();
        ModelMesh mesh = b.mesh() == 0 ? null : ModelMesh.get(b.mesh());
        if (mesh == null) return q;
        double[] bd = mesh.bounds();
        double[] r = new double[12];
        for (int k = 0; k < 3; k++) r[k] = q[k] + bd[0] * q[3 + k] + bd[1] * q[6 + k] + bd[2] * q[9 + k];
        for (int e = 0; e < 3; e++) {
            double s = bd[3 + e] - bd[e];
            for (int k = 0; k < 3; k++) r[3 + e * 3 + k] = q[3 + e * 3 + k] * s;
        }
        return r;
    }

    // a face's outward normal (unit) and area: {nx, ny, nz, area}
    private double[] normal(int i, int f) {
        int o = i * 12, axis = f >> 1;
        // the two edges the face spans and the one across it
        int p = 3 + ((axis + 1) % 3) * 3, q = 3 + ((axis + 2) % 3) * 3, a = 3 + axis * 3;
        double cx = box[o + p + 1] * box[o + q + 2] - box[o + p + 2] * box[o + q + 1];
        double cy = box[o + p + 2] * box[o + q] - box[o + p] * box[o + q + 2];
        double cz = box[o + p] * box[o + q + 1] - box[o + p + 1] * box[o + q];
        double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
        if (len < 1e-12) return new double[] {0, 0, 0, 0};
        double side = (cx * box[o + a] + cy * box[o + a + 1] + cz * box[o + a + 2]) >= 0 ? 1 : -1;
        if ((f & 1) == 0) side = -side;
        return new double[] {cx / len * side, cy / len * side, cz / len * side, len};
    }

    /** A point on the parts' faces, by their area ({@code r0..r2} three randoms 0..1): {@code out} x, y, z, nx, ny, nz. */
    void sample(float r0, float r1, float r2, double[] out) {
        double t = r0 * total();
        int k = Arrays.binarySearch(sum, t);
        if (k < 0) k = -k - 1;
        if (k >= sum.length) k = sum.length - 1;
        int i = k / 6, f = k % 6, axis = f >> 1;
        double[] c = new double[3];
        c[axis] = f & 1;
        c[(axis + 1) % 3] = r1;
        c[(axis + 2) % 3] = r2;
        at(i, c[0], c[1], c[2], out);
        double[] nrm = normal(i, f);
        out[3] = nrm[0];
        out[4] = nrm[1];
        out[5] = nrm[2];
    }

    /** Part {@code i}'s point at {@code a, b, c} along its edges: {@code out} x, y, z. */
    void at(int i, double a, double b, double c, double[] out) {
        int o = i * 12;
        for (int k = 0; k < 3; k++) out[k] = box[o + k] + a * box[o + 3 + k] + b * box[o + 6 + k] + c * box[o + 9 + k];
    }

    /** Part {@code i}'s centre: {@code out} x, y, z. */
    void centre(int i, double[] out) {
        at(i, 0.5, 0.5, 0.5, out);
    }

    /** The {@code nth} part named {@code name} (its boxes in their order), else the first so named, else -1. */
    int find(String name, int nth) {
        int first = -1, seen = 0;
        for (int i = 0; i < n; i++) {
            if (!part[i].equals(name)) continue;
            if (seen++ == nth) return i;
            if (first < 0) first = i;
        }
        return first;
    }

    /**
     * Where a point is nearest on the parts' surface: {part, its nth of its name, a, b, c}; a point inside a part is put
     * on its nearest face.
     */
    double[] nearest(Vec3 p) {
        double best = Double.MAX_VALUE;
        double[] r = null, pt = new double[3];
        for (int i = 0; i < n; i++) {
            double[] abc = local(i, p.x, p.y, p.z);
            if (abc == null) continue;
            boolean inside = true;
            for (int k = 0; k < 3; k++) {
                if (abc[k] < 0 || abc[k] > 1) inside = false;
                abc[k] = Math.max(0, Math.min(1, abc[k]));
            }
            if (inside) {
                // onto its nearest face (the distance along each edge)
                int o = i * 12, near = 0;
                double d = Double.MAX_VALUE;
                for (int k = 0; k < 3; k++) {
                    double len = Math.sqrt(sq(box[o + 3 + k * 3]) + sq(box[o + 4 + k * 3]) + sq(box[o + 5 + k * 3]));
                    double dk = Math.min(abc[k], 1 - abc[k]) * len;
                    if (dk < d) {
                        d = dk;
                        near = k;
                    }
                }
                abc[near] = abc[near] < 0.5 ? 0 : 1;
            }
            at(i, abc[0], abc[1], abc[2], pt);
            double d = sq(pt[0] - p.x) + sq(pt[1] - p.y) + sq(pt[2] - p.z);
            if (d < best) {
                best = d;
                int nth = 0;
                for (int j = 0; j < i; j++) if (part[j].equals(part[i])) nth++;
                r = new double[] {i, nth, abc[0], abc[1], abc[2]};
            }
        }
        return r;
    }

    // a world point in part i's edges (a, b, c); null if the box is flat
    private double[] local(int i, double x, double y, double z) {
        int o = i * 12;
        double ux = box[o + 3], uy = box[o + 4], uz = box[o + 5], vx = box[o + 6], vy = box[o + 7], vz = box[o + 8];
        double wx = box[o + 9], wy = box[o + 10], wz = box[o + 11];
        double det = ux * (vy * wz - vz * wy) - vx * (uy * wz - uz * wy) + wx * (uy * vz - uz * vy);
        if (Math.abs(det) < 1e-12) return null;
        double px = x - box[o], py = y - box[o + 1], pz = z - box[o + 2];
        // Cramer's rule
        double a = (px * (vy * wz - vz * wy) - vx * (py * wz - pz * wy) + wx * (py * vz - pz * vy)) / det;
        double b = (ux * (py * wz - pz * wy) - px * (uy * wz - uz * wy) + wx * (uy * pz - uz * py)) / det;
        double c = (ux * (vy * pz - vz * py) - vx * (uy * pz - uz * py) + px * (uy * vz - uz * vy)) / det;
        return new double[] {a, b, c};
    }

    private static double sq(double v) {
        return v * v;
    }
}
