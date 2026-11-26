package acup.gunfeel;

import static acup.gunfeel.HolePieces.box2;
import static acup.gunfeel.HolePieces.cut;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.gunfeel.HolePieces.Group;
import acup.gunfeel.HolePieces.Piece;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Predicate;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

// B2: the grid a hole's triangles are looked up in and the hiding and shading of its pieces, before the move and after.
// TriGrid as it was at dbe3639 (on RenderedMesh.Tri and the game's AABB) and Tracers' blocker, blastPoints, reach,
// shade, hidden, hiddenBy, backed and oneSidedFaces word for word (Old below) against core's TriGrid and HoleShade. Grids
// empty, of one triangle, of sixty, tiny and big, at the stamp's end; lines along the axes, under 1e-15, from outside,
// with NaN ends; every index each visits and every triangle first and anyIn test, in order. Pieces from HolePieces
// (B1) round random hits with ledges and walls: hidden, hiddenBy, blocker at the centre and the corners, shade with the
// blast's lit map after, backed at 2e-3 and an ulp either side. Shade's box, the game's AABB.<init> and inflate against
// core's arithmetic: triangles ending on its sides and an ulp past, turned over, NaN, ±0.0. Doubles by raw bits, a NaN
// as NaN (HolePiecesSameTest.put).
class HoleShadeSameTest {
    static final class Old {
        private static final int ALPHA = 8;

        // Client: the triangles near a hole sorted into a grid of boxes, so a line looks only at those in the boxes it
        // passes through instead of at all of them. It only picks which are looked at: the test on each stays the caller's,
        // and every triangle whose bounds the line's bounds meet is still among them
        static final class OldGrid {
            private final List<RenderedMesh.Tri> tris;
            private final double[] bounds;
            private final double x0, y0, z0, cs;
            private final int nx, ny, nz;
            private final int[][] cells;
            private final int[] seen;
            private int stamp;

            OldGrid(List<RenderedMesh.Tri> tris) {
                this.tris = tris;
                int n = tris.size();
                bounds = new double[n * 6];
                double ax = Double.MAX_VALUE, ay = ax, az = ax, bx = -ax, by = bx, bz = bx;
                for (int i = 0; i < n; i++) {
                    double[] p = tris.get(i).p();
                    double lx = Math.min(p[0], Math.min(p[3], p[6])), hx = Math.max(p[0], Math.max(p[3], p[6]));
                    double ly = Math.min(p[1], Math.min(p[4], p[7])), hy = Math.max(p[1], Math.max(p[4], p[7]));
                    double lz = Math.min(p[2], Math.min(p[5], p[8])), hz = Math.max(p[2], Math.max(p[5], p[8]));
                    int o = i * 6;
                    bounds[o] = lx; bounds[o + 1] = hx; bounds[o + 2] = ly; bounds[o + 3] = hy; bounds[o + 4] = lz; bounds[o + 5] = hz;
                    ax = Math.min(ax, lx); ay = Math.min(ay, ly); az = Math.min(az, lz);
                    bx = Math.max(bx, hx); by = Math.max(by, hy); bz = Math.max(bz, hz);
                }
                if (n == 0) ax = ay = az = bx = by = bz = 0;
                double e = 1e-3;
                x0 = ax - e;
                y0 = ay - e;
                z0 = az - e;
                double ext = Math.max(bx - ax, Math.max(by - ay, bz - az)) + 2 * e;
                cs = Math.max(ext / 32, 1.0 / 32);
                nx = Math.max(1, (int) Math.ceil((bx - ax + 2 * e) / cs));
                ny = Math.max(1, (int) Math.ceil((by - ay + 2 * e) / cs));
                nz = Math.max(1, (int) Math.ceil((bz - az + 2 * e) / cs));
                int[] count = new int[nx * ny * nz];
                for (int pass = 0; pass < 2; pass++) {
                    for (int t = 0; t < n; t++) {
                        int o = t * 6;
                        int i0 = cx(bounds[o] - e), i1 = cx(bounds[o + 1] + e), j0 = cy(bounds[o + 2] - e), j1 = cy(bounds[o + 3] + e);
                        int k0 = cz(bounds[o + 4] - e), k1 = cz(bounds[o + 5] + e);
                        for (int a = i0; a <= i1; a++) for (int b = j0; b <= j1; b++) for (int c = k0; c <= k1; c++) {
                            int id = (a * ny + b) * nz + c;
                            if (pass == 0) count[id]++;
                            else cellsTmp[id][count[id]++] = t;
                        }
                    }
                    if (pass == 0) {
                        cellsTmp = new int[count.length][];
                        for (int id = 0; id < count.length; id++) cellsTmp[id] = new int[count[id]];
                        java.util.Arrays.fill(count, 0);
                    }
                }
                cells = cellsTmp;
                seen = new int[n];
            }

            private int[][] cellsTmp;

            private int cx(double x) {
                return Math.clamp((int) Math.floor((x - x0) / cs), 0, nx - 1);
            }

            private int cy(double y) {
                return Math.clamp((int) Math.floor((y - y0) / cs), 0, ny - 1);
            }

            private int cz(double z) {
                return Math.clamp((int) Math.floor((z - z0) / cs), 0, nz - 1);
            }

            private boolean boundsMeet(int i, double lx, double hx, double ly, double hy, double lz, double hz) {
                int o = i * 6;
                return bounds[o + 1] >= lx && bounds[o] <= hx && bounds[o + 3] >= ly && bounds[o + 2] <= hy && bounds[o + 5] >= lz && bounds[o + 4] <= hz;
            }

            private void next() {
                if (++stamp == Integer.MAX_VALUE) {
                    java.util.Arrays.fill(seen, 0);
                    stamp = 1;
                }
            }

            // a triangle whose bounds meet the box and that passes the test
            boolean anyIn(AABB box, Predicate<RenderedMesh.Tri> test) {
                next();
                int i0 = cx(box.minX), i1 = cx(box.maxX), j0 = cy(box.minY), j1 = cy(box.maxY), k0 = cz(box.minZ), k1 = cz(box.maxZ);
                for (int a = i0; a <= i1; a++) for (int b = j0; b <= j1; b++) for (int c = k0; c <= k1; c++) {
                    for (int t : cells[(a * ny + b) * nz + c]) {
                        if (seen[t] == stamp) continue;
                        seen[t] = stamp;
                        if (boundsMeet(t, box.minX, box.maxX, box.minY, box.maxY, box.minZ, box.maxZ) && test.test(tris.get(t))) return true;
                    }
                }
                return false;
            }

            // the first triangle (in the order the line meets the boxes) whose bounds meet the bounds of the line from a to
            // b and that passes the test; null = none
            RenderedMesh.Tri first(Vector3d a, Vector3d b, Predicate<RenderedMesh.Tri> test) {
                int[] got = {-1};
                each(a, b, t -> {
                    if (!test.test(tris.get(t))) return false;
                    got[0] = t;
                    return true;
                });
                return got[0] < 0 ? null : tris.get(got[0]);
            }

            // each triangle (its index in the list) whose bounds meet the bounds of the line from a to b, once, until visit
            // says stop
            void each(Vector3d a, Vector3d b, java.util.function.IntPredicate visit) {
                next();
                double lx = Math.min(a.x, b.x), hx = Math.max(a.x, b.x), ly = Math.min(a.y, b.y), hy = Math.max(a.y, b.y);
                double lz = Math.min(a.z, b.z), hz = Math.max(a.z, b.z);
                // the part of the line inside the grid; then walk the boxes it passes (Amanatides & Woo): a meeting point
                // lies in one of them (each triangle is in every box its bounds, grown by 1e-3, touch)
                double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                double t0 = 0, t1 = 1;
                double[][] slab = {{a.x, dx, x0, x0 + nx * cs}, {a.y, dy, y0, y0 + ny * cs}, {a.z, dz, z0, z0 + nz * cs}};
                for (double[] sl : slab) {
                    if (Math.abs(sl[1]) < 1e-15) {
                        if (sl[0] < sl[2] || sl[0] > sl[3]) return;
                        continue;
                    }
                    double ta = (sl[2] - sl[0]) / sl[1], tb = (sl[3] - sl[0]) / sl[1];
                    t0 = Math.max(t0, Math.min(ta, tb));
                    t1 = Math.min(t1, Math.max(ta, tb));
                }
                if (t0 > t1) return;
                double sx = a.x + dx * t0, sy = a.y + dy * t0, sz = a.z + dz * t0;
                int i = cx(sx), j = cy(sy), k = cz(sz);
                int ie = cx(a.x + dx * t1), je = cy(a.y + dy * t1), ke = cz(a.z + dz * t1);
                int si = dx > 0 ? 1 : dx < 0 ? -1 : 0, sj = dy > 0 ? 1 : dy < 0 ? -1 : 0, sk = dz > 0 ? 1 : dz < 0 ? -1 : 0;
                double tdx = si != 0 ? cs / Math.abs(dx) : Double.POSITIVE_INFINITY;
                double tdy = sj != 0 ? cs / Math.abs(dy) : Double.POSITIVE_INFINITY;
                double tdz = sk != 0 ? cs / Math.abs(dz) : Double.POSITIVE_INFINITY;
                double tmx = si > 0 ? (x0 + (i + 1) * cs - a.x) / dx : si < 0 ? (x0 + i * cs - a.x) / dx : Double.POSITIVE_INFINITY;
                double tmy = sj > 0 ? (y0 + (j + 1) * cs - a.y) / dy : sj < 0 ? (y0 + j * cs - a.y) / dy : Double.POSITIVE_INFINITY;
                double tmz = sk > 0 ? (z0 + (k + 1) * cs - a.z) / dz : sk < 0 ? (z0 + k * cs - a.z) / dz : Double.POSITIVE_INFINITY;
                int guard = nx + ny + nz + 3;
                while (true) {
                    if (cellEach(i, j, k, lx, hx, ly, hy, lz, hz, visit)) return;
                    if ((i == ie && j == je && k == ke) || --guard < 0) break;
                    if (tmx <= tmy && tmx <= tmz) {
                        i += si;
                        tmx += tdx;
                    } else if (tmy <= tmz) {
                        j += sj;
                        tmy += tdy;
                    } else {
                        k += sk;
                        tmz += tdz;
                    }
                    if (i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz) break;
                }
            }

            private boolean cellEach(int i, int j, int k, double lx, double hx, double ly, double hy, double lz, double hz, java.util.function.IntPredicate visit) {
                for (int t : cells[(i * ny + j) * nz + k]) {
                    if (seen[t] == stamp) continue;
                    seen[t] = stamp;
                    if (boundsMeet(t, lx, hx, ly, hy, lz, hz) && visit.test(t)) return true;
                }
                return false;
            }
        }

        // a shown pixel of another triangle lies on the straight line from this point of the piece to the hit
        private static RenderedMesh.Tri blocker(OldGrid grid, Piece<RenderedMesh.Tri> self, double[] at, Vector3d blast) {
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
        private static List<Vector3d> blastPoints(Vector3d c, Vector3d n, double r) {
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
        private static double reach(OldGrid near, Piece<RenderedMesh.Tri> self, double[] v, List<Vector3d> blasts, Map<List<Long>, Double> lit) {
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
        private static void shade(OldGrid near, Piece<RenderedMesh.Tri> self, List<double[]> poly, List<Vector3d> blasts, Map<List<Long>, Double> lit,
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
            AABB span = new AABB(x0, y0, z0, x1, y1, z1).inflate(1e-3);
            if (!near.anyIn(span, o -> o != self.tri())) {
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
        private static boolean hidden(OldGrid grid, Piece<RenderedMesh.Tri> self, double[] at, Vector3d back) {
            return hiddenBy(grid, self, at, self.frame()[3], 0) != null && hiddenBy(grid, self, at, back, 3.0) != null;
        }

        // the triangle in front of this point of the piece along n (hidden), or null; far 0: as far as the hole reaches
        private static RenderedMesh.@org.jspecify.annotations.Nullable Tri hiddenBy(OldGrid grid, Piece<RenderedMesh.Tri> self, double[] at, Vector3d n, double reach) {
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
        private static boolean backed(List<double[]> faces, Group<RenderedMesh.Tri> g) {
            for (double[] f : faces) {
                if (new Vector3d(f[0], f[1], f[2]).dot(g.tn()) > -0.999) continue;
                if (Math.abs(f[3] - g.plane()) < 2e-3) return true;
            }
            return false;
        }

        // the one-sided faces near: their normal and -normal . corner, for backed()
        private static List<double[]> oneSidedFaces(List<RenderedMesh.Tri> near) {
            List<double[]> out = new ArrayList<>();
            for (RenderedMesh.Tri o : near) {
                if (!o.oneSided()) continue;
                Vector3d on = o.normal();
                if (on == null) continue;
                out.add(new double[] {on.x, on.y, on.z, -on.dot(o.corner(0))});
            }
            return out;
        }
    }

    private final HolePiecesSameTest g = new HolePiecesSameTest();
    private final StringBuilder a = new StringBuilder(), b = new StringBuilder();
    private final java.util.IdentityHashMap<RenderedMesh.Tri, Integer> idx = new java.util.IdentityHashMap<>();
    private long steps, grids, empty, symmetric, corners, diagonal, nearEdge, alone, eaches, firsts, anyIns, axis, tiny, outside, nanPoints, overflows, visits, shades, shadeCells, shadeWhole,
            shadeNone, hiddenTrue, hiddenFalse, blockers, backedTrue, backedFalse, reversed, nanBoxes, edges;

    private double d(double lo, double hi) {
        return g.d(lo, hi);
    }

    private void check(String what) {
        steps++;
        if (!a.toString().equals(b.toString())) {
            String x = a.toString(), y = b.toString();
            int i = 0;
            while (i < x.length() && i < y.length() && x.charAt(i) == y.charAt(i)) i++;
            throw new AssertionError(what + " at step " + steps + ", char " + i + ":\nold " + x.substring(Math.max(0, i - 200), Math.min(x.length(), i + 200))
                    + "\nnew " + y.substring(Math.max(0, i - 200), Math.min(y.length(), i + 200)));
        }
        a.setLength(0);
        b.setLength(0);
    }

    private static void thrown(StringBuilder s, RuntimeException e) {
        s.append("threw ").append(e.getClass().getName()).append(';');
    }

    private String id(RenderedMesh.Tri t) {
        return t == null ? "null" : String.valueOf(idx.get(t));
    }

    private Vector3d[] frame() {
        Vector3d n = g.unit();
        Vector3d t1 = new Vector3d(n).cross(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0)).normalize();
        Vector3d t2 = new Vector3d(n).cross(t1);
        Vector3d w = new Vector3d(d(-40, 40), d(-5, 90), d(-40, 40));
        if (g.r.nextInt(4) == 0) w.set(Math.floor(w.x), Math.floor(w.y), Math.floor(w.z));
        return new Vector3d[] {w, t1, t2, n};
    }

    private List<RenderedMesh.Tri> tris(Vector3d[] f, double half, int count) {
        List<RenderedMesh.Tri> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // most round the hit, some a ledge over it or a wall behind (what hides and shades a hole), some far bigger
            int k = g.r.nextInt(6);
            Vector3d[] at = f;
            if (k == 0 || k == 1) at = new Vector3d[] {new Vector3d(f[0]).fma(k == 0 ? d(0.005, 0.4) : d(-0.4, -0.005), f[3]), f[1], f[2], f[3]};
            out.add(g.tri(at, k == 2 ? half * d(3, 20) : half));
        }
        for (int i = 0; i < out.size(); i++) idx.put(out.get(i), i);
        return out;
    }

    // a point for a line's end or a box's corner: near the triangles, exactly on a corner of one, far outside, NaN
    private Vector3d point(List<RenderedMesh.Tri> tris, Vector3d c, double span) {
        int k = g.r.nextInt(12);
        if (k == 0 && !tris.isEmpty()) {
            double[] p = tris.get(g.r.nextInt(tris.size())).p();
            int i = g.r.nextInt(3);
            return new Vector3d(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
        }
        if (k == 1) {
            outside++;
            return new Vector3d(g.unit()).mul(span * d(3, 30)).add(c);
        }
        if (k == 2) {
            nanPoints++;
            Vector3d v = new Vector3d(c);
            v.setComponent(g.r.nextInt(3), Double.NaN);
            return v;
        }
        return new Vector3d(c).add(d(-span, span), d(-span, span), d(-span, span));
    }

    // the line's other end: anywhere, along an axis (one or two coordinates the same), the same point, a step under 1e-15
    private Vector3d other(List<RenderedMesh.Tri> tris, Vector3d c, double span, Vector3d from) {
        int k = g.r.nextInt(8);
        if (k == 0 || k == 1) {
            axis++;
            Vector3d v = new Vector3d(from);
            int ax = g.r.nextInt(3);
            v.setComponent(ax, from.get(ax) + d(-2, 2) * span);
            if (k == 1) v.setComponent((ax + 1) % 3, from.get((ax + 1) % 3) + d(-2, 2) * span);
            return v;
        }
        if (k == 2) {
            tiny++;
            return switch (g.r.nextInt(3)) {
                case 0 -> new Vector3d(from);
                case 1 -> new Vector3d(from).add(1e-16, -3e-17, 0);
                default -> new Vector3d(from).add(g.r.nextBoolean() ? 1e-12 : 0, g.r.nextBoolean() ? -1e-12 : 0, 3e-13);
            };
        }
        return point(tris, c, span);
    }

    private static int stamp(Object grid) {
        try {
            java.lang.reflect.Field f = grid.getClass().getDeclaredField("stamp");
            f.setAccessible(true);
            return f.getInt(grid);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void stamp(Object grid, int to) {
        try {
            java.lang.reflect.Field f = grid.getClass().getDeclaredField("stamp");
            f.setAccessible(true);
            f.setInt(grid, to);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // one grid, old and new on the same triangles, asked the same: every index each visits (in order), every triangle
    // first and anyIn test (in order), what they return, the stamp after
    private void grid() {
        grids++;
        Vector3d[] f = frame();
        double half = g.r.nextInt(5) == 0 ? d(0.003, 0.02) : d(0.02, 0.3);
        int n = g.r.nextInt(10) == 0 ? 0 : 1 + g.r.nextInt(g.r.nextBoolean() ? 6 : 60);
        if (n == 0) empty++;
        idx.clear();
        List<RenderedMesh.Tri> tris = tris(f, half, n);
        // a grid the same along x and y (every triangle and its copy with x and y swapped: x0 == y0, nx == ny), asked
        // along the diagonal too: the walk meets cell corners exactly, x's and y's next boundary at the same t
        boolean even = n > 0 && g.r.nextInt(4) == 0;
        if (even) {
            symmetric++;
            for (int i = 0; i < n; i++) {
                RenderedMesh.Tri t = tris.get(i);
                double[] p = t.p().clone();
                for (int c = 0; c < 3; c++) {
                    double x = p[c * 3];
                    p[c * 3] = p[c * 3 + 1];
                    p[c * 3 + 1] = x;
                }
                RenderedMesh.Tri m = new RenderedMesh.Tri(p, t.uv(), t.tex(), t.oneSided(), false, null, null);
                idx.put(m, tris.size());
                tris.add(m);
            }
        }
        double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (RenderedMesh.Tri t : tris) for (int c = 0; c < 9; c++) if (!Double.isNaN(t.p()[c])) {
            lo[c % 3] = Math.min(lo[c % 3], t.p()[c]);
            hi[c % 3] = Math.max(hi[c % 3], t.p()[c]);
        }
        Old.OldGrid og = new Old.OldGrid(tris);
        TriGrid<RenderedMesh.Tri> ng = new TriGrid<>(tris);
        // the stamp's end, after some questions: seen keeps their stamps then, and the wrap must clear them
        int wrapAt = g.r.nextInt(6) == 0 ? g.r.nextInt(12) : -1;
        double span = half * 3;
        for (int q = 0; q < 24; q++) {
            if (q == wrapAt) {
                overflows++;
                int s = Integer.MAX_VALUE - 1 - g.r.nextInt(3);
                stamp(og, s);
                stamp(ng, s);
            }
            Vector3d from = point(tris, f[0], span), to = other(tris, f[0], span, from);
            if (n > 0 && lo[0] <= hi[0] && g.r.nextInt(4) == 0) {
                // from beyond one corner of the triangles' bounds to beyond the other: through every layer of the grid
                corners++;
                double m = d(0.001, 0.2);
                from = new Vector3d(lo[0] - m, lo[1] - m, lo[2] - m);
                to = new Vector3d(hi[0] + m, hi[1] + m, hi[2] + m);
                if (g.r.nextBoolean()) {
                    Vector3d x = from;
                    from = to;
                    to = x;
                }
            }
            if (even && g.r.nextBoolean()) {
                diagonal++;
                double s0 = lo[0] - d(0, 0.1), s1 = hi[0] + d(0, 0.1), z0 = d(lo[2] - 0.1, hi[2] + 0.1);
                from = new Vector3d(s0, s0, z0);
                to = new Vector3d(s1, s1, g.r.nextBoolean() ? z0 : d(lo[2] - 0.1, hi[2] + 0.1));
                if (g.r.nextBoolean()) {
                    Vector3d x = from;
                    from = to;
                    to = x;
                }
            }
            int salt = g.r.nextInt(), kind = g.r.nextInt(3);
            boolean stops = g.r.nextBoolean();
            if (kind == 0) {
                eaches++;
                og.each(from, to, t -> {
                    a.append(t).append(',');
                    return stops && ((t * 31 + salt) & 7) == 0;
                });
                ng.each(from, to, t -> {
                    b.append(t).append(',');
                    visits++;
                    return stops && ((t * 31 + salt) & 7) == 0;
                });
            } else if (kind == 1) {
                firsts++;
                RenderedMesh.Tri x = og.first(from, to, t -> {
                    a.append(id(t)).append(',');
                    return stops && ((idx.get(t) * 31 + salt) & 3) == 0;
                });
                RenderedMesh.Tri y = ng.first(from, to, t -> {
                    b.append(id(t)).append(',');
                    return stops && ((idx.get(t) * 31 + salt) & 3) == 0;
                });
                a.append("=").append(id(x)).append(';');
                b.append("=").append(id(y)).append(';');
            } else {
                anyIns++;
                AABB box = new AABB(from.x, from.y, from.z, to.x, to.y, to.z);
                if (g.r.nextBoolean()) box = box.inflate(g.r.nextBoolean() ? 1e-3 : d(0, 0.2));
                boolean x = og.anyIn(box, t -> {
                    a.append(id(t)).append(',');
                    return stops && ((idx.get(t) * 31 + salt) & 3) == 0;
                });
                boolean y = ng.anyIn(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, t -> {
                    b.append(id(t)).append(',');
                    return stops && ((idx.get(t) * 31 + salt) & 3) == 0;
                });
                a.append("=").append(x).append(';');
                b.append("=").append(y).append(';');
            }
            a.append('#').append(stamp(og)).append(';');
            b.append('#').append(stamp(ng)).append(';');
        }
        check("grid");
    }

    private static void lit(StringBuilder s, Map<List<Long>, Double> lit) {
        java.util.TreeMap<String, Double> sorted = new java.util.TreeMap<>();
        for (Map.Entry<List<Long>, Double> e : lit.entrySet()) sorted.put(e.getKey().toString(), e.getValue());
        s.append("lit").append(sorted.size()).append(':');
        for (Map.Entry<String, Double> e : sorted.entrySet()) {
            s.append(e.getKey()).append('=');
            HolePiecesSameTest.put(s, e.getValue());
        }
        s.append(';');
    }

    // one hit: its pieces hidden, shaded and backed, old against new on the same pieces and triangles
    private void hit() {
        Vector3d[] f = frame();
        Vector3d w = f[0], n = f[3];
        double half = g.r.nextInt(5) == 0 ? d(0.005, 0.02) : d(0.02, 0.3);
        double depth = g.r.nextInt(4) == 0 ? 2e-3 : Math.max(1.5 * half, 0.1);
        idx.clear();
        List<RenderedMesh.Tri> tris = tris(f, half, 1 + g.r.nextInt(16));
        List<HolePieces.Piece<RenderedMesh.Tri>> pieces = new ArrayList<>();
        try {
            for (RenderedMesh.Tri t : tris) {
                HolePieces.Piece<RenderedMesh.Tri> pc = HolePieces.piece(t, f, half, depth, g.r.nextInt(6) == 0);
                if (pc != null) pieces.add(pc);
            }
            pieces = HolePieces.connectedPieces(pieces, tris.get(0), f, half);
        } catch (RuntimeException e) {
            return;
        }
        Old.OldGrid og = new Old.OldGrid(tris);
        TriGrid<RenderedMesh.Tri> ng = new TriGrid<>(tris);
        Vector3d blast = new Vector3d(n).mul(0.02).add(w);
        double radius = g.r.nextInt(8) == 0 ? d(0, 0.5) : 0.12;
        Vector3d bn = g.r.nextInt(8) == 0 ? g.unit() : n;
        List<Vector3d> ba = Old.blastPoints(blast, bn, radius), bb = HoleShade.blastPoints(blast, bn, radius);
        HolePiecesSameTest.v3s(a, ba);
        HolePiecesSameTest.v3s(b, bb);
        check("blast points");
        Map<List<Long>, Double> la = new HashMap<>(), lb = new HashMap<>();
        Vector3d back = g.r.nextInt(4) == 0 ? new Vector3d(n) : g.unit();
        List<double[]> fa = Old.oneSidedFaces(tris), fb = HoleShade.oneSidedFaces(tris);
        a.append(fa.size()).append(':');
        b.append(fb.size()).append(':');
        for (double[] x : fa) HolePiecesSameTest.put(a, x);
        for (double[] x : fb) HolePiecesSameTest.put(b, x);
        check("one-sided faces");
        for (HolePieces.Piece<RenderedMesh.Tri> pc : pieces) {
            if (!HolePieces.some(pc.poly())) continue;
            double[] cen = HolePieces.centroid(pc.poly());
            for (int s = 0; s <= pc.poly().size(); s++) {
                double[] sm = s == 0 ? cen : HolePieces.lerp(pc.poly().get(s - 1), cen, 0.2);
                boolean x = Old.hidden(og, pc, sm, back), y = HoleShade.hidden(ng, pc, sm, back);
                if (y) hiddenTrue++;
                else hiddenFalse++;
                a.append(x).append(',');
                b.append(y).append(',');
                Vector3d dir = g.r.nextInt(3) == 0 ? pc.frame()[3] : g.unit();
                double reach = switch (g.r.nextInt(3)) {
                    case 0 -> 0;
                    case 1 -> 3.0;
                    default -> d(0, 1);
                };
                a.append(id(Old.hiddenBy(og, pc, sm, dir, reach))).append(',');
                b.append(id(HoleShade.hiddenBy(ng, pc, sm, dir, reach))).append(',');
                Vector3d to = ba.get(g.r.nextInt(ba.size()));
                if (g.r.nextBoolean()) {
                    // past an edge of a triangle by a hair (weights' 1e-6 decides), the line crossing its plane half way
                    nearEdge++;
                    double[] p = tris.get(g.r.nextInt(tris.size())).p();
                    int i = g.r.nextInt(3), j = (i + 1) % 3, k3 = (i + 2) % 3;
                    Vector3d ci = new Vector3d(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]), cj = new Vector3d(p[j * 3], p[j * 3 + 1], p[j * 3 + 2]);
                    Vector3d ck = new Vector3d(p[k3 * 3], p[k3 * 3 + 1], p[k3 * 3 + 2]);
                    Vector3d e = new Vector3d(ci).lerp(cj, d(0.05, 0.95));
                    Vector3d outw = new Vector3d(e).sub(ck);
                    e.fma(Math.pow(10, -d(3, 8)) * (g.r.nextBoolean() ? 1 : -1), outw);
                    Vector3d from = new Vector3d(sm[2], sm[3], sm[4]);
                    to = new Vector3d(e).sub(from).mul(d(1.5, 3)).add(from);
                }
                RenderedMesh.Tri bx = Old.blocker(og, pc, sm, to), by = HoleShade.blocker(ng, pc, sm, to);
                if (by != null) blockers++;
                a.append(id(bx)).append(';');
                b.append(id(by)).append(';');
            }
            check("hidden, hiddenBy, blocker");
            List<List<double[]>> oa = new ArrayList<>(), ob = new ArrayList<>();
            shades++;
            Old.shade(og, pc, pc.poly(), ba, la, oa);
            HoleShade.shade(ng, pc, pc.poly(), bb, lb, ob);
            if (ob.isEmpty()) shadeNone++;
            else if (ob.size() == 1 && ob.get(0) == pc.poly()) shadeWhole++;
            else shadeCells++;
            HolePiecesSameTest.polys(a, oa);
            HolePiecesSameTest.polys(b, ob);
            a.append(oa.size() == 1 && oa.get(0) == pc.poly());
            b.append(ob.size() == 1 && ob.get(0) == pc.poly());
            lit(a, la);
            lit(b, lb);
            check("shade");
            // backed: the faces near and faces made back to back with the group's at 2e-3 and an ulp either side
            HolePieces.Group<RenderedMesh.Tri> grp = new HolePieces.Group<>(pc.tri(), pc.tn(), pc.plane(), new ArrayList<>(), new ArrayList<>());
            List<double[]> faces = new ArrayList<>(fa);
            for (int k = 0; k < 4; k++) {
                double off = switch (g.r.nextInt(6)) {
                    case 0 -> 2e-3;
                    case 1 -> Math.nextDown(2e-3);
                    case 2 -> Math.nextUp(2e-3);
                    case 3 -> 0;
                    case 4 -> Double.NaN;
                    default -> d(0, 4e-3);
                };
                Vector3d fn = new Vector3d(pc.tn()).negate();
                if (g.r.nextBoolean()) fn.add(d(-0.06, 0.06), d(-0.06, 0.06), d(-0.06, 0.06)).normalize();
                faces.add(new double[] {fn.x, fn.y, fn.z, pc.plane() + (g.r.nextBoolean() ? off : -off)});
            }
            java.util.Collections.shuffle(faces, new java.util.Random(g.r.nextLong()));
            boolean x = Old.backed(faces, grp), y = HoleShade.backed(faces, grp);
            if (y) backedTrue++;
            else backedFalse++;
            a.append(x);
            b.append(y);
            check("backed");
        }
        edgeShade(tris, pieces, ba, bb);
    }

    // shade's box (26.2: new AABB(x0, y0, z0, x1, y1, z1).inflate(1e-3)) where an ulp tells: triangles whose bounds end
    // exactly on the box's sides as the game's AABB makes them, and an ulp past; polygons and blasts with no points (the
    // box turned over: Double.MAX_VALUE to -MAX_VALUE), with NaN, with ±0.0
    private void edgeShade(List<RenderedMesh.Tri> tris, List<HolePieces.Piece<RenderedMesh.Tri>> pieces, List<Vector3d> ba, List<Vector3d> bb) {
        if (pieces.isEmpty()) return;
        HolePieces.Piece<RenderedMesh.Tri> pc = pieces.get(g.r.nextInt(pieces.size()));
        List<double[]> poly = new ArrayList<>(pc.poly());
        List<Vector3d> blA = new ArrayList<>(ba), blB = new ArrayList<>(bb);
        int k = g.r.nextInt(5);
        if (k == 0) {
            reversed++;
            poly.clear();
            if (g.r.nextBoolean()) {
                blA.clear();
                blB.clear();
            }
        } else if (k == 1 && !poly.isEmpty()) {
            nanBoxes++;
            int i = g.r.nextInt(poly.size());
            double[] v = poly.get(i).clone();
            v[2 + g.r.nextInt(3)] = Double.NaN;
            poly.set(i, v);
        } else if (k == 2) {
            Vector3d z = new Vector3d(g.r.nextBoolean() ? -0.0 : 0.0, -0.0, 0.0);
            blA.add(z);
            blB.add(new Vector3d(z));
        }
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = x1, z1 = x1;
        for (double[] v : poly) {
            x0 = Math.min(x0, v[2]); y0 = Math.min(y0, v[3]); z0 = Math.min(z0, v[4]);
            x1 = Math.max(x1, v[2]); y1 = Math.max(y1, v[3]); z1 = Math.max(z1, v[4]);
        }
        for (Vector3d v : blA) {
            x0 = Math.min(x0, v.x); y0 = Math.min(y0, v.y); z0 = Math.min(z0, v.z);
            x1 = Math.max(x1, v.x); y1 = Math.max(y1, v.y); z1 = Math.max(z1, v.z);
        }
        AABB box = new AABB(x0, y0, z0, x1, y1, z1).inflate(1e-3);
        List<RenderedMesh.Tri> all = new ArrayList<>(tris);
        if (Double.isFinite(box.minX) && Double.isFinite(box.maxY) && Math.abs(box.minX) < 1e6) {
            edges++;
            double[][] at = {{box.minX, box.minY, box.minZ}, {box.maxX, box.maxY, box.maxZ}};
            for (int s = 0; s < 2; s++) for (int ax = 0; ax < 3; ax++) for (int ulp = 0; ulp < 2; ulp++) {
                // a sliver whose far side (to the box) ends on the side, or an ulp beyond it
                double side = at[s][ax], past = ulp == 0 ? side : s == 0 ? Math.nextDown(side) : Math.nextUp(side);
                double[] c = {at[0][0] + 0.25 * (at[1][0] - at[0][0]), at[0][1] + 0.5 * (at[1][1] - at[0][1]), at[0][2] + 0.75 * (at[1][2] - at[0][2])};
                double[] p = new double[9];
                for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) p[i * 3 + j] = c[j] + (i == 0 ? 0 : i == 1 ? 0.01 : -0.01) * (j == (ax + 1) % 3 ? 1 : 0);
                double out = s == 0 ? -0.05 : 0.05;
                for (int i = 0; i < 3; i++) p[i * 3 + ax] = i == 0 ? past : past + out;
                RenderedMesh.Tri t = new RenderedMesh.Tri(p, new float[6], RenderedMesh.OPAQUE, false, false, null, null);
                idx.put(t, all.size());
                all.add(t);
            }
        }
        if (all.size() > tris.size() && g.r.nextBoolean()) {
            // the piece's own triangle and one sliver: whether shade's box meets the sliver alone decides its anyIn
            alone++;
            RenderedMesh.Tri sliver = all.get(tris.size() + g.r.nextInt(all.size() - tris.size()));
            all = new ArrayList<>(List.of(pc.tri(), sliver));
        }
        Old.OldGrid og = new Old.OldGrid(all);
        TriGrid<RenderedMesh.Tri> ng = new TriGrid<>(all);
        Map<List<Long>, Double> la = new HashMap<>(), lb = new HashMap<>();
        List<List<double[]>> oa = new ArrayList<>(), ob = new ArrayList<>();
        try {
            Old.shade(og, pc, poly, blA, la, oa);
        } catch (RuntimeException e) {
            thrown(a, e);
        }
        try {
            HoleShade.shade(ng, pc, poly, blB, lb, ob);
        } catch (RuntimeException e) {
            thrown(b, e);
        }
        HolePiecesSameTest.polys(a, oa);
        HolePiecesSameTest.polys(b, ob);
        lit(a, la);
        lit(b, lb);
        // and anyIn on that very box, the order of its tests: an ulp moved on any side moves a sliver in or out
        og.anyIn(box, t -> {
            a.append(id(t)).append(',');
            return false;
        });
        ng.anyIn(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, t -> {
            b.append(id(t)).append(',');
            return false;
        });
        check("shade's box");
    }

    @Test
    void gridAndShadeAsBefore() {
        for (int run = 0; run < 300; run++) {
            g.r = new SplittableRandom(0xB2L * 7919 + run);
            for (int h = 0; h < 20; h++) grid();
            for (int h = 0; h < 40; h++) hit();
        }
        System.out.println("HoleShadeSameTest: " + steps + " checks; grids " + grids + " (" + empty + " empty, " + overflows + " at the stamp's end): each "
                + eaches + " (" + visits + " visits), first " + firsts + ", anyIn " + anyIns + "; lines along an axis " + axis + ", under 1e-15 " + tiny
                + ", from outside " + outside + ", NaN ends " + nanPoints + ", corner to corner " + corners + ", diagonal in grids even in x and y " + diagonal + " (" + symmetric + " grids)" + "; shade " + shades + " (whole " + shadeWhole + ", cells " + shadeCells
                + ", none " + shadeNone + "), hidden " + hiddenTrue + "/" + (hiddenTrue + hiddenFalse) + ", blockers " + blockers + ", backed " + backedTrue
                + "/" + (backedTrue + backedFalse) + "; shade's box: on the sides " + edges + ", turned over " + reversed + ", NaN " + nanBoxes + ", the own triangle and one sliver " + alone + "; blocker aimed past an edge " + nearEdge);
        assertTrue(grids > 1000 && empty > 50 && overflows > 200 && visits > 10_000 && axis > 1000 && tiny > 500 && nanPoints > 200 && shadeCells > 200
                && shadeWhole > 200 && shadeNone > 50 && hiddenTrue > 1000 && blockers > 1000 && backedTrue > 200 && edges > 500 && reversed > 100 && nanBoxes > 100 && corners > 1000 && diagonal > 1000 && nearEdge > 1000 && alone > 500,
                "the random grids and hits reach every path");
    }

    // what the moved code allocates, old against new on the same hits, interpreted in a JVM of its own (-Xint: every
    // allocation the code writes is made), stage by stage: the grid, the blast's points, hidden, shade, the one-sided
    // faces and backed. The same but shade's: no AABB and its inflate's copy any more, so less by those two a call
    @Test
    void allocatesAsBefore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 3].split(" "), now = line[line.length - 2].split(" "), box = line[line.length - 1].split(" ");
        System.out.println("HoleShadeSameTest: bytes for 100 hits interpreted, stage by stage (grid, blast points, hidden, shade, faces and backed): old "
                + String.join(" ", old) + ", new " + String.join(" ", now) + "; shade called " + box[0] + " times, the AABB and its inflate's " + box[1] + " bytes");
        for (int i : new int[] {0, 1, 2, 4}) assertEquals(old[i], now[i], "stage " + i);
        assertEquals(Long.parseLong(box[0]) * Long.parseLong(box[1]), Long.parseLong(old[3]) - Long.parseLong(now[3]), "shade: less by two AABB a call");
    }

    static final class Alloc {
        public static void main(String[] args) {
            HoleShadeSameTest x = new HoleShadeSameTest();
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
            var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long t = Thread.currentThread().getId();
            AABB keep = null;
            for (int i = 0; i < 10; i++) keep = new AABB(i, 0, 0, 1, 1, 1).inflate(1e-3);
            long s0 = bean.getThreadAllocatedBytes(t);
            for (int i = 0; i < 1000; i++) keep = new AABB(i, 0, 0, 1, 1, 1).inflate(1e-3);
            long s1 = bean.getThreadAllocatedBytes(t);
            System.out.println(x.shadeCalls + " " + (s1 - s0) / 1000 + " " + (keep.minX > 0 ? "" : "-"));
        }
    }

    private long shadeCalls;

    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long t = Thread.currentThread().getId();
        g.r = new SplittableRandom(77);
        idx.clear();
        long[] stage = new long[5];
        shadeCalls = 0;
        int made = 0;
        for (int h = 0; h < 100; h++) {
            Vector3d[] f = frame();
            double half = d(0.02, 0.3);
            List<RenderedMesh.Tri> tris = tris(f, half, 12);
            List<Piece<RenderedMesh.Tri>> pieces = new ArrayList<>();
            for (RenderedMesh.Tri x : tris) {
                Piece<RenderedMesh.Tri> pc = HolePieces.piece(x, f, half, Math.max(1.5 * half, 0.1), false);
                if (pc != null && HolePieces.some(pc.poly())) pieces.add(pc);
            }
            List<double[]> points = new ArrayList<>();
            for (Piece<RenderedMesh.Tri> pc : pieces) points.add(HolePieces.centroid(pc.poly()));
            Vector3d blast = new Vector3d(f[3]).mul(0.02).add(f[0]), back = g.unit();
            Map<List<Long>, Double> lit = new HashMap<>();
            List<List<double[]>> out = new ArrayList<>();
            List<Group<RenderedMesh.Tri>> groups = new ArrayList<>();
            for (Piece<RenderedMesh.Tri> pc : pieces) groups.add(new Group<>(pc.tri(), pc.tn(), pc.plane(), new ArrayList<>(), new ArrayList<>()));
            long s0 = bean.getThreadAllocatedBytes(t);
            if (side == 0) {
                Old.OldGrid og = new Old.OldGrid(tris);
                long s1 = bean.getThreadAllocatedBytes(t);
                List<Vector3d> blasts = Old.blastPoints(blast, f[3], 0.12);
                long s2 = bean.getThreadAllocatedBytes(t);
                for (int i = 0; i < pieces.size(); i++) made += Old.hidden(og, pieces.get(i), points.get(i), back) ? 1 : 0;
                long s3 = bean.getThreadAllocatedBytes(t);
                for (Piece<RenderedMesh.Tri> pc : pieces) Old.shade(og, pc, pc.poly(), blasts, lit, out);
                long s4 = bean.getThreadAllocatedBytes(t);
                List<double[]> faces = Old.oneSidedFaces(tris);
                for (Group<RenderedMesh.Tri> gr : groups) made += Old.backed(faces, gr) ? 1 : 0;
                long s5 = bean.getThreadAllocatedBytes(t);
                stage[0] += s1 - s0; stage[1] += s2 - s1; stage[2] += s3 - s2; stage[3] += s4 - s3; stage[4] += s5 - s4;
            } else {
                TriGrid<RenderedMesh.Tri> ng = new TriGrid<>(tris);
                long s1 = bean.getThreadAllocatedBytes(t);
                List<Vector3d> blasts = HoleShade.blastPoints(blast, f[3], 0.12);
                long s2 = bean.getThreadAllocatedBytes(t);
                for (int i = 0; i < pieces.size(); i++) made += HoleShade.hidden(ng, pieces.get(i), points.get(i), back) ? 1 : 0;
                long s3 = bean.getThreadAllocatedBytes(t);
                for (Piece<RenderedMesh.Tri> pc : pieces) HoleShade.shade(ng, pc, pc.poly(), blasts, lit, out);
                long s4 = bean.getThreadAllocatedBytes(t);
                List<double[]> faces = HoleShade.oneSidedFaces(tris);
                for (Group<RenderedMesh.Tri> gr : groups) made += HoleShade.backed(faces, gr) ? 1 : 0;
                long s5 = bean.getThreadAllocatedBytes(t);
                stage[0] += s1 - s0; stage[1] += s2 - s1; stage[2] += s3 - s2; stage[3] += s4 - s3; stage[4] += s5 - s4;
            }
            shadeCalls += pieces.size();
            made += out.size();
        }
        assertTrue(made > 0 && shadeCalls > 100);
        StringBuilder sb = new StringBuilder();
        for (long v : stage) sb.append(v).append(' ');
        return sb.toString().trim();
    }
}
