package acup.gunfeel.fire;

import acup.gunfeel.Vec3d;

/**
 * The flamethrowers' stream as the server hurts with it (the owner 2026-11-20: «урон должен соответствовать там, где
 * струя»; the plan accepted 12-12): a mob is hit when the stream seen touches its box, and always then. The stream's
 * axis is NTM's bullet itself, its spread taken off (FireStreamWidth: FireFlight from where NTM lets it out, on the
 * aim); across it the stream's edge {@link FireStreamWidth#halfAxes} sideways and up, an ellipse, and the half of the
 * drops' cube. A tick's way of the axis is cut in slices {@link #STEP} apart: each slice's plane across the way meets
 * the box in a polygon, and its nearest point to the axis, by the ellipse's measure ({@code ρ}: 0 on the axis, 1 on
 * the edge), is where the stream touches the box. The blocks between the axis and that point are the game's to test.
 */
public final class FireTube {
    private FireTube() {
    }

    /** Slices of a tick's way, blocks apart at most. */
    static final double STEP = 0.05;
    /** The drops' core cube's half (a 1/16 block cube): the stream's edge is this much wider than its drops' places. */
    public static final double CUBE = 1.0 / 32.0;
    /**
     * How much the centre burns more than the edge (the owner 2026-11-20, «центр струи жёг сильнее, и это поощряло
     * хороший aim»; 0.6 the start the coordinator took 12-12, for the owner to try in the game): a hit's share
     * {@link #M0}·(1 − CENTRE·ρ²).
     */
    public static final double CENTRE = 0.6;
    /** The share's scale: its mean over the stream's cross-section (an even disk, E[ρ²] = 1/2) is 1. */
    public static final double M0 = 1.0 / (1.0 - CENTRE / 2.0);

    /** A hit's share of the pair's at {@code rho} off the axis (0..1): {@link #M0} at the centre, falling to the edge. */
    public static double share(double rho) {
        double r = Math.max(0.0, Math.min(1.0, rho));
        return M0 * (1.0 - CENTRE * r * r);
    }

    /**
     * The stream's half axes {sideways, up} {@code d} blocks out: its drops' edge and their cube's half, or the flame
     * shell's edge round it where that is wider (at the nozzle: alpha's FireStreamWidth.shellEdgeOfCode; the code's numbers, not F10's).
     */
    public static double[] radius(int fuel, boolean topaz, double d) {
        d = Math.max(0.0, d);
        double[] r = FireStreamWidth.halfAxesOfCode(fuel, topaz, d);
        double shell = FireStreamWidth.shellEdgeOfCode(fuel, d);
        return new double[] {Math.max(r[0] + CUBE, shell), Math.max(r[1] + CUBE, shell)};
    }

    /**
     * Where the stream touches a box: {@code rho} off the axis (0..1), the point of the axis' slice
     * ({@code along}: its blocks from the tick's start) and the box's point it touches.
     */
    public record Touch(double rho, double along, Vec3d onAxis, Vec3d onBox) {
    }

    /**
     * The touch of the tick's way {@code a}→{@code b} with the box (min..max), the stream {@code ru} wide sideways and
     * {@code rw} up there (half axes), or null. The slice nearest the axis wins; of two as near, the first.
     */
    public static Touch touch(Vec3d a, Vec3d b, double ru, double rw, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double fx = b.x() - a.x(), fy = b.y() - a.y(), fz = b.z() - a.z(), len = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (len < 1e-9 || !(ru > 0) || !(rw > 0)) return null;
        // quick out: the box farther from the way than the widest edge
        double reach = Math.max(ru, rw);
        if (minX > Math.max(a.x(), b.x()) + reach || maxX < Math.min(a.x(), b.x()) - reach || minY > Math.max(a.y(), b.y()) + reach
                || maxY < Math.min(a.y(), b.y()) - reach || minZ > Math.max(a.z(), b.z()) + reach || maxZ < Math.min(a.z(), b.z()) - reach) return null;
        fx /= len;
        fy /= len;
        fz /= len;
        // across the way: u sideways (level), w up (FireStreamDrops.place's frame)
        double ux = fz, uz = -fx, ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double wx = fy * uz, wy = fz * ux - fx * uz, wz = -fy * ux;
        int n = Math.max(1, (int) Math.ceil(len / STEP));
        double[] px = new double[12], py = new double[12];
        Touch best = null;
        for (int i = 0; i <= n; i++) {
            double s = len * i / n, cx = a.x() + fx * s, cy = a.y() + fy * s, cz = a.z() + fz * s;
            // the box's corners against the plane through c across the way: their edges crossing it, in the slice's
            // own frame (u/ru, w/rw)
            int k = section(cx, cy, cz, fx, fy, fz, ux, uz, wx, wy, wz, ru, rw, minX, minY, minZ, maxX, maxY, maxZ, px, py);
            if (k == 0) continue;
            double[] near = nearest(px, py, k);
            double rho = Math.sqrt(near[0] * near[0] + near[1] * near[1]);
            if (rho > 1.0 || best != null && rho >= best.rho()) continue;
            double ou = near[0] * ru, ow = near[1] * rw;
            Vec3d on = new Vec3d(cx + ux * ou + wx * ow, cy + wy * ow, cz + uz * ou + wz * ow);
            best = new Touch(rho, s, new Vec3d(cx, cy, cz), on);
            if (rho == 0.0) break;
        }
        return best;
    }

    // the box's section by the plane through c across f: its points (u/ru, w/rw), sorted round their centre; their count
    private static int section(double cx, double cy, double cz, double fx, double fy, double fz, double ux, double uz, double wx, double wy, double wz,
            double ru, double rw, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double[] px, double[] py) {
        int k = 0;
        double[] xs = {minX, maxX}, ys = {minY, maxY}, zs = {minZ, maxZ};
        // the 12 edges: along x, y and z
        for (int e = 0; e < 12; e++) {
            int axis = e / 4, i = e & 1, j = (e >> 1) & 1;
            double x0, y0, z0, x1, y1, z1;
            if (axis == 0) {
                x0 = minX; x1 = maxX; y0 = y1 = ys[i]; z0 = z1 = zs[j];
            } else if (axis == 1) {
                y0 = minY; y1 = maxY; x0 = x1 = xs[i]; z0 = z1 = zs[j];
            } else {
                z0 = minZ; z1 = maxZ; x0 = x1 = xs[i]; y0 = y1 = ys[j];
            }
            double d0 = (x0 - cx) * fx + (y0 - cy) * fy + (z0 - cz) * fz, d1 = (x1 - cx) * fx + (y1 - cy) * fy + (z1 - cz) * fz;
            if (d0 > 0 == d1 > 0 && d0 != 0 && d1 != 0) continue;
            double t = d0 == d1 ? 0 : d0 / (d0 - d1);
            if (t < 0 || t > 1) continue;
            double x = x0 + (x1 - x0) * t - cx, y = y0 + (y1 - y0) * t - cy, z = z0 + (z1 - z0) * t - cz;
            px[k] = (x * ux + z * uz) / ru;
            py[k] = (x * wx + y * wy + z * wz) / rw;
            k++;
        }
        if (k == 0) return 0;
        double mx = 0, my = 0;
        for (int i = 0; i < k; i++) {
            mx += px[i];
            my += py[i];
        }
        mx /= k;
        my /= k;
        // round their centre (a convex polygon's points: the box's section is convex)
        for (int i = 1; i < k; i++) {
            double ax = px[i], ay = py[i], ang = Math.atan2(ay - my, ax - mx);
            int j = i - 1;
            while (j >= 0 && Math.atan2(py[j] - my, px[j] - mx) > ang) {
                px[j + 1] = px[j];
                py[j + 1] = py[j];
                j--;
            }
            px[j + 1] = ax;
            py[j + 1] = ay;
        }
        return k;
    }

    // the polygon's point nearest the origin (the origin itself inside it)
    private static double[] nearest(double[] px, double[] py, int k) {
        if (k == 1) return new double[] {px[0], py[0]};
        boolean inside = k >= 3;
        double bx = 0, by = 0, bd = Double.MAX_VALUE;
        for (int i = 0; i < k; i++) {
            int j = (i + 1) % k;
            double ax = px[i], ay = py[i], ex = px[j] - ax, ey = py[j] - ay;
            // counter-clockwise: the origin to the left of every edge is inside
            if (ex * (0 - ay) - ey * (0 - ax) < -1e-12) inside = false;
            double l = ex * ex + ey * ey, t = l < 1e-18 ? 0 : Math.max(0, Math.min(1, -(ax * ex + ay * ey) / l));
            double qx = ax + ex * t, qy = ay + ey * t, d = qx * qx + qy * qy;
            if (d < bd) {
                bd = d;
                bx = qx;
                by = qy;
            }
        }
        return inside ? new double[] {0, 0} : new double[] {bx, by};
    }
}
