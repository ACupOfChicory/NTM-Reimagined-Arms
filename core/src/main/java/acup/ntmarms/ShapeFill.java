package acup.ntmarms;

import java.util.*;

// Cells of block models, with the version supplying their sprites and faces.
final class ShapeFill {
    private ShapeFill() {}
    record Quad(float[] p, float[] u, float[] v, Object sprite) {}
    interface Pixels {
        boolean opaque(Object sprite, float u, float v);
        ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass);
    }
    static long[] cells(List<Quad> quads, List<double[]> boxes, Pixels pixels) {
        long[] bits = new long[65];
        if (shell(boxes, quads)) bits[64] = 1L;
        List<ModelSurfaceBase.Face> faces = fill(bits, quads, pixels);
        return ShapeCells.shell(bits) ? bits : ModelSurfaceBase.attach(bits, faces);
    }

    /** What more is asked of the pixels of a block nobody listed (drawn). */
    interface Drawn extends Pixels {
        /** the face, with these corners on its sprite, has pixels one sees through: a gap's or a window's */
        boolean clear(Object sprite, float[] u, float[] v);
        /** the sprite's clear pixels are glass, some or all of them */
        boolean window(Object sprite);
    }

    // past this a model is left to its hitbox: a bullet's way asks every face
    static final int MOST_FACES = 8192;

    /**
     * The shape of a block as its model shows it: every face with its pixels, a window's pane as a face of its own, each
     * cut down to the block. Null: the hitbox says it already (a closed box without a clear pixel, nothing sticking out
     * of it: planks, stairs), or nothing of the model shows in the block.
     */
    static long[] drawn(List<Quad> quads, List<double[]> boxes, Drawn pixels) {
        if (quads.isEmpty() || quads.size() * 2 > MOST_FACES) return null;
        boolean open = false;
        for (Quad q : quads) if (pixels.clear(q.sprite(), q.u(), q.v())) {
            open = true;
            break;
        }
        if (!open && shell(boxes, quads) && within(boxes, quads)) return null;
        long[] bits = new long[65];
        List<ModelSurfaceBase.Face> faces = new ArrayList<>();
        for (ModelSurfaceBase.Face f : fill(bits, quads, pixels)) crop(f, faces);
        if (open) for (Quad q : quads) {
            if (!pixels.window(q.sprite()) || !pixels.clear(q.sprite(), q.u(), q.v())) continue;
            for (int t = 0; t < 2; t++) crop(triangle(q, t, pixels, true), faces);
        }
        return faces.isEmpty() ? null : ModelSurfaceBase.attach(bits, faces);
    }

    /**
     * The block is drawn with something {@code beside} its neighbours that it has not {@code alone}: it joins them, and its
     * shape alone would let bullets through what one sees. Faces it leaves out there, hidden by the neighbours, are none.
     */
    static boolean joins(List<Quad> alone, List<Quad> beside) {
        Set<List<Float>> known = new HashSet<>();
        for (Quad q : alone) known.add(corners(q));
        for (Quad q : beside) if (!known.contains(corners(q))) return true;
        return false;
    }

    // the face's corners with their places on the sprite, rounded: -0 is 0
    private static List<Float> corners(Quad q) {
        List<Float> out = new ArrayList<>(20);
        for (float[] a : new float[][] {q.p(), q.u(), q.v()}) for (float f : a) out.add(Math.round(f * 65536F) / 65536F + 0F);
        return out;
    }

    // every corner of the model lies in one of the boxes, or no more than a trim's thickness out of it: a lectern's desk
    // and a sloping roof reach far out of theirs
    private static boolean within(List<double[]> boxes, List<Quad> quads) {
        final double out = 0.02;
        for (Quad q : quads) for (int i = 0; i < 4; i++) {
            boolean in = false;
            for (double[] b : boxes) {
                in = true;
                for (int axis = 0; axis < 3; axis++) in &= q.p()[i * 3 + axis] >= b[axis] - out && q.p()[i * 3 + axis] <= b[axis + 3] + out;
                if (in) break;
            }
            if (!in) return false;
        }
        return true;
    }

    private static void crop(ModelSurfaceBase.Face face, List<ModelSurfaceBase.Face> into) {
        ModelSurfaceBase.Face in = ModelSurfaceBase.crop(face);
        if (in != null) into.add(in);
    }

    // one of a face's two triangles, with its pixels
    private static ModelSurfaceBase.Face triangle(Quad q, int t, Pixels pixels, boolean glass) {
        int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
        double[] p = {q.p()[0], q.p()[1], q.p()[2], q.p()[b*3], q.p()[b*3+1], q.p()[b*3+2], q.p()[c*3], q.p()[c*3+1], q.p()[c*3+2]};
        return pixels.surface(p, new float[] {q.u()[a], q.u()[b], q.u()[c]}, new float[] {q.v()[a], q.v()[b], q.v()[c]}, q.sprite(), glass);
    }

    // the cells the faces' shown pixels lie in, and the faces themselves
    private static List<ModelSurfaceBase.Face> fill(long[] bits, List<Quad> quads, Pixels pixels) {
        // the planes faces lie in: a face with a twin facing the other way in its plane is one side of a
        // double-sided plane (a chain's, a ladder's), which is not pushed behind (it would come out two cells thick)
        java.util.Set<String> planes = new java.util.HashSet<>();
        for (Quad q : quads) {
            String k = planeKey(q.p(), false);
            if (k != null) planes.add(k);
        }
        List<ModelSurfaceBase.Face> faces = new ArrayList<>();
        for (Quad q : quads) {
            String twin = planeKey(q.p(), true);
            boolean behind = twin == null || !planes.contains(twin);
            for (int t = 0; t < 2; t++) {
                int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
                float[] u = {q.u()[a], q.u()[b], q.u()[c]};
                float[] v = {q.v()[a], q.v()[b], q.v()[c]};
                Object sprite = q.sprite();
                double[] p = {q.p()[a*3+0], q.p()[a*3+1], q.p()[a*3+2], q.p()[b*3+0], q.p()[b*3+1], q.p()[b*3+2], q.p()[c*3+0], q.p()[c*3+1], q.p()[c*3+2]};
                faces.add(pixels.surface(p, u, v, sprite, false));
                fill(bits, p, behind,
                        (wa, wb, wc) -> pixels.opaque(sprite, (float) (wa * u[0] + wb * u[1] + wc * u[2]), (float) (wa * v[0] + wb * v[1] + wc * v[2])));
            }
        }
        return faces;
    }

    interface PixelShown {
        boolean at(double wa, double wb, double wc);
    }

    // The cells a triangle (p = a, b, c as x, y, z) covers with shown pixels. A face or an edge lying on a cell
    // border (a pole's side at 2/16, the edge of a diagonal brace there) goes into the cell of the part it bounds,
    // not the empty one beside it: each point is taken a hair towards the triangle's middle, and (behind) a hair
    // behind the face (its normal points out).
    static void fill(long[] bits, double[] p, boolean behind, PixelShown shown) {
        double ux = p[3] - p[0], uy = p[4] - p[1], uz = p[5] - p[2];
        double vx = p[6] - p[0], vy = p[7] - p[1], vz = p[8] - p[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double back = behind && nl > 1e-9 ? 1e-3 / nl : 0;
        nx *= back; ny *= back; nz *= back;
        double mx = grid((p[0] + p[3] + p[6]) / 3), my = grid((p[1] + p[4] + p[7]) / 3), mz = grid((p[2] + p[5] + p[8]) / 3);
        double edge = Math.max(Math.sqrt(ux * ux + uy * uy + uz * uz), Math.max(Math.sqrt(vx * vx + vy * vy + vz * vz),
                Math.sqrt((p[6] - p[3]) * (p[6] - p[3]) + (p[7] - p[4]) * (p[7] - p[4]) + (p[8] - p[5]) * (p[8] - p[5]))));
        int n = Math.max(2, (int) Math.ceil(edge * 64));
        final double in = 2e-3;
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n - i; j++) {
                double wa = (double) i / n, wb = (double) j / n, wc = 1 - wa - wb;
                if (!shown.at(wa, wb, wc)) continue;
                double x = grid(wa * p[0] + wb * p[3] + wc * p[6]), y = grid(wa * p[1] + wb * p[4] + wc * p[7]),
                        z = grid(wa * p[2] + wb * p[5] + wc * p[8]);
                x += (mx - x) * in - nx;
                y += (my - y) * in - ny;
                z += (mz - z) * in - nz;
                int cx = (int) Math.floor(x * 16), cy = (int) Math.floor(y * 16), cz = (int) Math.floor(z * 16);
                if (x >= 1.0 && x < 1.0 + 3e-3) cx = 15;
                if (y >= 1.0 && y < 1.0 + 3e-3) cy = 15;
                if (z >= 1.0 && z < 1.0 + 3e-3) cz = 15;
                if (x < 0 && x > -3e-3) cx = 0;
                if (y < 0 && y > -3e-3) cy = 0;
                if (z < 0 && z > -3e-3) cz = 0;
                if (cx < 0 || cx > 15 || cy < 0 || cy > 15 || cz < 0 || cz > 15) continue;
                int k = cx + 16 * (cy + 16 * cz);
                bits[k >> 6] |= 1L << (k & 63);
            }
        }
    }

    // a coordinate a rounding error off a cell border (a plane at 0.5 summed from its corners) put on it
    static double grid(double c) {
        double g = Math.rint(c * 16) / 16;
        return Math.abs(c - g) < 1e-6 ? g : c;
    }

    // the face's plane as text (its normal and distance, rounded), or the plane of a face turned the other way in it
    static String planeKey(float[] q, boolean flipped) {
        double ux = q[3] - q[0], uy = q[4] - q[1], uz = q[5] - q[2], vx = q[6] - q[0], vy = q[7] - q[1], vz = q[8] - q[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-9) return null;
        double f = flipped ? -1 : 1;
        nx *= f / nl; ny *= f / nl; nz *= f / nl;
        double d = nx * q[0] + ny * q[1] + nz * q[2];
        return Math.round(nx * 500) + " " + Math.round(ny * 500) + " " + Math.round(nz * 500) + " " + Math.round(d * 2000);
    }

    // The model's faces (shown pixels or not) cover every face of the block's hitbox: a closed box such as a door,
    // a trapdoor, a lantern or copper grate, entered only through its outer faces. Not: iron bars, a ladder, chains,
    // scaffold poles, whose model lies inside the hitbox.
    static boolean shell(List<double[]> boxes, List<Quad> quads) {
        if (boxes.isEmpty()) return false;
        int points = 0, covered = 0;
        for (var b : boxes) {
            double[] lo = {b[0], b[1], b[2]}, hi = {b[3], b[4], b[5]};
            for (int ax = 0; ax < 3; ax++) {
                int a1 = (ax + 1) % 3, a2 = (ax + 2) % 3;
                for (double plane : new double[] {lo[ax], hi[ax]}) {
                    int facePoints = 0, faceCovered = 0;
                    for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
                        double[] p = new double[3];
                        p[ax] = plane;
                        p[a1] = lo[a1] + (hi[a1] - lo[a1]) * (i + 0.5) / 4;
                        p[a2] = lo[a2] + (hi[a2] - lo[a2]) * (j + 0.5) / 4;
                        // a face shared with another of the boxes is inside the hitbox
                        if (inOther(boxes, b, p, ax)) continue;
                        facePoints++;
                        if (onAnyQuad(quads, p, ax)) faceCovered++;
                    }
                    // a bare face on the block's edge is a seam to the other half
                    // (door halves have no face where they meet)
                    boolean edge = Math.abs(plane) < 1e-4 || Math.abs(plane - 1) < 1e-4;
                    if (edge && faceCovered == 0) continue;
                    points += facePoints;
                    covered += faceCovered;
                }
            }
        }
        return points > 0 && covered >= points * 0.95;
    }

    private static boolean inOther(List<double[]> boxes, double[] self, double[] p, int ax) {
        for (var o : boxes) {
            if (o == self) continue;
            double[] lo = {o[0], o[1], o[2]}, hi = {o[3], o[4], o[5]};
            boolean in = true;
            for (int i = 0; i < 3; i++) in &= p[i] >= lo[i] - 1e-4 && p[i] <= hi[i] + 1e-4;
            if (in) return true;
        }
        return false;
    }

    // an axis-aligned quad of the model lies in that plane over the point
    private static boolean onAnyQuad(List<Quad> quads, double[] p, int ax) {
        for (Quad q : quads) {
            double[] mn = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, mx = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            for (int k = 0; k < 4; k++) {
                double[] c = {q.p()[k*3], q.p()[k*3+1], q.p()[k*3+2]};
                for (int i = 0; i < 3; i++) {
                    mn[i] = Math.min(mn[i], c[i]);
                    mx[i] = Math.max(mx[i], c[i]);
                }
            }
            if (mx[ax] - mn[ax] > 1e-4 || Math.abs(mn[ax] - p[ax]) > 1e-3) continue;
            boolean in = true;
            for (int i = 0; i < 3; i++) if (i != ax) in &= p[i] >= mn[i] - 1e-4 && p[i] <= mx[i] + 1e-4;
            if (in) return true;
        }
        return false;
    }

}

