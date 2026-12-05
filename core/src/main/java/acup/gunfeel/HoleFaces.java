package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Vector3d;

/** Quad geometry and pixel decisions, over the version's existing objects. */
public final class HoleFaces<Q> {
    public interface Staff<Q> {
        float coordinate(Q quad, int corner, int axis);
        float u(Q quad, int corner);
        float v(Q quad, int corner);
        float u0(Q quad);
        float u1(Q quad);
        float v0(Q quad);
        float v1(Q quad);
        int width(Q quad);
        int height(Q quad);
        boolean transparent(Q quad, int x, int y);
        boolean opaque(Q quad, float u, float v);
        boolean seeThrough(Q quad);
    }

    /** World operations keep the version's objects, including its original mask and no-pixels sentinel. */
    public interface World<L, B, S, Q> extends Staff<Q> {
        int axis(Object face);
        int step(Object face);
        Object[] directions();
        Object face(Object hit);
        B block(Object hit);
        Object location(Object hit);
        Object hit(Object point, Object face, B block, boolean inside);
        double coordinate(Object point, int axis);
        Object point(double x, double y, double z);
        int blockCoordinate(B block, int axis);
        B block(int x, int y, int z);
        B relative(B block, Object face);
        S state(L level, B block);
        boolean hitboxOnly(S state);
        List<Q> quads(L level, B block, Map<B, List<Q>> cache, int axis);
        Object noPixels();
        Object mask(int i, int j, int width, int height, boolean[] solid, double plane);
        Object bounds(L level, B block);
        double bound(Object bounds, boolean max, int axis);
        boolean empty(L level, B block);
        boolean full(S state, L level, B block);
    }

    private final Staff<Q> s;
    public HoleFaces(Staff<Q> staff) { s = staff; }

    private Vector3d vertex(Q q, int i) {
        return new Vector3d(s.coordinate(q, i, 0), s.coordinate(q, i, 1), s.coordinate(q, i, 2));
    }

    public Vector3d normalOf(Q q) {
        Vector3d p0 = vertex(q, 0), p1 = vertex(q, 1), p2 = vertex(q, 2), p3 = vertex(q, 3);
        Vector3d n = new Vector3d(p1).sub(p0).cross(new Vector3d(p2).sub(p0));
        if (n.lengthSquared() < 1e-12) n = new Vector3d(p2).sub(p0).cross(new Vector3d(p3).sub(p0));
        if (n.lengthSquared() < 1e-12) return null;
        return n.normalize();
    }

    // atlas (u, v) of the quad at the point in its plane (block offset off), null = not on it
    public float[] onQuad(Q q, Vector3d pt, int ox, int oy, int oz) {
        for (int t = 0; t < 2; t++) {
            int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
            Vector3d pa = vertex(q, a).add(ox, oy, oz), pb = vertex(q, b).add(ox, oy, oz), pc = vertex(q, c).add(ox, oy, oz);
            Vector3d e0 = new Vector3d(pb).sub(pa), e1 = new Vector3d(pc).sub(pa), e2 = new Vector3d(pt).sub(pa);
            double d00 = e0.dot(e0), d01 = e0.dot(e1), d11 = e1.dot(e1), d20 = e2.dot(e0), d21 = e2.dot(e1);
            double den = d00 * d11 - d01 * d01;
            if (Math.abs(den) < 1e-14) continue;
            double wb = (d11 * d20 - d01 * d21) / den, wc = (d00 * d21 - d01 * d20) / den, wa = 1 - wb - wc;
            if (wa < -1e-4 || wb < -1e-4 || wc < -1e-4) continue;
            float u = (float) (wa * s.u(q, a) + wb * s.u(q, b) + wc * s.u(q, c));
            float vv = (float) (wa * s.v(q, a) + wb * s.v(q, b) + wc * s.v(q, c));
            return new float[] {u, vv};
        }
        return null;
    }

    public List<Vector3d> outline(Q q, int[] off) {
        List<Vector3d> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Vector3d p = vertex(q, i).add(off[0], off[1], off[2]);
            if (out.isEmpty() || out.get(out.size() - 1).distanceSquared(p) > 1e-12) out.add(p);
        }
        if (out.size() > 1 && out.get(0).distanceSquared(out.get(out.size() - 1)) < 1e-12) out.remove(out.size() - 1);
        return out;
    }

    // the quad's pixel at (lu, lv) of the block on the face's two axes: -1 the quad is not there, 0 see-through, 1 shown
    public int sample(Q q, int[] ax, double lu, double lv) {
        double ax0 = s.coordinate(q, 0, ax[0]), ay0 = s.coordinate(q, 0, ax[1]);
        double e1x = s.coordinate(q, 1, ax[0]) - ax0, e1y = s.coordinate(q, 1, ax[1]) - ay0, e2x = s.coordinate(q, 3, ax[0]) - ax0, e2y = s.coordinate(q, 3, ax[1]) - ay0;
        double det = e1x * e2y - e1y * e2x;
        if (Math.abs(det) < 1e-9) return -1;
        double dx = lu - ax0, dy = lv - ay0;
        double a = (dx * e2y - dy * e2x) / det, b = (e1x * dy - e1y * dx) / det;
        if (a < -1e-4 || a > 1 + 1e-4 || b < -1e-4 || b > 1 + 1e-4) return -1;
        float du = s.u1(q) - s.u0(q), dv = s.v1(q) - s.v0(q);
        if (du == 0F || dv == 0F) return 1;
        float tu = s.u(q, 0), tv = s.v(q, 0);
        float u = (float) (tu + a * (s.u(q, 1) - tu) + b * (s.u(q, 3) - tu));
        float v = (float) (tv + a * (s.v(q, 1) - tv) + b * (s.v(q, 3) - tv));
        int px = Math.clamp((int) ((u - s.u0(q)) / du * s.width(q)), 0, s.width(q) - 1);
        int py = Math.clamp((int) ((v - s.v0(q)) / dv * s.height(q)), 0, s.height(q) - 1);
        return s.transparent(q, px, py) ? 0 : 1;
    }

    // Where along the face's axis the block's model shows a pixel at (lu, lv) of the block (0..1 inside the block),
    // NaN = nowhere. Only the model's face nearest to the hit side counts: through a see-through pixel of a cube's
    // front (copper grate) the back face shows, but the hole is not on it.
    public double shows(List<Q> quads, int normal, int step, int[] ax, double lu, double lv) {
        double near = Double.NaN;
        boolean shown = false;
        for (Q q : quads) {
            int px = sample(q, ax, lu, lv);
            if (px < 0) continue;
            double depth = s.coordinate(q, 0, normal);
            // behind the nearest face found so far: hidden by it
            if (!Double.isNaN(near) && (depth - near) * step < -1e-4) continue;
            if (Double.isNaN(near) || (depth - near) * step > 1e-4) {
                near = depth;
                shown = false;
            }
            if (px == 1) shown = true;
        }
        return shown ? near : Double.NaN;
    }

    // Where the bullet's line, entering the block's hitbox at the hit, meets the model's first face inside the block
    // (iron bars: the thin pane behind a thicker hitbox; hit at a slant the two are far apart). null = it meets none,
    // or that face is see-through there.
    public <L, B, S> Object alongRay(L level, Object hit, Object dir, Map<B, List<Q>> cache, World<L, B, S, Q> w) {
        Object face = w.face(hit);
        int[] ax = axes(w.axis(face));
        int normal = w.axis(face);
        int step = w.step(face);
        B pos = w.block(hit);
        Object at = w.location(hit);
        double dn = w.coordinate(dir, normal);
        if (Math.abs(dn) < 1e-6) return at;
        double base = normal == 0 ? w.blockCoordinate(pos, 0) : normal == 1 ? w.blockCoordinate(pos, 1) : w.blockCoordinate(pos, 2);
        double hp = w.coordinate(at, normal) - base;
        List<Q> quads = w.quads(level, pos, cache, w.axis(face));
        // the model's planes from the hit side inward
        java.util.TreeSet<Double> planes = new java.util.TreeSet<>((x, y) -> Double.compare((hp - x) * step, (hp - y) * step));
        for (Q q : quads) {
            double d = s.coordinate(q, 0, normal);
            if ((hp - d) * step >= -1e-4) planes.add(d);
        }
        for (double d : planes) {
            Object p = add(at, scale(dir, (d - hp) / dn, w), w);
            double lu = w.coordinate(p, ax[0]) - (ax[0] == 0 ? w.blockCoordinate(pos, 0) : ax[0] == 1 ? w.blockCoordinate(pos, 1) : w.blockCoordinate(pos, 2));
            double lv = w.coordinate(p, ax[1]) - (ax[1] == 0 ? w.blockCoordinate(pos, 0) : ax[1] == 1 ? w.blockCoordinate(pos, 1) : w.blockCoordinate(pos, 2));
            if (lu < -1e-4 || lu > 1 + 1e-4 || lv < -1e-4 || lv > 1 + 1e-4) return null;
            // the first of the model's faces on the line decides: its pixel shown = the hole is here; see-through =
            // none (the bullet was stopped on the edge of a pixel; a hole on the back face, seen through the front, looks wrong)
            boolean covered = false;
            for (Q q : quads) {
                if (Math.abs(s.coordinate(q, 0, normal) - d) > 1e-4) continue;
                int px = sample(q, ax, lu, lv);
                if (px == 1) return p;
                covered |= px == 0;
            }
            if (covered) return null;
        }
        return null;
    }

    // Which cells of the hole's square show the block's own pixels: the block model's faces along the hit face's axis
    // (any depth inside the block, so the flat pane of iron bars counts) and their textures' alpha. A block drawn
    // without a block model (an NTM machine: its model does not follow the hitbox) shows none.
    public <L, B, S> Object mask(L level, Object hit, float half, double[] rect, World<L, B, S, Q> w) {
        Object face = w.face(hit);
        int[] ax = axes(w.axis(face));
        int normal = w.axis(face);
        double pu = w.coordinate(w.location(hit), ax[0]), pv = w.coordinate(w.location(hit), ax[1]);
        double u0 = Math.max(pu - half, rect[0]), u1 = Math.min(pu + half, rect[1]);
        double v0 = Math.max(pv - half, rect[2]), v1 = Math.min(pv + half, rect[3]);
        if (u0 >= u1 || v0 >= v1) return w.noPixels();
        int i0 = (int) Math.floor(u0 * 16), i1 = (int) Math.ceil(u1 * 16), j0 = (int) Math.floor(v0 * 16), j1 = (int) Math.ceil(v1 * 16);
        int width = i1 - i0, h = j1 - j0;
        boolean[] solid = new boolean[width * h];
        boolean any = false;
        // the hole lies on the shown pixels nearest to the side it was hit from
        double plane = Double.NaN;
        int step = w.step(face);
        Map<B, List<Q>> quads = new HashMap<>();
        int depth = normal == 0 ? w.blockCoordinate(w.block(hit), 0) : normal == 1 ? w.blockCoordinate(w.block(hit), 1) : w.blockCoordinate(w.block(hit), 2);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < width; i++) {
                double cu = (i0 + i + 0.5) / 16.0, cv = (j0 + j + 0.5) / 16.0;
                int[] at = new int[3];
                at[ax[0]] = (int) Math.floor(cu);
                at[ax[1]] = (int) Math.floor(cv);
                at[normal] = depth;
                B bp = w.block(at[0], at[1], at[2]);
                S st = w.state(level, bp);
                boolean s;
                if (w.hitboxOnly(st)) {
                    s = true;
                } else {
                    double d = shows(w.quads(level, bp, quads, w.axis(face)), normal, step, ax, cu - at[ax[0]], cv - at[ax[1]]);
                    s = !Double.isNaN(d);
                    if (s && (Double.isNaN(plane) || (d + depth - plane) * step > 0)) plane = d + depth;
                }
                solid[j * width + i] = s;
                any |= s;
            }
        }
        if (!any) return w.noPixels();
        // never in front of the hit point (the hitbox's face)
        if (!Double.isNaN(plane) && (plane - w.coordinate(w.location(hit), normal)) * step > 0) plane = w.coordinate(w.location(hit), normal);
        return w.mask(i0, j0, width, h, solid, plane);
    }

    // The part of the face a hole may cover: the hit block's hitbox face, carried over onto a neighbour in the same
    // wall (its hitbox has a face in the same plane, not covered by a block in front), so a mark on the seam of two
    // blocks is not cut there: a wall of full blocks, a row of iron bars, scaffolding.
    public <L, B, S> double[] faceRect(L level, B pos, Object face, World<L, B, S, Q> w) {
        int[] ax = axes(w.axis(face));
        int normal = w.axis(face);
        boolean positive = w.step(face) > 0;
        Object box = w.bounds(level, pos);
        double plane = positive ? w.bound(box, true, normal) : w.bound(box, false, normal);
        double[] r = {w.bound(box, false, ax[0]), w.bound(box, true, ax[0]), w.bound(box, false, ax[1]), w.bound(box, true, ax[1])};
        for (Object d : w.directions()) {
            if (w.axis(d) == w.axis(face)) continue;
            int axis = w.axis(d);
            boolean up = w.step(d) > 0;
            int slot = (axis == ax[0] ? 0 : 2) + (up ? 1 : 0);
            // only where this block's face reaches its side of the block
            double edge = up ? Math.ceil(r[slot] - 1e-4) : Math.floor(r[slot] + 1e-4);
            if (Math.abs(r[slot] - edge) > 1e-4) continue;
            B n = w.relative(pos, d);
            if (w.empty(level, n)) continue;
            Object nb = w.bounds(level, n);
            double np = positive ? w.bound(nb, true, normal) : w.bound(nb, false, normal);
            if (Math.abs(np - plane) > 1e-4) continue;
            B front = w.relative(n, face);
            if (w.full(w.state(level, front), level, front)) continue;
            r[slot] = up ? w.bound(nb, true, axis) : w.bound(nb, false, axis);
        }
        return r;
    }

    // the face's two axes: u, v as world axis indices (0 x, 1 y, 2 z)
    public static int[] axes(int axis) {
        return switch (axis) {
            case 0 -> new int[] {2, 1};
            case 1 -> new int[] {0, 2};
            default -> new int[] {0, 1};
        };
    }

    // Vec3 arithmetic in the game's order, deliberately without JOML's fused operations.
    public static <L, B, S, Q> Object scale(Object p, double k, World<L, B, S, Q> w) {
        return w.point(w.coordinate(p, 0) * k, w.coordinate(p, 1) * k, w.coordinate(p, 2) * k);
    }

    public static <L, B, S, Q> Object add(Object p, Object b, World<L, B, S, Q> w) {
        return w.point(w.coordinate(p, 0) + w.coordinate(b, 0), w.coordinate(p, 1) + w.coordinate(b, 1), w.coordinate(p, 2) + w.coordinate(b, 2));
    }

    // a scratch's turn: the angle that lays its texture's forward (u) along the bullet's way; ea, eb = the world
    // directions the texture's a, b grow along
    public static int scratchTurn(double x, double y, double z, Vector3d ea, Vector3d eb) {
        Vector3d d = new Vector3d(x, y, z);
        int deg = (int) Math.round(Math.toDegrees(Math.atan2(d.dot(eb), d.dot(ea))));
        return HoleDecals.SCRATCH_TURN + Math.floorMod(deg, 360);
    }

    public static float scratchSize(float size, int shot) {
        return size * 1.4F * (0.9F + 0.2F * (float) Rng.shot(shot).nextDouble());
    }
}
