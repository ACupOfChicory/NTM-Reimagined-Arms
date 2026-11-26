package acup.gunfeel;

import static acup.gunfeel.HolePieces.box2;
import static acup.gunfeel.HolePieces.cut;

import acup.gunfeel.HolePieces.Group;
import acup.gunfeel.HolePieces.Piece;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

// A bullet hole's pieces hidden and shaded by the triangles near it (26.2's Tracers.drawnHole, moved word for word): a
// piece under a ledge is hidden, one on another block only where a straight line from the blast reaches it, its
// shadow's edge soft. The triangles come in a TriGrid over the version's own triangle type
public final class HoleShade {
    private static final int ALPHA = HolePieces.ALPHA;

    private HoleShade() {
    }

    // a shown pixel of another triangle lies on the straight line from this point of the piece to the hit
    static <T extends MeshTri> T blocker(TriGrid<T> grid, Piece<T> self, double[] at, Vector3d blast) {
        Vector3d from = new Vector3d(at[2], at[3], at[4]).fma(1e-3, self.tn());
        Vector3d d = new Vector3d(blast).sub(from);
        double len = d.length();
        if (len < 1e-4) return null;
        d.div(len);
        return grid.first(from, blast, o -> {
            if (o == self.tri()) return false;
            double k = o.cross(from, d);
            if (Double.isNaN(k) || k <= 1e-4 || k >= len - 1e-4) return false;
            double[] w = o.weights(new Vector3d(d).mul(k).add(from), 1e-6);
            return w != null && o.opaqueAt(w);
        });
    }

    // the centre and eight points on a circle of radius r round it, in the plane across n
    public static List<Vector3d> blastPoints(Vector3d c, Vector3d n, double r) {
        Vector3d a = Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        Vector3d t1 = new Vector3d(n).cross(a).normalize(), t2 = new Vector3d(n).cross(t1).normalize();
        List<Vector3d> out = new ArrayList<>(9);
        out.add(new Vector3d(c));
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4;
            out.add(new Vector3d(c).fma(r * Math.cos(ang), t1).fma(r * Math.sin(ang), t2));
        }
        return out;
    }

    // how much of the blast reaches a point: the share of the blast's points with a clear line to it, eased
    static <T extends MeshTri> double reach(TriGrid<T> near, Piece<T> self, double[] v, List<Vector3d> blasts, Map<List<Long>, Double> lit) {
        List<Long> key = List.of(Math.round(v[2] * 1e5), Math.round(v[3] * 1e5), Math.round(v[4] * 1e5));
        Double got = lit.get(key);
        if (got != null) return got;
        int clear = 0;
        for (Vector3d b : blasts) if (blocker(near, self, v, b) == null) clear++;
        double x = (double) clear / blasts.size();
        double a = x * x * (3 - 2 * x);
        lit.put(key, a);
        return a;
    }

    // a polygon of a hole on another block, shaded by what stands between it and the blast: whole where it is all
    // reached, nothing where none of it is, else cells of 1/16 block (on the hole's u, v) with their vertices' share
    // as alpha, so the shadow's edge fades
    public static <T extends MeshTri> void shade(TriGrid<T> near, Piece<T> self, List<double[]> poly, List<Vector3d> blasts, Map<List<Long>, Double> lit,
            List<List<double[]>> out) {
        // only what can stand between this polygon and the blast
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = x1, z1 = x1;
        for (double[] v : poly) {
            x0 = Math.min(x0, v[2]); y0 = Math.min(y0, v[3]); z0 = Math.min(z0, v[4]);
            x1 = Math.max(x1, v[2]); y1 = Math.max(y1, v[3]); z1 = Math.max(z1, v[4]);
        }
        for (Vector3d b : blasts) {
            x0 = Math.min(x0, b.x); y0 = Math.min(y0, b.y); z0 = Math.min(z0, b.z);
            x1 = Math.max(x1, b.x); y1 = Math.max(y1, b.y); z1 = Math.max(z1, b.z);
        }
        // the box 26.2 made as new AABB(x0, y0, z0, x1, y1, z1).inflate(1e-3), its arithmetic in its order: the
        // constructor's min and max of each pair, inflate's minus and plus, the constructor's min and max again
        double ax = Math.min(x0, x1), ay = Math.min(y0, y1), az = Math.min(z0, z1);
        double bx = Math.max(x0, x1), by = Math.max(y0, y1), bz = Math.max(z0, z1);
        double gx0 = ax - 1e-3, gy0 = ay - 1e-3, gz0 = az - 1e-3, gx1 = bx + 1e-3, gy1 = by + 1e-3, gz1 = bz + 1e-3;
        if (!near.anyIn(Math.min(gx0, gx1), Math.min(gy0, gy1), Math.min(gz0, gz1), Math.max(gx0, gx1), Math.max(gy0, gy1), Math.max(gz0, gz1),
                o -> o != self.tri())) {
            out.add(poly);
            return;
        }
        double cs = 1.0 / 16;
        double[] box = box2(poly);
        int i0 = (int) Math.floor(box[0] / cs), i1 = (int) Math.ceil(box[1] / cs), j0 = (int) Math.floor(box[2] / cs), j1 = (int) Math.ceil(box[3] / cs);
        List<List<double[]>> cells = new ArrayList<>();
        boolean all = true, none = true;
        for (int j = j0; j < j1; j++) for (int i = i0; i < i1; i++) {
            List<double[]> r = cut(cut(cut(cut(poly, 0, i * cs, true), 0, (i + 1) * cs, false), 1, j * cs, true), 1, (j + 1) * cs, false);
            if (r.size() < 3) continue;
            List<double[]> withA = new ArrayList<>(r.size());
            boolean any = false;
            for (double[] v : r) {
                double a = reach(near, self, v, blasts, lit);
                double[] w = java.util.Arrays.copyOf(v, Math.max(v.length, ALPHA + 1));
                w[ALPHA] = a;
                withA.add(w);
                if (a < 1) all = false;
                if (a > 0) {
                    any = true;
                    none = false;
                }
            }
            if (any) cells.add(withA);
        }
        if (none) return;
        if (all) out.add(poly);
        else out.addAll(cells);
    }

    // a shown pixel of another triangle lies over this point of the piece (along the hole's normal, as far as the hole
    // reaches) and also between it and the shooter: a face under a ledge is hidden, but not one in a slit the shooter
    // looks into (a bottom slab under a top slab: the top one lies over it, yet the hole on it is in plain sight)
    public static <T extends MeshTri> boolean hidden(TriGrid<T> grid, Piece<T> self, double[] at, Vector3d back) {
        return hiddenBy(grid, self, at, self.frame()[3], 0) != null && hiddenBy(grid, self, at, back, 3.0) != null;
    }

    // the triangle in front of this point of the piece along n (hidden), or null; far 0: as far as the hole reaches
    public static <T extends MeshTri> @Nullable T hiddenBy(TriGrid<T> grid, Piece<T> self, double[] at, Vector3d n, double reach) {
        Vector3d from = new Vector3d(at[2], at[3], at[4]).fma(1e-3, self.tn());
        // as far as the slab reaches (an occluder further out does not lie over the hole's faces)
        double far = reach > 0 ? reach : 2 * Math.abs(self.frame()[0].distance(from)) + 0.1;
        Vector3d to = new Vector3d(n).mul(far).add(from);
        return grid.first(from, to, o -> {
            if (o == self.tri()) return false;
            double k = o.cross(from, n);
            if (Double.isNaN(k) || k <= 1e-4 || k > far) return false;
            double[] w = o.weights(new Vector3d(n).mul(k).add(from), 1e-6);
            return w != null && o.opaqueAt(w);
        });
    }

    // another face lies back to back with the group's (a thin sheet: bars, a pane): the hole is seen from both sides
    public static boolean backed(List<double[]> faces, Group<?> g) {
        for (double[] f : faces) {
            if (new Vector3d(f[0], f[1], f[2]).dot(g.tn()) > -0.999) continue;
            if (Math.abs(f[3] - g.plane()) < 2e-3) return true;
        }
        return false;
    }

    // the one-sided faces near: their normal and -normal . corner, for backed()
    public static List<double[]> oneSidedFaces(List<? extends MeshTri> near) {
        List<double[]> out = new ArrayList<>();
        for (MeshTri o : near) {
            if (!o.oneSided()) continue;
            Vector3d on = o.normal();
            if (on == null) continue;
            out.add(new double[] {on.x, on.y, on.z, -on.dot(o.corner(0))});
        }
        return out;
    }
}
