package acup.gunfeel.fire;

import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import acup.gunfeel.ModelBox;
import acup.gunfeel.ModelHits;
import acup.gunfeel.ModelMesh;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * FireBody as it was on 26.2 (its parts from an Entity, nearest of a Vec3): FireBodyCoreTest's reference.
 *
 * A body's parts as it is drawn, for the fire on it (the owner 11-19: fire on a mob follows its head, arms, legs and
 * body, not its hitbox): the model hitboxes' capture read as it is ({@link ModelHits#worldBoxes}, every frame's pose
 * of the model drawn, in the world), each part a box of a corner and three edges. A burning body's cubes are born on
 * the parts' faces (by their area, none off a face looking down); a lump of burning fuel sits on a part, at a place in
 * its edges, and goes where the part goes. None ({@link #of} null) when there is no pose (a model not caught, a body
 * past the capture's 96 blocks, model hitboxes off, its first frame): the hitbox then, as before.
 * <p>
 * A part drawn from a mesh (NTM's OBJ mobs) is its mesh's bounds within its box.
 * <p>
 * The burning body's cubes are born evenly over its outer skin ({@link #even}): NTM's detailed models are many small
 * parts, within and over each other, so by the parts' faces' area alone a place with many of them burnt as a fountain
 * and the faces within the body burnt too (the owner 11-19: evenly all over). Its skin: points on the parts' faces by
 * their area, none within another part, put into cells of an eighth of a block, as many cubes born in each cell as in
 * any other. Made again each second as the pose moves (one body a frame), kept in the parts' own edges between.
 */
final class FireBodyOld {
    /** A face looking down more than this (its normal's y) gets no fire: cubes would be born into the ground or the body. */
    private static final double DOWN = -0.7;

    final int n;
    /** Per part: corner, u, v, w (12). */
    final double[] box;
    final String[] part;
    /** The faces' areas summed so far, 6 a part: 0/1 the faces across u (at 0, at 1), 2/3 across v, 4/5 across w. */
    private final double[] sum;
    /** Per part its bounds in the world (3 numbers each): a quick test before {@link #within}. */
    private final double[] lo, hi;

    private FireBodyOld(List<ModelBox> boxes) {
        n = boxes.size();
        box = new double[n * 12];
        lo = new double[n * 3];
        hi = new double[n * 3];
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
            for (int k = 0; k < 3; k++) {
                double l = box[i * 12 + k], h = l;
                for (int e = 0; e < 3; e++) {
                    double d = box[i * 12 + 3 + e * 3 + k];
                    if (d < 0) l += d;
                    else h += d;
                }
                lo[i * 3 + k] = l;
                hi[i * 3 + k] = h;
            }
        }
    }

    // whether a world point is within part q, its bounds tested first
    private boolean inPart(int q, double x, double y, double z) {
        int o = q * 3;
        if (x < lo[o] || x > hi[o] || y < lo[o + 1] || y > hi[o + 1] || z < lo[o + 2] || z > hi[o + 2]) return false;
        return within(q, x, y, z);
    }

    /** The body's parts now; null when there is no pose. */
    static FireBodyOld of(Entity e) {
        return of(ModelHits.worldBoxes(e));
    }

    /** A body of these parts (in the world); null when there are none or they have no faces. */
    static FireBodyOld of(List<ModelBox> boxes) {
        if (boxes.isEmpty()) return null;
        FireBodyOld b = new FireBodyOld(boxes);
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

    // ---------------------------------------------------------------- its outer skin, evenly

    /** Points a skin is made of, at most and at least: three a cell of its faces' area, within these. */
    private static final int MOST = 1500, LEAST = 300;
    /** The skin's cells a block (an eighth of a block each). */
    private static final double CELL = 8;
    /** Ticks a skin is kept before it is made again. */
    private static final int KEEP = 20;
    /** Out of a face this far: a point there within another part is within the body. */
    private static final double OUT = 0.02;

    // a body's skin: its points (a part, a face, two places along the face's edges), by cell (cell c's from start[c] to
    // start[c + 1])
    private static final class Skin {
        int parts, cells;
        long built, used;
        int[] part, start;
        byte[] face;
        float[] a, b;
    }

    private static final Int2ObjectOpenHashMap<Skin> SKINS = new Int2ObjectOpenHashMap<>();
    private static boolean madeThisFrame;
    private static long swept;

    /** A new frame (one skin made a frame at most); the skins of bodies no longer burning let go now and then. */
    static void frame(long now) {
        madeThisFrame = false;
        if (now - swept < 100 && now >= swept) return;
        swept = now;
        SKINS.values().removeIf(k -> now - k.used > 100 || now < k.used);
    }

    static void clearSkins() {
        SKINS.clear();
    }

    /**
     * A point on body {@code id}'s outer skin, each cell of it as likely as any other, jittered within half a cell
     * along its face: {@code out} x, y, z, nx, ny, nz. False while it has no skin yet: {@link #sample} then.
     */
    boolean even(int id, long now, FireRng r, double[] out) {
        Skin s = SKINS.get(id);
        if ((s == null || s.parts != n || now - s.built >= KEEP || now < s.built) && !madeThisFrame) {
            madeThisFrame = true;
            SKINS.put(id, s = skin(id, now));
        }
        if (s == null || s.parts != n || s.cells == 0) return false;
        s.used = now;
        int c = Math.min(s.cells - 1, (int) (r.next() * s.cells)), from = s.start[c], to = s.start[c + 1];
        int k = from + Math.min(to - from - 1, (int) (r.next() * (to - from)));
        int i = s.part[k], f = s.face[k], axis = f >> 1, o = i * 12;
        double lp = edge(o + 3 + ((axis + 1) % 3) * 3), lq = edge(o + 3 + ((axis + 2) % 3) * 3);
        double u = s.a[k] + (r.next() - 0.5) / (CELL * Math.max(lp, 1e-3)), v = s.b[k] + (r.next() - 0.5) / (CELL * Math.max(lq, 1e-3));
        onFace(i, f, Math.max(0, Math.min(1, u)), Math.max(0, Math.min(1, v)), out);
        // jittered under another part: the skin's own point
        double x = out[0] + out[3] * OUT, y = out[1] + out[4] * OUT, z = out[2] + out[5] * OUT;
        for (int q = 0; q < n; q++) if (q != i && inPart(q, x, y, z)) {
            onFace(i, f, s.a[k], s.b[k], out);
            break;
        }
        return true;
    }

    // the skin of this pose: points by the faces' area, those just out of a face within another part left out, by cell
    private Skin skin(int id, long now) {
        Skin s = new Skin();
        s.parts = n;
        s.built = now;
        s.used = now;
        double total = total();
        int m = (int) Math.max(LEAST, Math.min(MOST, total * CELL * CELL * 3));
        int[] part = new int[m];
        byte[] face = new byte[m];
        float[] a = new float[m], b = new float[m];
        long[] order = new long[m];
        double[] pt = new double[6];
        FireRng r = new FireRng(id * 0x9E3779B97F4A7C15L + 7);
        long bx = (long) Math.floor(box[0] * CELL), by = (long) Math.floor(box[1] * CELL), bz = (long) Math.floor(box[2] * CELL);
        int kept = 0;
        for (int j = 0; j < m; j++) {
            int k = Arrays.binarySearch(sum, r.next() * total);
            if (k < 0) k = -k - 1;
            if (k >= sum.length) k = sum.length - 1;
            int i = k / 6, f = k % 6;
            float u = r.next(), v = r.next();
            onFace(i, f, u, v, pt);
            double x = pt[0] + pt[3] * OUT, y = pt[1] + pt[4] * OUT, z = pt[2] + pt[5] * OUT;
            boolean in = false;
            for (int q = 0; q < n && !in; q++) in = q != i && inPart(q, x, y, z);
            if (in) continue;
            long cx = (long) Math.floor(pt[0] * CELL) - bx + 0x8000, cy = (long) Math.floor(pt[1] * CELL) - by + 0x8000, cz = (long) Math.floor(pt[2] * CELL) - bz + 0x8000;
            part[kept] = i;
            face[kept] = (byte) f;
            a[kept] = u;
            b[kept] = v;
            order[kept] = ((cx & 0xFFFF) << 32 | (cy & 0xFFFF) << 16 | (cz & 0xFFFF)) << 11 | kept;
            kept++;
        }
        Arrays.sort(order, 0, kept);
        s.part = new int[kept];
        s.face = new byte[kept];
        s.a = new float[kept];
        s.b = new float[kept];
        int[] start = new int[kept + 1];
        long cell = -1;
        for (int j = 0; j < kept; j++) {
            int from = (int) (order[j] & 0x7FF);
            s.part[j] = part[from];
            s.face[j] = face[from];
            s.a[j] = a[from];
            s.b[j] = b[from];
            if (order[j] >>> 11 != cell) {
                cell = order[j] >>> 11;
                start[s.cells++] = j;
            }
        }
        start[s.cells] = kept;
        s.start = start;
        return s;
    }

    // part i's face f's point at u, v along its two edges and its way out: out x, y, z, nx, ny, nz
    private void onFace(int i, int f, double u, double v, double[] out) {
        int axis = f >> 1, o = i * 12;
        double c0 = 0, c1 = 0, c2 = 0;
        double side = f & 1;
        switch (axis) {
            case 0 -> {
                c0 = side;
                c1 = u;
                c2 = v;
            }
            case 1 -> {
                c1 = side;
                c2 = u;
                c0 = v;
            }
            default -> {
                c2 = side;
                c0 = u;
                c1 = v;
            }
        }
        for (int k = 0; k < 3; k++) out[k] = box[o + k] + c0 * box[o + 3 + k] + c1 * box[o + 6 + k] + c2 * box[o + 9 + k];
        int p = 3 + ((axis + 1) % 3) * 3, q = 3 + ((axis + 2) % 3) * 3, a = 3 + axis * 3;
        double cx = box[o + p + 1] * box[o + q + 2] - box[o + p + 2] * box[o + q + 1];
        double cy = box[o + p + 2] * box[o + q] - box[o + p] * box[o + q + 2];
        double cz = box[o + p] * box[o + q + 1] - box[o + p + 1] * box[o + q];
        double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
        if (len < 1e-12) {
            out[3] = 0;
            out[4] = 1;
            out[5] = 0;
            return;
        }
        double sd = (cx * box[o + a] + cy * box[o + a + 1] + cz * box[o + a + 2]) >= 0 ? 1 : -1;
        if ((f & 1) == 0) sd = -sd;
        out[3] = cx / len * sd;
        out[4] = cy / len * sd;
        out[5] = cz / len * sd;
    }

    // an edge's length (its three numbers from o)
    private double edge(int o) {
        return Math.sqrt(sq(box[o]) + sq(box[o + 1]) + sq(box[o + 2]));
    }

    // whether a world point is within part i (more than a hair in from its faces); a flat part has nothing within
    private boolean within(int i, double x, double y, double z) {
        int o = i * 12;
        double ux = box[o + 3], uy = box[o + 4], uz = box[o + 5], vx = box[o + 6], vy = box[o + 7], vz = box[o + 8];
        double wx = box[o + 9], wy = box[o + 10], wz = box[o + 11];
        double det = ux * (vy * wz - vz * wy) - vx * (uy * wz - uz * wy) + wx * (uy * vz - uz * vy);
        if (Math.abs(det) < 1e-12) return false;
        double px = x - box[o], py = y - box[o + 1], pz = z - box[o + 2];
        double a = (px * (vy * wz - vz * wy) - vx * (py * wz - pz * wy) + wx * (py * vz - pz * vy)) / det;
        if (a <= 1e-4 || a >= 1 - 1e-4) return false;
        double b = (ux * (py * wz - pz * wy) - px * (uy * wz - uz * wy) + wx * (uy * pz - uz * py)) / det;
        if (b <= 1e-4 || b >= 1 - 1e-4) return false;
        double c = (ux * (vy * pz - vz * py) - vx * (uy * pz - uz * py) + px * (uy * vz - uz * vy)) / det;
        return c > 1e-4 && c < 1 - 1e-4;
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
