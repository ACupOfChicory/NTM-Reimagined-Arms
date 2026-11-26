package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

// B1: a bullet hole's polygons before the move and after it. Tracers' piece, connectedPieces, texels, some, overSolid,
// cut, box2, centroid, lerp, cellShown, square, clip, addPoly, holeUv and turned, drawnHole's rows of shown cells and its
// middle and packing, and RenderedMesh.Tri's corner, normal, weights, opaqueAt, closest and cross, all as they were at
// cab3967 word for word (Old below; the Tri's methods on a record of its own, OT) against core's HolePieces and MeshTri on
// RenderedMesh.Tri. Random triangles round a hit (on the hit face's plane, turned, steep, edge on, behind, degenerate,
// touching the square's edge exactly, NaN and ±0.0 in corners and uv), frames on the axes and turned, sizes, scratch,
// textures with a pixel grid and without, all shown, none shown, huge grids; every double and float compared by its raw
// bits, null and thrown alike.
class HolePiecesSameTest {
    static final class Old {
        static Object scratch;
        private static final int SCRATCH_TURN = 1000, VARIANT_SHIFT = 11, TURN_MASK = (1 << VARIANT_SHIFT) - 1;
        private static final int ALPHA = 8;

        // one OT per triangle, so the old side makes nothing the old code did not (allocatesAsBefore)
        static final java.util.IdentityHashMap<RenderedMesh.Tri, OT> OTS = new java.util.IdentityHashMap<>();

        static OT ot(RenderedMesh.Tri t) {
            OT o = OTS.get(t);
            if (o == null) OTS.put(t, o = new OT(t.p(), t.uv(), t.tex()));
            return o;
        }

        // RenderedMesh.Tri at cab3967, its methods word for word (meets left out: it reads AABB, not moved)
        record OT(double[] p, float[] uv, RenderedMesh.Tex tex) {
            public Vector3d corner(int i) {
                return new Vector3d(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
            }

            public @Nullable Vector3d normal() {
                Vector3d a = corner(0), n = corner(1).sub(a).cross(corner(2).sub(a));
                return n.lengthSquared() < 1e-14 ? null : n.normalize();
            }


            // barycentric weights of a point in the triangle's plane (null when outside it, by more than eps)
            public double @Nullable [] weights(Vector3d pt, double eps) {
                // as JOML's sub and dot work them out (fused multiply-adds, the same order), without new vectors
                double ax = p[0], ay = p[1], az = p[2];
                double e0x = p[3] - ax, e0y = p[4] - ay, e0z = p[5] - az, e1x = p[6] - ax, e1y = p[7] - ay, e1z = p[8] - az;
                double e2x = pt.x - ax, e2y = pt.y - ay, e2z = pt.z - az;
                double d00 = dot(e0x, e0y, e0z, e0x, e0y, e0z), d01 = dot(e0x, e0y, e0z, e1x, e1y, e1z), d11 = dot(e1x, e1y, e1z, e1x, e1y, e1z);
                double d20 = dot(e2x, e2y, e2z, e0x, e0y, e0z), d21 = dot(e2x, e2y, e2z, e1x, e1y, e1z);
                double den = d00 * d11 - d01 * d01;
                if (Math.abs(den) < 1e-18) return null;
                double wb = (d11 * d20 - d01 * d21) / den, wc = (d00 * d21 - d01 * d20) / den, wa = 1 - wb - wc;
                if (wa < -eps || wb < -eps || wc < -eps) return null;
                return new double[] {wa, wb, wc};
            }

            private static double dot(double x, double y, double z, double vx, double vy, double vz) {
                return org.joml.Math.fma(x, vx, org.joml.Math.fma(y, vy, z * vz));
            }

            public boolean opaqueAt(double[] w) {
                float u = (float) (w[0] * uv[0] + w[1] * uv[2] + w[2] * uv[4]);
                float v = (float) (w[0] * uv[1] + w[1] * uv[3] + w[2] * uv[5]);
                return tex.opaque(u, v);
            }

            // the point of the triangle nearest to pt (C. Ericson, Real-Time Collision Detection, 5.1.5)
            public Vector3d closest(Vector3d pt) {
                Vector3d a = corner(0), b = corner(1), c = corner(2);
                Vector3d ab = new Vector3d(b).sub(a), ac = new Vector3d(c).sub(a), ap = new Vector3d(pt).sub(a);
                double d1 = ab.dot(ap), d2 = ac.dot(ap);
                if (d1 <= 0 && d2 <= 0) return a;
                Vector3d bp = new Vector3d(pt).sub(b);
                double d3 = ab.dot(bp), d4 = ac.dot(bp);
                if (d3 >= 0 && d4 <= d3) return b;
                double vc = d1 * d4 - d3 * d2;
                if (vc <= 0 && d1 >= 0 && d3 <= 0) return a.fma(d1 / (d1 - d3), ab);
                Vector3d cp = new Vector3d(pt).sub(c);
                double d5 = ab.dot(cp), d6 = ac.dot(cp);
                if (d6 >= 0 && d5 <= d6) return c;
                double vb = d5 * d2 - d1 * d6;
                if (vb <= 0 && d2 >= 0 && d6 <= 0) return a.fma(d2 / (d2 - d6), ac);
                double va = d3 * d6 - d5 * d4;
                if (va <= 0 && d4 - d3 >= 0 && d5 - d6 >= 0) return b.fma((d4 - d3) / ((d4 - d3) + (d5 - d6)), new Vector3d(c).sub(b));
                double den = 1 / (va + vb + vc);
                return a.fma(vb * den, ab).fma(vc * den, ac);
            }

            // where the line from o along d meets it, as a distance along d; NaN = it does not
            public double cross(Vector3d o, Vector3d d) {
                double ax = p[0], ay = p[1], az = p[2];
                double e1x = p[3] - ax, e1y = p[4] - ay, e1z = p[5] - az, e2x = p[6] - ax, e2y = p[7] - ay, e2z = p[8] - az;
                // h = d x e2 (JOML's cross: fma(y, v.z, -z * v.y) ...)
                double hx = org.joml.Math.fma(d.y, e2z, -d.z * e2y), hy = org.joml.Math.fma(d.z, e2x, -d.x * e2z), hz = org.joml.Math.fma(d.x, e2y, -d.y * e2x);
                double det = dot(e1x, e1y, e1z, hx, hy, hz);
                if (Math.abs(det) < 1e-12) return Double.NaN;
                double f = 1 / det;
                double sx = o.x - ax, sy = o.y - ay, sz = o.z - az;
                double u = f * dot(sx, sy, sz, hx, hy, hz);
                if (u < -1e-6 || u > 1 + 1e-6) return Double.NaN;
                double qx = org.joml.Math.fma(sy, e1z, -sz * e1y), qy = org.joml.Math.fma(sz, e1x, -sx * e1z), qz = org.joml.Math.fma(sx, e1y, -sy * e1x);
                double v = f * dot(d.x, d.y, d.z, qx, qy, qz);
                if (v < -1e-6 || u + v > 1 + 1e-6) return Double.NaN;
                return f * dot(e2x, e2y, e2z, qx, qy, qz);
            }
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
        private record Piece(RenderedMesh.Tri tri, List<double[]> poly, Vector3d tn, double plane, double[] box, org.joml.Quaterniond back, Vector3d pivot,
                Vector3d[] frame) {
            Vector3d pointAt(double u, double v) {
                Vector3d q = new Vector3d(frame[0]).fma(u, frame[1]).fma(v, frame[2]);
                if (back == null) {
                    double w = (plane - tn.dot(q)) / tn.dot(frame[3]);
                    return q.fma(w, frame[3]);
                }
                return back.transform(q.sub(pivot)).add(pivot);
            }

            boolean covers(double u, double v) {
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

        private record Group(RenderedMesh.Tri first, Vector3d tn, double plane, List<List<double[]>> polys, List<Piece> solid) {
        }

        // The piece cut to the shown pixels of its texture: rows of pixels (in the texture's own grid, so the cut follows
        // the pixels exactly however the face is turned or scaled), runs merged, alike rows merged. false = too many
        // pixels under it (a huge texture): the hole's own grid instead
        private static boolean texels(Piece pc, RenderedMesh.Tex tex, List<List<double[]>> out) {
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
        static boolean some(List<double[]> r) {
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
        private static boolean overSolid(Group g, Piece pc) {
            if (g.solid().isEmpty()) return false;
            double[] cen = centroid(pc.poly());
            for (int s = 0; s <= pc.poly().size(); s++) {
                double[] sm = s == 0 ? cen : lerp(pc.poly().get(s - 1), cen, 0.05);
                boolean on = false;
                for (Piece o : g.solid()) if (o.covers(sm[0], sm[1])) {
                    on = true;
                    break;
                }
                if (!on) return false;
            }
            return true;
        }

        private static final double UNFOLD_MIN = 1e-6;
        // faces turned less than this from the hit one (cos 60 degrees) are projected, steeper ones unfolded
        private static final double PROJECT_MIN = 0.5;

        private static List<Piece> connectedPieces(List<Piece> pieces,RenderedMesh.Tri seed,Vector3d[] frame,double half) {
            List<DecalSurface.Face> faces=new ArrayList<>();int root=-1;
            for(int i=0;i<pieces.size();i++) {
                var pc=pieces.get(i);if(pc.tri()==seed)root=i;
                List<Vector3d> points=new ArrayList<>();
                for(var point:pc.poly())points.add(new Vector3d(point[2],point[3],point[4]));
                faces.add(new DecalSurface.Face(points,pc.tn()));
            }
            var mappings=DecalSurface.unfold(faces,root,new DecalSurface.Frame(frame[0],frame[1],frame[2],frame[3]),half);
            List<Piece> connected=new ArrayList<>();
            for(int i=0;i<pieces.size();i++) {
                var mapping=mappings[i];if(mapping==null)continue;var pc=pieces.get(i);
                List<double[]> poly=new ArrayList<>();
                for(var original:pc.poly()) {
                    var point=original.clone();var world=new Vector3d(point[2],point[3],point[4]);
                    point[0]=mapping.x(world);point[1]=mapping.y(world);poly.add(point);
                }
                poly=cut(cut(cut(cut(poly,0,-half,true),0,half,false),1,-half,true),1,half,false);
                if(poly.size()<3)continue;
                connected.add(new Piece(pc.tri(),poly,pc.tn(),pc.plane(),box2(poly),null,null,
                        new Vector3d[]{mapping.origin(),mapping.u(),mapping.v(),mapping.normal()}));
            }
            return connected;
        }

        private static Piece piece(RenderedMesh.Tri t, Vector3d[] frame, double half, double depth) {
            Vector3d world = frame[0], t1 = frame[1], t2 = frame[2], n = frame[3];
            Vector3d tn = ot(t).normal();
            if (tn == null) return null;
            double f = tn.dot(n);
            if (!t.oneSided() && f < 0) {
                tn.negate();
                f = -f;
            }
            // faces turned away from the shooter (more than 90 degrees) are not under the hole
            if (f < -1e-3) return null;
            // a scratch stays on its face: not over an edge, a bevel or a step
            if (scratch != null && f < 0.985) return null;
            // the triangle in the slab as deep as the hole is wide around the hit point
            List<double[]> poly = new ArrayList<>(3);
            for (int i = 0; i < 3; i++) {
                Vector3d c = ot(t).corner(i);
                poly.add(new double[] {0, 0, c.x, c.y, c.z, new Vector3d(c).sub(world).dot(n), t.uv()[i * 2], t.uv()[i * 2 + 1]});
            }
            poly = cut(poly, 5, -depth, true);
            poly = cut(poly, 5, depth, false);
            if (poly.size() < 3) return null;
            double plane = tn.dot(ot(t).corner(0));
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
            return new Piece(t, poly, tn, plane, box2(poly), back, pivot, frame);
        }

        // the polygon's part on one side of a plane across component ax (keep >= value when above); every component
        // carried along
        private static List<double[]> cut(List<double[]> poly, int ax, double value, boolean above) {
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

        private static double[] box2(List<double[]> poly) {
            double[] b = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
            for (double[] v : poly) {
                b[0] = Math.min(b[0], v[0]);
                b[1] = Math.max(b[1], v[0]);
                b[2] = Math.min(b[2], v[1]);
                b[3] = Math.max(b[3], v[1]);
            }
            return b;
        }

        private static double[] centroid(List<double[]> poly) {
            double[] c = new double[poly.get(0).length];
            for (double[] p : poly) for (int i = 0; i < c.length; i++) c[i] += p[i];
            for (int i = 0; i < c.length; i++) c[i] /= poly.size();
            return c;
        }

        private static double[] lerp(double[] a, double[] b, double t) {
            double[] c = new double[a.length];
            for (int i = 0; i < c.length; i++) c[i] = a[i] + (b[i] - a[i]) * t;
            return c;
        }

        // a cell is shown where the piece shows a pixel under its centre (or under a point of it on the piece); a cell
        // off the piece altogether counts as shown (it is cut to the piece anyway)
        private static boolean cellShown(Piece pc, double cx, double cy, double cs) {
            double[][] at = {{0, 0}, {-0.3, -0.3}, {0.3, -0.3}, {0.3, 0.3}, {-0.3, 0.3}};
            for (double[] k : at) {
                double u = cx + k[0] * cs, v = cy + k[1] * cs;
                if (!pc.covers(u, v)) continue;
                double[] wt = ot(pc.tri()).weights(pc.pointAt(u, v), 1e-4);
                return wt == null || ot(pc.tri()).opaqueAt(wt);
            }
            return true;
        }

        private static List<Vector3d> square(Vector3d at, Vector3d t1, Vector3d t2, double x0, double x1, double y0, double y1) {
            List<Vector3d> out = new ArrayList<>();
            double[][] c = {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}};
            for (double[] k : c) out.add(new Vector3d(at).fma(k[0], t1).fma(k[1], t2));
            return out;
        }

        // the polygon cut to the inside of a convex outline in the same plane
        private static List<Vector3d> clip(List<Vector3d> poly, List<Vector3d> outline, Vector3d normal) {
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
        private static void addPoly(List<double[]> polys, List<Vector3d> poly, Vector3d at, Vector3d t1, Vector3d t2, double half, int turn) {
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

        // drawnHole's rows of shown cells at cab3967, word for word, in a method of its own
        static void cells(Piece pc, double half, double cs, Group g) {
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
                g.polys().add(pc.poly());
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
                            if (some(r)) g.polys().add(r);
                            i = e;
                        }
                    }
                    rowStart = j;
                }
            }
        }

        // drawnHole's middle and packing at cab3967, word for word
        static Vector3d middle(Group g) {
            double cx = 0, cy = 0, cz = 0;
            int n = 0;
            for (List<double[]> pl : g.polys()) for (double[] v : pl) {
                cx += v[2];
                cy += v[3];
                cz += v[4];
                n++;
            }
            Vector3d at = new Vector3d(cx / n, cy / n, cz / n);
            return at;
        }

        static float[] pack(Group g, Vector3d at, int turn, double half) {
            int count = 3;
            for (List<double[]> pl : g.polys()) count += 1 + pl.size() * 6;
            float[] mesh = new float[count];
            mesh[0] = (float) g.tn().x;
            mesh[1] = (float) g.tn().y;
            mesh[2] = (float) g.tn().z;
            int k = 3;
            for (List<double[]> pl : g.polys()) {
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
    }

    // a texture: shown where a hash of its pixel says so (share of shown pixels `share`), its grid or none
    record Tex(long salt, double share, double[] grid, boolean see) implements RenderedMesh.Tex {
        public boolean opaque(float u, float v) {
            if (share >= 1) return true;
            if (share <= 0) return false;
            double cu = grid == null ? 1 / 16.0 : grid[1], cv = grid == null ? 1 / 16.0 : grid[3];
            long h = salt ^ (long) Math.floor(u / cu) * 0x9E3779B97F4A7C15L ^ (long) Math.floor(v / cv) * 0xC2B2AE3D27D4EB4FL;
            h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
            return ((h >>> 11) & 1023) < share * 1024;
        }

        public boolean seeThrough() {
            return see;
        }

        public double[] grid() {
            return grid;
        }
    }

    private SplittableRandom r;
    private final StringBuilder a = new StringBuilder(), b = new StringBuilder();
    private long steps, pieces, steep, cellsCut, texelsCut, huge, nans, touching, degenerate, snapped, nullWeights, alpha;

    private double d(double lo, double hi) {
        return lo + (hi - lo) * r.nextDouble();
    }

    private double odd(double x) {
        int k = r.nextInt(200);
        if (k == 0) {
            nans++;
            return Double.NaN;
        }
        if (k == 1) return -0.0;
        if (k == 2) return 0.0;
        return x;
    }

    private Vector3d unit() {
        if (r.nextInt(3) == 0) {
            Vector3d v = new Vector3d();
            v.setComponent(r.nextInt(3), r.nextBoolean() ? 1 : -1);
            return v;
        }
        return new Vector3d(d(-1, 1), d(-1, 1), d(-1, 1)).normalize();
    }

    private RenderedMesh.Tex tex() {
        return switch (r.nextInt(8)) {
            case 0 -> RenderedMesh.OPAQUE;
            case 1 -> new Tex(r.nextLong(), 1, null, false);
            case 2 -> new Tex(r.nextLong(), r.nextBoolean() ? 0 : 0.5, new double[] {r.nextBoolean() ? 0 : d(0, 0.5), 1 / 16.0, r.nextBoolean() ? 0 : d(0, 0.5), 1 / 16.0}, true);
            case 3 -> new Tex(r.nextLong(), 1, new double[] {0, 1 / 16.0, 0, 1 / 32.0}, true);
            case 4 -> {
                huge++;
                yield new Tex(r.nextLong(), 0.5, new double[] {0, 1e-4, 0, 1e-4}, true);
            }
            case 5 -> new Tex(r.nextLong(), d(0.1, 0.9), null, true);
            default -> new Tex(r.nextLong(), d(0.1, 0.9), new double[] {d(-0.1, 0.1), 1 / d(8, 64), d(-0.1, 0.1), 1 / d(8, 64)}, true);
        };
    }

    // a triangle round the hit: on the face's plane, a little off it, turned, steep, edge on, degenerate, a corner on
    // the square's edge
    private RenderedMesh.Tri tri(Vector3d[] f, double half) {
        Vector3d w = f[0], t1 = f[1], t2 = f[2], n = f[3];
        double[] p = new double[9];
        int kind = r.nextInt(8);
        Vector3d tilt = new Vector3d(n).mul(kind == 1 ? d(-0.2, 0.2) : kind >= 2 && kind <= 3 ? d(-3, 3) : 0);
        for (int i = 0; i < 3; i++) {
            double x = d(-2.5, 2.5) * half, y = d(-2.5, 2.5) * half, z = kind == 4 ? d(-0.3, 0.3) : kind == 5 ? d(-2, 2) * half : 0;
            Vector3d c = new Vector3d(w).fma(x, t1).fma(y, t2).fma(z, n).fma(kind >= 1 && kind <= 3 ? (i == 0 ? 1 : -1) * r.nextDouble() : 0, tilt);
            p[i * 3] = c.x;
            p[i * 3 + 1] = c.y;
            p[i * 3 + 2] = c.z;
        }
        if (kind == 6) {
            // a corner exactly on the square's edge (or its corner)
            touching++;
            Vector3d c = new Vector3d(w).fma(r.nextBoolean() ? half : -half, t1).fma(r.nextBoolean() ? half : r.nextBoolean() ? -half : d(-half, half), t2);
            p[0] = c.x;
            p[1] = c.y;
            p[2] = c.z;
            if (r.nextBoolean()) {
                // an edge along the square's edge
                Vector3d e = new Vector3d(w).fma(half, t1).fma(-half, t2), g = new Vector3d(w).fma(half, t1).fma(half, t2);
                p[0] = e.x; p[1] = e.y; p[2] = e.z;
                p[3] = g.x; p[4] = g.y; p[5] = g.z;
            }
        }
        if (kind == 7) {
            // no area: two corners the same, or three on a line
            degenerate++;
            int s = r.nextInt(3);
            for (int i = 0; i < 3; i++) p[s * 3 + i] = r.nextBoolean() ? p[((s + 1) % 3) * 3 + i] : (p[((s + 1) % 3) * 3 + i] + p[((s + 2) % 3) * 3 + i]) / 2;
        }
        for (int i = 0; i < 9; i++) p[i] = odd(p[i]);
        float[] uv = new float[6];
        double u0 = d(0, 1), v0 = d(0, 1), su = d(0.2, 3), sv = d(0.2, 3);
        for (int i = 0; i < 3; i++) {
            Vector3d q = new Vector3d(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).sub(w);
            uv[i * 2] = (float) odd(u0 + q.dot(t1) * su);
            uv[i * 2 + 1] = (float) odd(v0 + q.dot(t2) * sv);
        }
        if (r.nextInt(4) == 0) {
            // corners on pixel edges (1/16, the grids' own size in most textures here)
            snapped++;
            for (int i = 0; i < 6; i++) uv[i] = (float) (Math.round(uv[i] * 16) / 16.0);
        }
        return new RenderedMesh.Tri(p, uv, tex(), r.nextBoolean(), false, null, null);
    }

    // raw bits (±0.0 apart), but a NaN as NaN: the sign and payload of a NaN out of arithmetic are not Java's to say,
    // and the same expression gives 7ff8... interpreted and fff8... compiled
    private static void put(StringBuilder s, double x) {
        if (Double.isNaN(x)) s.append("NaN,");
        else s.append(Long.toHexString(Double.doubleToRawLongBits(x))).append(',');
    }

    private static void put(StringBuilder s, float x) {
        if (Float.isNaN(x)) s.append("NaN,");
        else s.append(Integer.toHexString(Float.floatToRawIntBits(x))).append(',');
    }

    private static void put(StringBuilder s, double[] x) {
        if (x == null) {
            s.append("null;");
            return;
        }
        s.append('[');
        for (double v : x) put(s, v);
        s.append(']');
    }

    private static void put(StringBuilder s, float[] x) {
        if (x == null) {
            s.append("null;");
            return;
        }
        s.append('[');
        for (float v : x) put(s, v);
        s.append(']');
    }

    private static void put(StringBuilder s, Vector3d v) {
        if (v == null) {
            s.append("null;");
            return;
        }
        put(s, v.x);
        put(s, v.y);
        put(s, v.z);
        s.append(';');
    }

    private static void polys(StringBuilder s, List<? extends List<double[]>> ps) {
        s.append('{').append(ps.size()).append(':');
        for (List<double[]> p : ps) poly(s, p);
        s.append('}');
    }

    private static void poly(StringBuilder s, List<double[]> p) {
        s.append('<').append(p.size()).append(':');
        for (double[] v : p) put(s, v);
        s.append('>');
    }

    private static void v3s(StringBuilder s, List<Vector3d> p) {
        s.append('<').append(p.size()).append(':');
        for (Vector3d v : p) put(s, v);
        s.append('>');
    }

    private static void piece(StringBuilder s, RenderedMesh.Tri tri, List<double[]> poly, Vector3d tn, double plane, double[] box,
            org.joml.Quaterniond back, Vector3d pivot, Vector3d[] frame, Vector3d[] given) {
        s.append("P").append(System.identityHashCode(tri)).append(':');
        poly(s, poly);
        put(s, tn);
        put(s, plane);
        put(s, box);
        if (back == null) s.append("noback;");
        else {
            put(s, back.x);
            put(s, back.y);
            put(s, back.z);
            put(s, back.w);
        }
        put(s, pivot);
        s.append(frame == given ? "given;" : "own;");
        for (Vector3d v : frame) put(s, v);
    }

    private static void oldPiece(StringBuilder s, Old.Piece p, Vector3d[] given) {
        if (p == null) s.append("nopiece;");
        else piece(s, p.tri(), p.poly(), p.tn(), p.plane(), p.box(), p.back(), p.pivot(), p.frame(), given);
    }

    private static void newPiece(StringBuilder s, HolePieces.Piece<RenderedMesh.Tri> p, Vector3d[] given) {
        if (p == null) s.append("nopiece;");
        else piece(s, p.tri(), p.poly(), p.tn(), p.plane(), p.box(), p.back(), p.pivot(), p.frame(), given);
    }

    private static void thrown(StringBuilder s, RuntimeException e) {
        s.append("threw ").append(e.getClass().getName()).append(';');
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

    // one hit: its frame, triangles, pieces and everything made of them, old and new side by side
    private void hit() {
        Vector3d n = unit(), t1;
        if (Math.abs(n.x) + Math.abs(n.y) + Math.abs(n.z) == 1 && r.nextBoolean()) {
            t1 = new Vector3d(n.z, n.x, n.y);
        } else {
            t1 = new Vector3d(n).cross(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0)).normalize();
        }
        Vector3d t2 = new Vector3d(n).cross(t1);
        if (r.nextBoolean()) t2.negate();
        Vector3d w = new Vector3d(d(-40, 40), d(-5, 90), d(-40, 40));
        if (r.nextInt(4) == 0) w.set(Math.floor(w.x), Math.floor(w.y), Math.floor(w.z));
        Vector3d[] f = {w, t1, t2, n};
        double half = r.nextInt(5) == 0 ? d(0.005, 0.02) : d(0.02, 0.3);
        double depth = r.nextInt(4) == 0 ? 2e-3 : Math.max(1.5 * half, 0.1);
        boolean scr = r.nextInt(6) == 0;
        Old.scratch = scr ? new Object() : null;
        int count = 1 + r.nextInt(14);
        List<RenderedMesh.Tri> tris = new ArrayList<>();
        for (int i = 0; i < count; i++) tris.add(tri(f, half));

        // the triangles' own methods
        for (RenderedMesh.Tri t : tris) {
            Old.OT o = Old.ot(t);
            Vector3d pt = new Vector3d(w).fma(d(-2, 2) * half, t1).fma(d(-2, 2) * half, t2).fma(d(-0.01, 0.01), n);
            Vector3d dir = r.nextInt(5) == 0 ? new Vector3d(n).negate() : unit();
            double eps = r.nextBoolean() ? 1e-4 : 1e-6;
            int ci = r.nextInt(3);
            double[] wr = {odd(d(-0.2, 1.2)), d(-0.2, 1.2), d(-0.2, 1.2)};
            MeshTri m = t;
            put(a, o.corner(ci));
            put(b, m.corner(ci));
            put(a, o.normal());
            put(b, m.normal());
            double[] wa = o.weights(pt, eps), wb = m.weights(pt, eps);
            put(a, wa);
            put(b, wb);
            if (wa != null) a.append(o.opaqueAt(wa));
            if (wb != null) b.append(m.opaqueAt(wb));
            a.append(o.opaqueAt(wr));
            b.append(m.opaqueAt(wr));
            put(a, o.closest(pt));
            put(b, m.closest(pt));
            put(a, o.cross(pt, dir));
            put(b, m.cross(pt, dir));
        }
        check("triangle methods");

        // pieces
        List<Old.Piece> op = new ArrayList<>();
        List<HolePieces.Piece<RenderedMesh.Tri>> np = new ArrayList<>();
        for (RenderedMesh.Tri t : tris) {
            Old.Piece x = null;
            HolePieces.Piece<RenderedMesh.Tri> y = null;
            try {
                x = Old.piece(t, f, half, depth);
                oldPiece(a, x, f);
            } catch (RuntimeException e) {
                thrown(a, e);
            }
            try {
                y = HolePieces.piece(t, f, half, depth, Old.scratch != null);
                newPiece(b, y, f);
            } catch (RuntimeException e) {
                thrown(b, e);
            }
            if (x != null) op.add(x);
            if (y != null) np.add(y);
            if (x != null && x.back() != null) steep++;
        }
        pieces += op.size();
        check("piece");
        RenderedMesh.Tri seed = tris.get(r.nextInt(tris.size()));
        if (r.nextInt(4) == 0 && !op.isEmpty()) seed = op.get(r.nextInt(op.size())).tri();
        List<Old.Piece> oc = null;
        List<HolePieces.Piece<RenderedMesh.Tri>> nc = null;
        try {
            oc = Old.connectedPieces(op, seed, f, half);
            for (Old.Piece p : oc) oldPiece(a, p, f);
        } catch (RuntimeException e) {
            thrown(a, e);
        }
        try {
            nc = HolePieces.connectedPieces(np, seed, f, half);
            for (HolePieces.Piece<RenderedMesh.Tri> p : nc) newPiece(b, p, f);
        } catch (RuntimeException e) {
            thrown(b, e);
        }
        check("connectedPieces");
        if (oc == null || nc == null) return;
        // the pieces as drawnHole goes through them: some, overSolid, texels, cells, cellShown, centroid, lerp
        Old.Group og = new Old.Group(seed, n, 0, new ArrayList<>(), new ArrayList<>());
        HolePieces.Group<RenderedMesh.Tri> ng = new HolePieces.Group<>(seed, n, 0, new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < oc.size(); i++) {
            Old.Piece x = oc.get(i);
            HolePieces.Piece<RenderedMesh.Tri> y = nc.get(i);
            a.append(Old.some(x.poly()));
            b.append(HolePieces.some(y.poly()));
            a.append(Tracers.some(x.poly()));
            b.append(HolePieces.some(y.poly()));
            put(a, Old.centroid(x.poly()));
            put(b, HolePieces.centroid(y.poly()));
            int s = r.nextInt(x.poly().size()) ;
            double tt = r.nextBoolean() ? 0.2 : 0.05;
            put(a, Old.lerp(x.poly().get(s), Old.centroid(x.poly()), tt));
            put(b, HolePieces.lerp(y.poly().get(s), HolePieces.centroid(y.poly()), tt));
            a.append(Old.overSolid(og, x));
            b.append(HolePieces.overSolid(ng, y));
            double cs = r.nextInt(4) == 0 ? 1.0 / d(8, 64) : 1.0 / 32;
            for (int k = 0; k < 6; k++) {
                double cx = d(-1.3, 1.3) * half, cy = d(-1.3, 1.3) * half;
                a.append(Old.cellShown(x, cx, cy, cs));
                b.append(HolePieces.cellShown(y, cx, cy, cs));
                put(a, Old.box2(x.poly()));
                put(b, HolePieces.box2(y.poly()));
            }
            RenderedMesh.Tex tx = x.tri().tex();
            if (!tx.seeThrough() || r.nextInt(3) == 0) {
                og.solid().add(x);
                ng.solid().add(y);
                og.polys().add(x.poly());
                ng.polys().add(y.poly());
            } else if (tx.grid() != null) {
                texelsCut++;
                try {
                    a.append(Old.texels(x, tx, og.polys()));
                } catch (RuntimeException e) {
                    thrown(a, e);
                }
                try {
                    b.append(HolePieces.texels(y, tx, ng.polys()));
                } catch (RuntimeException e) {
                    thrown(b, e);
                }
            } else {
                cellsCut++;
                try {
                    Old.cells(x, half, cs, og);
                } catch (RuntimeException e) {
                    thrown(a, e);
                }
                try {
                    HolePieces.cells(y, half, cs, ng.polys());
                } catch (RuntimeException e) {
                    thrown(b, e);
                }
            }
            polys(a, og.polys());
            polys(b, ng.polys());
            check("piece " + i);
        }
        // drawnHole's middle and packing
        if (!og.polys().isEmpty()) {
            int turn = r.nextInt(3) == 0 ? 1000 + r.nextInt(360) : r.nextInt(8);
            turn |= r.nextInt(4) << 11;
            if (r.nextBoolean()) {
                // as shade() leaves them: some polygons with an alpha after the face's u, v
                alpha++;
                for (int i = 0; i < og.polys().size(); i++) {
                    if (r.nextBoolean()) continue;
                    List<double[]> pl = new ArrayList<>();
                    for (double[] v : og.polys().get(i)) {
                        double[] w2 = java.util.Arrays.copyOf(v, v.length + 1);
                        w2[v.length] = r.nextDouble();
                        pl.add(w2);
                    }
                    og.polys().set(i, pl);
                    ng.polys().set(i, pl);
                }
            }
            Vector3d oat = Old.middle(og);
            Object[] o = {oat, Old.pack(og, oat, turn, half)};
            Vector3d at = HolePieces.middle(ng.polys());
            float[] mesh = HolePieces.pack(ng.polys(), ng.tn(), at, turn, half);
            put(a, (Vector3d) o[0]);
            put(a, (float[]) o[1]);
            put(b, at);
            put(b, mesh);
            check("middle, pack");
        }
        // meshHole's square, clip, addPoly: a quad of a block's face round the hit (convex, on the plane), or a degenerate one
        int turn = r.nextInt(3) == 0 ? 1000 + r.nextInt(360) : r.nextInt(8) | r.nextInt(4) << 11;
        List<Vector3d> outline = new ArrayList<>();
        int corners = r.nextInt(6) == 0 ? r.nextInt(3) : 4;
        double ox = d(-2, 0) * half, oy = d(-2, 0) * half, ow = d(0.1, 3) * half, oh = d(0.1, 3) * half;
        if (r.nextInt(5) == 0) {
            ox = -half;
            oy = r.nextBoolean() ? -half : half;
        }
        double[][] q = {{ox, oy}, {ox + ow, oy}, {ox + ow, oy + oh}, {ox, oy + oh}};
        for (int i = 0; i < corners; i++) outline.add(new Vector3d(w).fma(odd(q[i][0]), t1).fma(q[i][1], t2));
        if (r.nextBoolean()) java.util.Collections.reverse(outline);
        List<double[]> pa = new ArrayList<>(), pb = new ArrayList<>();
        double cs = 2 * half / (2 + r.nextInt(16));
        for (int k = 0; k < 4; k++) {
            double cx = d(-1, 1) * half, cy = d(-1, 1) * half;
            double x0 = k == 0 ? -half : cx - cs / 2, x1 = k == 0 ? half : cx + cs / 2, y0 = k == 0 ? -half : cy - cs / 2, y1 = k == 0 ? half : cy + cs / 2;
            List<Vector3d> sa = Old.square(w, t1, t2, x0, x1, y0, y1), sb = HolePieces.square(w, t1, t2, x0, x1, y0, y1);
            v3s(a, sa);
            v3s(b, sb);
            List<Vector3d> ca = Old.clip(sa, outline, n), cb = HolePieces.clip(sb, outline, n);
            v3s(a, ca);
            v3s(b, cb);
            Old.addPoly(pa, ca, w, t1, t2, half, turn);
            HolePieces.addPoly(pb, cb, w, t1, t2, half, turn);
        }
        for (double[] p : pa) put(a, p);
        for (double[] p : pb) put(b, p);
        check("square, clip, addPoly");
        made(f, tris);
        // cut on its own: every component, both ways, at a vertex exactly
        for (Old.Piece x : oc) {
            int ax = r.nextInt(8);
            double val = r.nextBoolean() ? x.poly().get(0)[ax] : odd(d(-1, 1) * half);
            boolean above = r.nextBoolean();
            poly(a, Old.cut(x.poly(), ax, val, above));
            poly(b, HolePieces.cut(x.poly(), ax, val, above));
        }
        check("cut");
    }

    // pieces made up: a polygon and a triangle of their own (one the polygon is not on, so its weights can be null),
    // a turn back or none; covers at the box's edges, pointAt, cellShown; and the triangles' closest and cross at the
    // edges of their regions (a corner, a ray along the plane, barycentric u, v at their limits)
    private void made(Vector3d[] f, List<RenderedMesh.Tri> tris) {
        for (int k = 0; k < 4; k++) {
            RenderedMesh.Tri t = tris.get(r.nextInt(tris.size()));
            List<double[]> poly = new ArrayList<>();
            double cx = d(-0.2, 0.2), cy = d(-0.2, 0.2), rad = d(0.01, 0.3);
            int m = 3 + r.nextInt(4);
            for (int i = 0; i < m; i++) {
                double ang = 2 * Math.PI * i / m;
                poly.add(new double[] {cx + rad * Math.cos(ang), cy + rad * Math.sin(ang), 0, 0, 0, 0, 0, 0});
            }
            Vector3d tn = unit();
            double plane = d(-50, 50);
            double[] box = HolePieces.box2(poly);
            org.joml.Quaterniond back = r.nextBoolean() ? null : new org.joml.Quaterniond().rotateTo(unit(), unit());
            Vector3d pivot = back == null ? null : new Vector3d(f[0]).add(d(-1, 1), d(-1, 1), d(-1, 1));
            Vector3d[] fr = r.nextBoolean() ? f : new Vector3d[] {new Vector3d(f[0]).add(0, d(-0.1, 0.1), 0), f[1], f[2], f[3]};
            Old.Piece op = new Old.Piece(t, poly, tn, plane, box, back, pivot, fr);
            HolePieces.Piece<RenderedMesh.Tri> np = new HolePieces.Piece<>(t, poly, tn, plane, box, back, pivot, fr);
            for (int q = 0; q < 12; q++) {
                double u, v;
                if (q < 4) {
                    // on the box's edges, a hair in or out
                    double e = (r.nextInt(3) - 1) * 0.5e-9;
                    u = q == 0 ? box[0] - e : q == 1 ? box[1] + e : d(box[0], box[1]);
                    v = q == 2 ? box[2] - e : q == 3 ? box[3] + e : d(box[2], box[3]);
                    if (q == 0 || q == 1) v = poly.get(r.nextInt(m))[1];
                    if (q == 2 || q == 3) u = poly.get(r.nextInt(m))[0];
                } else {
                    u = d(box[0] - 0.05, box[1] + 0.05);
                    v = d(box[2] - 0.05, box[3] + 0.05);
                }
                a.append(op.covers(u, v));
                b.append(np.covers(u, v));
                put(a, op.pointAt(u, v));
                put(b, np.pointAt(u, v));
                double cs = 1.0 / (8 + r.nextInt(57));
                a.append(Old.cellShown(op, u, v, cs));
                b.append(HolePieces.cellShown(np, u, v, cs));
                if (op.covers(u, v) && Old.ot(t).weights(op.pointAt(u, v), 1e-4) == null) nullWeights++;
            }
        }
        for (RenderedMesh.Tri t : tris) {
            Old.OT o = Old.ot(t);
            MeshTri mt = t;
            Vector3d A = mt.corner(0), e1 = mt.corner(1).sub(A), e2 = mt.corner(2).sub(A);
            Vector3d nn = new Vector3d(e1).cross(e2);
            if (!(nn.lengthSquared() > 1e-20)) continue;
            nn.normalize();
            // closest: the corners themselves, and points out from a corner square to both its edges
            for (int c = 0; c < 3; c++) {
                Vector3d pc = mt.corner(c);
                put(a, o.closest(pc));
                put(b, mt.closest(pc));
                Vector3d out = new Vector3d(pc).fma(r.nextBoolean() ? 0 : d(-1, 1), nn);
                put(a, o.closest(out));
                put(b, mt.closest(out));
            }
            Vector3d away = new Vector3d(A).sub(new Vector3d(e1).add(e2).mul(d(0, 1))).fma(d(-1, 1), nn);
            put(a, o.closest(away));
            put(b, mt.closest(away));
            // cross: u, v at the limits, a ray at the plane square on and one nearly along it
            double[] lim = {-2e-6, -1e-6, -0.5e-6, 0, 0.5, 1, 1 + 0.5e-6, 1 + 1e-6, 1 + 1.5e-6, 1 + 3e-6};
            for (int q = 0; q < 6; q++) {
                double uu = lim[r.nextInt(lim.length)], vv = q < 3 ? lim[r.nextInt(lim.length)] : -0.9e-6;
                if (q >= 3) uu = 1 + 1.5e-6;
                Vector3d at = new Vector3d(A).fma(uu, e1).fma(vv, e2);
                double s = d(0.01, 1);
                Vector3d dir = q % 2 == 0 ? new Vector3d(nn).negate() : new Vector3d(e1).normalize().fma(Math.pow(10, -r.nextInt(12)), nn).normalize();
                Vector3d o0 = new Vector3d(at).fma(-s, dir);
                put(a, o.cross(o0, dir));
                put(b, mt.cross(o0, dir));
            }
        }
        check("made pieces, closest, cross");
    }

    @Test
    void holePolygonsAsBefore() {
        Object saved = Old.scratch;
        try {
            for (int run = 0; run < 400; run++) {
                r = new SplittableRandom(0xB1L * 7919 + run);
                Old.OTS.clear();
                for (int h = 0; h < 60; h++) hit();
            }
        } finally {
            Old.scratch = saved;
        }
        System.out.println("HolePiecesSameTest: " + steps + " checks, " + pieces + " pieces (" + steep + " unfolded), " + texelsCut + " cut on pixels ("
                + huge + " huge grids), " + cellsCut + " on cells, " + touching + " touching the square, " + degenerate + " with no area, " + nans + " NaN, " + snapped + " on pixel edges, " + nullWeights
                + " null weights, " + alpha + " packed with alpha");
        assertTrue(pieces > 50_000 && steep > 500 && texelsCut > 1000 && cellsCut > 1000 && touching > 1000 && degenerate > 1000 && nans > 100 && snapped > 1000
                && nullWeights > 100 && alpha > 100,
                "the random hits reach every path");
    }

    // what the moved code allocates, old against new on the same hits: in a JVM of its own, interpreted (-Xint), so
    // every allocation the code writes is made (compiled, escape analysis takes a share of the cuts' arrays away, a
    // varying one), counted by ThreadMXBean stage by stage: pieces, unfolding, pixels or cells, middle and packing
    @Test
    void allocatesAsBefore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] side = out.trim().split("\n");
        String old = side[side.length - 2], now = side[side.length - 1];
        System.out.println("HolePiecesSameTest: bytes for 100 hits interpreted, stage by stage: old " + old + ", new " + now);
        assertEquals(old, now, "the same bytes, stage by stage");
    }

    static final class Alloc {
        public static void main(String[] args) {
            HolePiecesSameTest x = new HolePiecesSameTest();
            // once each first: the classes load and initialise, the caches fill
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
        }
    }

    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long t = Thread.currentThread().getId();
        {
            r = new SplittableRandom(77);
            List<Object[]> hits = new ArrayList<>();
            for (int h = 0; h < 100; h++) {
                Vector3d n = unit(), t1 = new Vector3d(n).cross(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0)).normalize();
                Vector3d[] f = {new Vector3d(d(-9, 9), d(0, 9), d(-9, 9)), t1, new Vector3d(n).cross(t1), n};
                double half = d(0.02, 0.3);
                List<RenderedMesh.Tri> tris = new ArrayList<>();
                for (int i = 0; i < 8; i++) tris.add(tri(f, half));
                hits.add(new Object[] {f, half, tris});
            }
            Old.OTS.clear();
            for (Object[] h : hits) for (Object x : (List<?>) h[2]) Old.ot((RenderedMesh.Tri) x);
            long[] stage = new long[4];
            int made = 0;
            for (Object[] h : hits) {
                Vector3d[] f = (Vector3d[]) h[0];
                double half = (Double) h[1];
                @SuppressWarnings("unchecked")
                List<RenderedMesh.Tri> tris = (List<RenderedMesh.Tri>) h[2];
                if (side == 0) {
                    Old.scratch = null;
                    long s0 = bean.getThreadAllocatedBytes(t);
                    List<Old.Piece> ps = new ArrayList<>();
                    for (RenderedMesh.Tri x : tris) {
                        Old.Piece p = Old.piece(x, f, half, Math.max(1.5 * half, 0.1));
                        if (p != null) ps.add(p);
                    }
                    long s1 = bean.getThreadAllocatedBytes(t);
                    ps = Old.connectedPieces(ps, tris.get(0), f, half);
                    long s2 = bean.getThreadAllocatedBytes(t);
                    Old.Group g = new Old.Group(tris.get(0), f[3], 0, new ArrayList<>(), new ArrayList<>());
                    for (Old.Piece p : ps) {
                        if (p.tri().tex().grid() != null && p.tri().tex().seeThrough()) Old.texels(p, p.tri().tex(), g.polys());
                        else Old.cells(p, half, 1.0 / 32, g);
                    }
                    long s3 = bean.getThreadAllocatedBytes(t);
                    if (!g.polys().isEmpty()) made += Old.pack(g, Old.middle(g), 3, half).length;
                    long s4 = bean.getThreadAllocatedBytes(t);
                    stage[0] += s1 - s0; stage[1] += s2 - s1; stage[2] += s3 - s2; stage[3] += s4 - s3;
                } else {
                    long s0 = bean.getThreadAllocatedBytes(t);
                    List<HolePieces.Piece<RenderedMesh.Tri>> ps = new ArrayList<>();
                    for (RenderedMesh.Tri x : tris) {
                        HolePieces.Piece<RenderedMesh.Tri> p = HolePieces.piece(x, f, half, Math.max(1.5 * half, 0.1), false);
                        if (p != null) ps.add(p);
                    }
                    long s1 = bean.getThreadAllocatedBytes(t);
                    ps = HolePieces.connectedPieces(ps, tris.get(0), f, half);
                    long s2 = bean.getThreadAllocatedBytes(t);
                    HolePieces.Group<RenderedMesh.Tri> g = new HolePieces.Group<>(tris.get(0), f[3], 0, new ArrayList<>(), new ArrayList<>());
                    for (HolePieces.Piece<RenderedMesh.Tri> p : ps) {
                        if (p.tri().tex().grid() != null && p.tri().tex().seeThrough()) HolePieces.texels(p, p.tri().tex(), g.polys());
                        else HolePieces.cells(p, half, 1.0 / 32, g.polys());
                    }
                    long s3 = bean.getThreadAllocatedBytes(t);
                    if (!g.polys().isEmpty()) made += HolePieces.pack(g.polys(), g.tn(), HolePieces.middle(g.polys()), 3, half).length;
                    long s4 = bean.getThreadAllocatedBytes(t);
                    stage[0] += s1 - s0; stage[1] += s2 - s1; stage[2] += s3 - s2; stage[3] += s4 - s3;
                }
            }
            assertTrue(made > 0);
            long sum = 0;
            for (long v : stage) sum += v;
            return java.util.Arrays.toString(stage) + " = " + sum / 100 + " per hit";
        }
    }
}
