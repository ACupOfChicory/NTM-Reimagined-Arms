package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;

// A bullet hole's polygons on the drawn triangles under it (MeshTri): each triangle's part under the hole's square,
// steep faces unfolded into the hit face's plane, cut to the texture's shown pixels or to shown cells of the hole's own
// grid, and packed for drawing with the hole texture's u, v. The version gathers the triangles (26.2: Tracers.drawnHole
// over RenderedMesh, meshHole over a block model's quads), groups the pieces, hides and shades them, and makes the hole.
public final class HolePieces {
    private static final int SCRATCH_TURN = HoleDecals.SCRATCH_TURN, VARIANT_SHIFT = HoleDecals.VARIANT_SHIFT, TURN_MASK = HoleDecals.TURN_MASK;

    // where a polygon vertex keeps its alpha (26.2's Tracers.shade): after u, v, x, y, z, depth and the face's texture
    // u, v (piece())
    public static final int ALPHA = 8;

    private HolePieces() {
    }

    // where (a, b) on a hole's square (0..1 each) falls on its texture: turned / mirrored by `turn` (0..7), or a
    // scratch's turned by its angle and shrunk by 1/sqrt 2 about the centre, so the square's corners stay on it;
    // then in its variant's cell (the turn's bits from VARIANT_SHIFT). v grows up, as the callers' 1 - v expects
    private static float[] holeUv(int turnAndVariant, float a, float b) {
        float[] uv = turned(turnAndVariant & TURN_MASK, a, b);
        float[] c = Decals.cell(turnAndVariant >>> VARIANT_SHIFT, uv[0], 1F - uv[1]);
        return new float[] {c[0], 1F - c[1]};
    }

    private static float[] turned(int turn, float a, float b) {
        if (turn >= SCRATCH_TURN) {
            double r = Math.toRadians(turn - SCRATCH_TURN), c = Math.cos(r), sn = Math.sin(r);
            double da = (a - 0.5) * 0.7071, db = (b - 0.5) * 0.7071;
            return new float[] {(float) (0.5 + da * c + db * sn), (float) (0.5 - da * sn + db * c)};
        }
        if ((turn & 4) != 0) a = 1F - a;
        return switch (turn & 3) {
            case 1 -> new float[] {b, 1F - a};
            case 2 -> new float[] {1F - a, 1F - b};
            case 3 -> new float[] {1F - b, a};
            default -> new float[] {a, b};
        };
    }

    // a triangle's part under the hole: its polygon, its normal towards the shooter and its plane (tn . p = plane),
    // its u, v box, and how to get back from u, v to the world: turned by `back` about `pivot` (null: a projected
    // face, back along the hit face's normal onto its plane)
    public record Piece<T extends MeshTri>(T tri, List<double[]> poly, Vector3d tn, double plane, double[] box, org.joml.Quaterniond back, Vector3d pivot,
            Vector3d[] frame) {
        public Vector3d pointAt(double u, double v) {
            Vector3d q = new Vector3d(frame[0]).fma(u, frame[1]).fma(v, frame[2]);
            if (back == null) {
                double w = (plane - tn.dot(q)) / tn.dot(frame[3]);
                return q.fma(w, frame[3]);
            }
            return back.transform(q.sub(pivot)).add(pivot);
        }

        public boolean covers(double u, double v) {
            if (u < box[0] - 1e-9 || u > box[1] + 1e-9 || v < box[2] - 1e-9 || v > box[3] + 1e-9) return false;
            int sign = 0;
            for (int i = 0; i < poly.size(); i++) {
                double[] a = poly.get(i), b = poly.get((i + 1) % poly.size());
                double cr = (b[0] - a[0]) * (v - a[1]) - (b[1] - a[1]) * (u - a[0]);
                if (Math.abs(cr) < 1e-12) continue;
                int sg = cr > 0 ? 1 : -1;
                if (sign == 0) sign = sg;
                else if (sg != sign) return false;
            }
            return true;
        }
    }

    public record Group<T extends MeshTri>(T first, Vector3d tn, double plane, List<List<double[]>> polys, List<Piece<T>> solid) {
    }

    // The piece cut to the shown pixels of its texture: rows of pixels (in the texture's own grid, so the cut follows
    // the pixels exactly however the face is turned or scaled), runs merged, alike rows merged. false = too many
    // pixels under it (a huge texture): the hole's own grid instead
    public static boolean texels(Piece<?> pc, MeshTex tex, List<List<double[]>> out) {
        double[] gr = tex.grid();
        double smin = Double.MAX_VALUE, smax = -Double.MAX_VALUE, tmin = Double.MAX_VALUE, tmax = -Double.MAX_VALUE;
        for (double[] v : pc.poly()) {
            smin = Math.min(smin, v[6]);
            smax = Math.max(smax, v[6]);
            tmin = Math.min(tmin, v[7]);
            tmax = Math.max(tmax, v[7]);
        }
        int i0 = (int) Math.floor((smin - gr[0]) / gr[1] + 1e-6), i1 = (int) Math.ceil((smax - gr[0]) / gr[1] - 1e-6);
        int j0 = (int) Math.floor((tmin - gr[2]) / gr[3] + 1e-6), j1 = (int) Math.ceil((tmax - gr[2]) / gr[3] - 1e-6);
        int w = i1 - i0, h = j1 - j0;
        if (w <= 0 || h <= 0) return true;
        if ((long) w * h > 65536) return false;
        boolean[][] on = new boolean[h][w];
        boolean all = true, none = true;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            boolean v = tex.opaque((float) (gr[0] + (i0 + i + 0.5) * gr[1]), (float) (gr[2] + (j0 + j + 0.5) * gr[3]));
            on[j][i] = v;
            all &= v;
            none &= !v;
        }
        if (none) return true;
        if (all) {
            out.add(pc.poly());
            return true;
        }
        int rowStart = 0;
        for (int j = 0; j <= h; j++) {
            if (j < h && j > rowStart && java.util.Arrays.equals(on[j], on[rowStart])) continue;
            if (j > rowStart) {
                boolean[] row = on[rowStart];
                double t0 = gr[2] + (j0 + rowStart) * gr[3], t1 = gr[2] + (j0 + j) * gr[3];
                for (int i = 0; i < w; i++) {
                    if (!row[i]) continue;
                    int e = i;
                    while (e + 1 < w && row[e + 1]) e++;
                    double s0 = gr[0] + (i0 + i) * gr[1], s1 = gr[0] + (i0 + e + 1) * gr[1];
                    List<double[]> r = cut(cut(cut(cut(pc.poly(), 6, Math.min(s0, s1), true), 6, Math.max(s0, s1), false), 7, Math.min(t0, t1), true), 7, Math.max(t0, t1), false);
                    if (some(r)) out.add(r);
                    i = e;
                }
            }
            rowStart = j;
        }
        return true;
    }

    // a polygon with no area or a sliver (a piece cut to a run of shown pixels it only touches, a triangle met along
    // its edge, a cut on the atlas's float UVs a hair off the texel's edge): it draws nothing, and is dropped. Its
    // thickness, area by half the perimeter, under 1/2000 block (1/125 of a texel)
    public static boolean some(List<double[]> r) {
        if (r.size() < 3) return false;
        double a = 0, per = 0;
        for (int i = 0; i < r.size(); i++) {
            double[] p = r.get(i), q = r.get((i + 1) % r.size());
            a += p[0] * q[1] - q[0] * p[1];
            per += Math.hypot(q[0] - p[0], q[1] - p[1]);
        }
        a = Math.abs(a) / 2;
        return a > 1e-7 && a / (per / 2) > 5e-4;
    }

    // the piece lies wholly on solid pieces of its group (the same plane)
    public static boolean overSolid(Group<?> g, Piece<?> pc) {
        if (g.solid().isEmpty()) return false;
        double[] cen = centroid(pc.poly());
        for (int s = 0; s <= pc.poly().size(); s++) {
            double[] sm = s == 0 ? cen : lerp(pc.poly().get(s - 1), cen, 0.05);
            boolean on = false;
            for (Piece<?> o : g.solid()) if (o.covers(sm[0], sm[1])) {
                on = true;
                break;
            }
            if (!on) return false;
        }
        return true;
    }

    static final double UNFOLD_MIN = 1e-6;
    // faces turned less than this from the hit one (cos 60 degrees) are projected, steeper ones unfolded
    static final double PROJECT_MIN = 0.5;

    public static <T extends MeshTri> List<Piece<T>> connectedPieces(List<Piece<T>> pieces,T seed,Vector3d[] frame,double half) {
        List<DecalSurface.Face> faces=new ArrayList<>();int root=-1;
        for(int i=0;i<pieces.size();i++) {
            var pc=pieces.get(i);if(pc.tri()==seed)root=i;
            List<Vector3d> points=new ArrayList<>();
            for(var point:pc.poly())points.add(new Vector3d(point[2],point[3],point[4]));
            faces.add(new DecalSurface.Face(points,pc.tn()));
        }
        var mappings=DecalSurface.unfold(faces,root,new DecalSurface.Frame(frame[0],frame[1],frame[2],frame[3]),half);
        List<Piece<T>> connected=new ArrayList<>();
        for(int i=0;i<pieces.size();i++) {
            var mapping=mappings[i];if(mapping==null)continue;var pc=pieces.get(i);
            List<double[]> poly=new ArrayList<>();
            for(var original:pc.poly()) {
                var point=original.clone();var world=new Vector3d(point[2],point[3],point[4]);
                point[0]=mapping.x(world);point[1]=mapping.y(world);poly.add(point);
            }
            poly=cut(cut(cut(cut(poly,0,-half,true),0,half,false),1,-half,true),1,half,false);
            if(poly.size()<3)continue;
            connected.add(new Piece<>(pc.tri(),poly,pc.tn(),pc.plane(),box2(poly),null,null,
                    new Vector3d[]{mapping.origin(),mapping.u(),mapping.v(),mapping.normal()}));
        }
        return connected;
    }

    public static <T extends MeshTri> Piece<T> piece(T t, Vector3d[] frame, double half, double depth, boolean scratch) {
        Vector3d world = frame[0], t1 = frame[1], t2 = frame[2], n = frame[3];
        Vector3d tn = t.normal();
        if (tn == null) return null;
        double f = tn.dot(n);
        if (!t.oneSided() && f < 0) {
            tn.negate();
            f = -f;
        }
        // faces turned away from the shooter (more than 90 degrees) are not under the hole
        if (f < -1e-3) return null;
        // a scratch stays on its face: not over an edge, a bevel or a step
        if (scratch && f < 0.985) return null;
        // the triangle in the slab as deep as the hole is wide around the hit point
        List<double[]> poly = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            Vector3d c = t.corner(i);
            poly.add(new double[] {0, 0, c.x, c.y, c.z, new Vector3d(c).sub(world).dot(n), t.uv()[i * 2], t.uv()[i * 2 + 1]});
        }
        poly = cut(poly, 5, -depth, true);
        poly = cut(poly, 5, depth, false);
        if (poly.size() < 3) return null;
        double plane = tn.dot(t.corner(0));
        org.joml.Quaterniond back = null;
        Vector3d pivot = null;
        Vector3d e = new Vector3d(n).cross(tn);
        double ee = e.lengthSquared();
        double wmin = Double.MAX_VALUE, wmax = -Double.MAX_VALUE;
        for (double[] v : poly) {
            wmin = Math.min(wmin, v[5]);
            wmax = Math.max(wmax, v[5]);
        }
        boolean steep = ee > UNFOLD_MIN && f < PROJECT_MIN;
        // a steep face away from the line it shares with the hit face's plane (not over an edge of it): left out
        if (steep && (wmin > 1e-3 || wmax < -1e-3)) return null;
        if (steep) {
            // the line both planes share: unfold about it
            double dA = n.dot(world);
            pivot = new Vector3d(tn).cross(e).mul(dA).add(new Vector3d(e).cross(n).mul(plane)).div(ee);
            org.joml.Quaterniond turn = new org.joml.Quaterniond().rotateTo(tn.x, tn.y, tn.z, n.x, n.y, n.z);
            back = new org.joml.Quaterniond(turn).invert();
            for (double[] v : poly) {
                Vector3d q = turn.transform(new Vector3d(v[2], v[3], v[4]).sub(pivot)).add(pivot).sub(world);
                v[0] = q.dot(t1);
                v[1] = q.dot(t2);
            }
        } else {
            for (double[] v : poly) {
                Vector3d q = new Vector3d(v[2], v[3], v[4]).sub(world);
                v[0] = q.dot(t1);
                v[1] = q.dot(t2);
            }
        }
        poly = cut(poly, 0, -half, true);
        poly = cut(poly, 0, half, false);
        poly = cut(poly, 1, -half, true);
        poly = cut(poly, 1, half, false);
        if (poly.size() < 3) return null;
        return new Piece<>(t, poly, tn, plane, box2(poly), back, pivot, frame);
    }

    // the polygon's part on one side of a plane across component ax (keep >= value when above); every component
    // carried along
    public static List<double[]> cut(List<double[]> poly, int ax, double value, boolean above) {
        List<double[]> out = new ArrayList<>(poly.size() + 2);
        for (int i = 0; i < poly.size(); i++) {
            double[] a = poly.get(i), b = poly.get((i + 1) % poly.size());
            double da = above ? a[ax] - value : value - a[ax], db = above ? b[ax] - value : value - b[ax];
            if (da >= 0) out.add(a);
            if ((da >= 0) != (db >= 0)) {
                double t = da / (da - db);
                double[] m = new double[a.length];
                for (int j = 0; j < a.length; j++) m[j] = a[j] + (b[j] - a[j]) * t;
                out.add(m);
            }
        }
        return out;
    }

    public static double[] box2(List<double[]> poly) {
        double[] b = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] v : poly) {
            b[0] = Math.min(b[0], v[0]);
            b[1] = Math.max(b[1], v[0]);
            b[2] = Math.min(b[2], v[1]);
            b[3] = Math.max(b[3], v[1]);
        }
        return b;
    }

    public static double[] centroid(List<double[]> poly) {
        double[] c = new double[poly.get(0).length];
        for (double[] p : poly) for (int i = 0; i < c.length; i++) c[i] += p[i];
        for (int i = 0; i < c.length; i++) c[i] /= poly.size();
        return c;
    }

    public static double[] lerp(double[] a, double[] b, double t) {
        double[] c = new double[a.length];
        for (int i = 0; i < c.length; i++) c[i] = a[i] + (b[i] - a[i]) * t;
        return c;
    }

    // a cell is shown where the piece shows a pixel under its centre (or under a point of it on the piece); a cell
    // off the piece altogether counts as shown (it is cut to the piece anyway)
    public static boolean cellShown(Piece<?> pc, double cx, double cy, double cs) {
        double[][] at = {{0, 0}, {-0.3, -0.3}, {0.3, -0.3}, {0.3, 0.3}, {-0.3, 0.3}};
        for (double[] k : at) {
            double u = cx + k[0] * cs, v = cy + k[1] * cs;
            if (!pc.covers(u, v)) continue;
            double[] wt = pc.tri().weights(pc.pointAt(u, v), 1e-4);
            return wt == null || pc.tri().opaqueAt(wt);
        }
        return true;
    }

    // see-through pixels with no grid of the texture's own: rows of shown cells (cs, on the hole's grid), alike rows
    // merged, into polys
    public static void cells(Piece<?> pc, double half, double cs, List<List<double[]>> polys) {
        int i0 = (int) Math.floor((pc.box()[0] + half) / cs), i1 = (int) Math.ceil((pc.box()[1] + half) / cs);
        int j0 = (int) Math.floor((pc.box()[2] + half) / cs), j1 = (int) Math.ceil((pc.box()[3] + half) / cs);
        boolean[][] on = new boolean[Math.max(0, j1 - j0)][Math.max(0, i1 - i0)];
        boolean all = true;
        for (int j = j0; j < j1; j++) for (int i = i0; i < i1; i++) {
            boolean v = cellShown(pc, -half + (i + 0.5) * cs, -half + (j + 0.5) * cs, cs);
            on[j - j0][i - i0] = v;
            all &= v;
        }
        if (all) {
            polys.add(pc.poly());
        } else {
            int rowStart = j0;
            for (int j = j0; j <= j1; j++) {
                if (j < j1 && j > rowStart && java.util.Arrays.equals(on[j - j0], on[rowStart - j0])) continue;
                if (j > rowStart) {
                    boolean[] row = on[rowStart - j0];
                    for (int i = 0; i < row.length; i++) {
                        if (!row[i]) continue;
                        int e = i;
                        while (e + 1 < row.length && row[e + 1]) e++;
                        double x0 = -half + (i0 + i) * cs, x1 = -half + (i0 + e + 1) * cs;
                        double y0 = -half + rowStart * cs, y1 = -half + j * cs;
                        List<double[]> r = cut(cut(cut(cut(pc.poly(), 0, x0, true), 0, x1, false), 1, y0, true), 1, y1, false);
                        if (some(r)) polys.add(r);
                        i = e;
                    }
                }
                rowStart = j;
            }
        }
    }

    // the hole's place: the middle of its polygons
    public static Vector3d middle(List<List<double[]>> polys) {
        double cx = 0, cy = 0, cz = 0;
        int n = 0;
        for (List<double[]> pl : polys) for (double[] v : pl) {
            cx += v[2];
            cy += v[3];
            cz += v[4];
            n++;
        }
        Vector3d at = new Vector3d(cx / n, cy / n, cz / n);
        return at;
    }

    // the polygons for drawing: the plane's normal tn, then per polygon its size and per vertex x, y, z from at, the hole
    // texture's u, v (turn) and alpha
    public static float[] pack(List<List<double[]>> polys, Vector3d tn, Vector3d at, int turn, double half) {
        int count = 3;
        for (List<double[]> pl : polys) count += 1 + pl.size() * 6;
        float[] mesh = new float[count];
        mesh[0] = (float) tn.x;
        mesh[1] = (float) tn.y;
        mesh[2] = (float) tn.z;
        int k = 3;
        for (List<double[]> pl : polys) {
            mesh[k++] = pl.size();
            for (double[] v : pl) {
                float[] uv = holeUv(turn, (float) ((v[0] + half) / (2 * half)), (float) ((v[1] + half) / (2 * half)));
                float tu = uv[0], tv = uv[1];
                mesh[k++] = (float) (v[2] - at.x);
                mesh[k++] = (float) (v[3] - at.y);
                mesh[k++] = (float) (v[4] - at.z);
                mesh[k++] = tu;
                mesh[k++] = 1F - tv;
                mesh[k++] = v.length > ALPHA ? (float) v[ALPHA] : 1F;
            }
        }
        return mesh;
    }

    public static List<Vector3d> square(Vector3d at, Vector3d t1, Vector3d t2, double x0, double x1, double y0, double y1) {
        List<Vector3d> out = new ArrayList<>();
        double[][] c = {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}};
        for (double[] k : c) out.add(new Vector3d(at).fma(k[0], t1).fma(k[1], t2));
        return out;
    }

    // the polygon cut to the inside of a convex outline in the same plane
    public static List<Vector3d> clip(List<Vector3d> poly, List<Vector3d> outline, Vector3d normal) {
        if (outline.size() < 3) return List.of();
        Vector3d centre = new Vector3d();
        for (Vector3d p : outline) centre.add(p);
        centre.div(outline.size());
        for (int i = 0; i < outline.size() && !poly.isEmpty(); i++) {
            Vector3d a = outline.get(i), b = outline.get((i + 1) % outline.size());
            Vector3d edge = new Vector3d(b).sub(a);
            Vector3d in = new Vector3d(normal).cross(edge);
            if (in.dot(new Vector3d(centre).sub(a)) < 0) in.negate();
            List<Vector3d> next = new ArrayList<>();
            for (int j = 0; j < poly.size(); j++) {
                Vector3d p = poly.get(j), r = poly.get((j + 1) % poly.size());
                double sp = in.dot(new Vector3d(p).sub(a)), sr = in.dot(new Vector3d(r).sub(a));
                if (sp >= 0) next.add(p);
                if ((sp >= 0) != (sr >= 0)) next.add(new Vector3d(p).lerp(r, sp / (sp - sr)));
            }
            poly = next;
        }
        return poly;
    }

    // a cut polygon as x, y, z from the hole's centre and the hole texture's u, v (turned / mirrored like quad())
    public static void addPoly(List<double[]> polys, List<Vector3d> poly, Vector3d at, Vector3d t1, Vector3d t2, double half, int turn) {
        if (poly.size() < 3) return;
        // a piece cut down to a line or a point (a face's edge touching the hole) draws nothing
        Vector3d area = new Vector3d();
        for (int i = 1; i + 1 < poly.size(); i++)
            area.add(new Vector3d(poly.get(i)).sub(poly.get(0)).cross(new Vector3d(poly.get(i + 1)).sub(poly.get(0))));
        if (area.length() < 1e-9) return;
        double[] out = new double[poly.size() * 6];
        int k = 0;
        for (Vector3d p : poly) {
            Vector3d r = new Vector3d(p).sub(at);
            float[] uv = holeUv(turn, (float) ((r.dot(t1) + half) / (2 * half)), (float) ((r.dot(t2) + half) / (2 * half)));
            float tu = uv[0], tv = uv[1];
            out[k++] = r.x;
            out[k++] = r.y;
            out[k++] = r.z;
            out[k++] = tu;
            out[k++] = 1F - tv;
            out[k++] = 1;
        }
        polys.add(out);
    }
}
