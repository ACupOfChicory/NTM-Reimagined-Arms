package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.joml.Vector3d;
import acup.gunfeel.HolePieces.Piece;
import acup.gunfeel.HolePieces.Group;
import static acup.gunfeel.HolePieces.*;
import static acup.gunfeel.HoleShade.*;

/** Hole decisions; the staff owns the level, render capture, state and output objects. */
public final class HoleMaker<L, B, S, Q, T extends MeshTri> {
    public interface Staff<L, B, S, Q, T extends MeshTri> extends HoleFaces.World<L, B, S, Q> {
        boolean debug();
        void debugHit(L level, Object hit, Object dir);
        void dbg(String format, Object... args);
        long nanoTime();
        long born();
        long[] shape(S state);
        boolean shell(S state);
        S ruleState(L level, B pos, S state);
        boolean scorch(Object config);
        float holeScale(Object config);
        int kind(S state, Object config);
        float holeSize();
        float scorchSize();
        float fragScale();
        float waterHole();
        int shot();
        Object scratch();
        Object zero();
        int scratchKind(S state);
        int variant(int turn);
        int light(L level, B pos);
        boolean glassLike(S state);
        boolean translucent(S state);
        B immutable(B pos);
        B offset(B pos, int x, int y, int z);
        B containing(double x, double y, double z);
        boolean model(S state);
        Map<Q, Boolean> drawnQuads(L level, B pos, S state);
        MeshTex texture(Q quad);
        T triangle(double[] points, float[] uv, MeshTex tex);
        Object cell(B pos);
        Object box(Object a, Object b);
        Object box(double x0, double y0, double z0, double x1, double y1, double z1);
        Object inflate(Object box, double by);
        Object union(Object a, Object b);
        boolean meets(T tri, Object box);
        List<T> within(L level, Object box);
        List<T> models(L level, Object around, B pos, Object cell, boolean[] reaches, java.util.Set<T> plain);
        B triBlock(T tri);
        boolean anchored(T tri);
        Object owner(T tri);
        boolean moving(T tri);
        boolean window(MeshTex tex);
        boolean windows();
        T whole(T tri);
        void metWindow(boolean window);
        boolean metWindow();
        S glass();
        Object follow(T tri, Vector3d at, float[] mesh, int light);
        String texName(MeshTex tex);
        String partName(T tri);
        double maskPlane(Object mask);
        boolean[] maskSolid(Object mask);
        void addMade(Object at, Object face, int turn, long born, int light, int kind, float size, double[] rect,
                Object mask, double plane, boolean late, boolean cull, float[] mesh, boolean front, B block, S state,
                boolean drawn, Object follow, Object hitAt, boolean machine, int shot);
        void trim();
        String namespace(S state);
        boolean air(S state);
        B mutable();
        void set(B pos, int x, int y, int z);
        void slow(L level, B pos, long took, long renderers, long models, long hit, long pieces, long hide,
                long shade, long cells, long meshesStarted, int tris, int near, int count, int polys);
    }

    private final Staff<L, B, S, Q, T> s;
    private final HoleFaces<Q> f;
    // The old window filter was stateless. Asking the staff must not create a capturing predicate per hole.
    private final java.util.function.Predicate<T> windowFilter;
    private final WholeState wholeState = new WholeState();
    private final HitRay hitRay = new HitRay();
    public HoleMaker(Staff<L, B, S, Q, T> staff, HoleFaces<Q> faces) {
        s = staff;
        f = faces;
        windowFilter = new java.util.function.Predicate<>() {
            @Override public boolean test(T tri) { return s.window(tri.tex()); }
        };
    }

    // These callbacks used to capture the level or ray locals. Reuse them so the staff adds no captured fields
    // to an object allocated for each hole. Their references are released immediately after their last use.
    private final class WholeState implements java.util.function.Function<B, Boolean> {
        L level;
        @Override public Boolean apply(B block) { return s.hitboxOnly(s.state(level, block)); }
    }

    private final class HitRay implements java.util.function.IntPredicate {
        List<T> tris;
        Set<T> plain;
        Vector3d o, d;
        long[] shape;
        B pos;
        double reachTo, bestK;
        int bestAt;

        void prepare(List<T> tris, Set<T> plain, Vector3d o, Vector3d d, long[] shape, B pos, double reachTo) {
            this.tris = tris; this.plain = plain; this.o = o; this.d = d; this.shape = shape; this.pos = pos; this.reachTo = reachTo;
            bestK = Double.POSITIVE_INFINITY; bestAt = -1;
        }

        @Override public boolean test(int i) {
            T t = tris.get(i);
            double k = t.cross(o, d);
            double from = !plain.contains(t) ? 0.0 : shape != null && pos.equals(s.triBlock(t)) ? 0.89 : 0.99;
            if (Double.isNaN(k) || k > reachTo || k < from || k > bestK || (k == bestK && i > bestAt)) return false;
            if (t.oneSided()) {
                Vector3d tn = t.normal();
                if (tn == null || tn.dot(d) > 0) return false;
            }
            Vector3d pt = new Vector3d(d).mul(k).add(o);
            double[] w = t.weights(pt, 1e-4);
            if (w == null || !t.opaqueAt(w)) return false;
            bestK = k;
            bestAt = i;
            return false;
        }

        void clear() { tris = null; plain = null; o = null; d = null; shape = null; pos = null; }
    }

    private int scratchTurn(Vector3d ea, Vector3d eb) {
        Object scratch = s.scratch();
        return HoleFaces.scratchTurn(s.coordinate(scratch, 0), s.coordinate(scratch, 1), s.coordinate(scratch, 2), ea, eb);
    }

    private float scratchSize() { return HoleFaces.scratchSize(s.holeSize(), s.shot()); }

    private static String v(Vector3d p) {
        return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.x, p.y, p.z);
    }

    private static String corners(MeshTri t) { return v(t.corner(0)) + " " + v(t.corner(1)) + " " + v(t.corner(2)); }

    // Vec3.normalize, including the game's float threshold and its shared zero.
    private Object normalize(Object p) {
        double x = s.coordinate(p, 0), y = s.coordinate(p, 1), z = s.coordinate(p, 2);
        double length = Math.sqrt(x * x + y * y + z * z);
        return length < 1.0E-5F ? s.zero() : s.point(x / length, y / length, z / length);
    }

    private static int floor(double value) { int i = (int) value; return value < i ? i - 1 : i; }
    public void makeHole(L level, Object hit, Object config, Object dir) {
        if (s.debug()) s.debugHit(level, hit, dir);
        if (drawnHole(level, hit, config, dir)) return;
        if (s.debug()) s.dbg("  drawnHole gave up: other paths");
        // a block met by its model's pixels (a door, a scaffold) with nothing found to put the decal on
        if (s.shape(s.state(level, s.block(hit))) != null) {
            meshHole(level, hit, config, dir);
            return;
        }
        // where the ray met the hitbox, on the face's axis
        double boxFace = s.coordinate(s.location(hit), s.axis(s.face(hit)));
        if (!s.hitboxOnly(s.state(level, s.block(hit)))) {
            Object onPixels = f.alongRay(level, hit, dir, new HashMap<>(), s);
            if (onPixels == null) { if (s.debug()) s.dbg("  no shown pixel along the ray (alongRay): no hole"); return; }
            hit = s.hit(onPixels, s.face(hit), s.block(hit), false);
        }
        B lightAt = s.relative(s.block(hit), s.face(hit));
        int light = s.light(level, lightAt);
        boolean scorch = s.scorch(config);
        S decalOn = s.ruleState(level, s.block(hit), s.state(level, s.block(hit)));
        int kind = s.kind(decalOn, config);
        float size = (scorch ? s.scorchSize() : s.holeSize()) * s.holeScale(config) * s.fragScale() * s.waterHole() * (0.8F + 0.4F * (float) Rng.shot(s.shot()).nextDouble());
        int turn = (int) (Rng.shot(s.shot()).nextDouble() * 8);
        if (s.scratch() != null) {
            int[] ax = HoleFaces.axes(s.axis(s.face(hit)));
            double[] ea = new double[3], eb = new double[3];
            ea[ax[0]] = 1;
            eb[ax[1]] = 1;
            kind = s.scratchKind(decalOn);
            turn = scratchTurn(new Vector3d(ea[0], ea[1], ea[2]), new Vector3d(eb[0], eb[1], eb[2]));
            size = scratchSize();
        }
        turn = s.variant(turn);
        double[] rect = f.faceRect(level, s.block(hit), s.face(hit), s);
        Object mask = null;
        double plane = Double.NaN;
        if (!s.hitboxOnly(s.state(level, s.block(hit)))) {
            mask = f.mask(level, hit, size * 0.5F, rect, s);
            if (mask == s.noPixels()) { if (s.debug()) s.dbg("  mask: no pixels around the hit: no hole"); return; }
            plane = s.maskPlane(mask);
            boolean[] solid = s.maskSolid(mask);
            boolean all = true;
            for (boolean b : solid) all &= b;
            if (all) mask = null;
        }
        // one-sided (seen only from outside, like the face itself) when the pixels lie on the hitbox's face: a closed
        // box such as a full cube (copper grate) or an iron door, whose far inner face shows through its see-through
        // pixels without its holes. Pixels inside the hitbox (iron bars: a plane in the middle) stay two-sided.
        double onAxis = Double.isNaN(plane) ? s.coordinate(s.location(hit), s.axis(s.face(hit))) : plane;
        boolean cull = (s.full(s.state(level, s.block(hit)), level, s.block(hit)) || Math.abs(onAxis - boxFace) < 1e-3)
                && !s.glassLike(s.state(level, s.block(hit)));
        s.addMade(s.location(hit), s.face(hit), turn, s.born(), light, kind, size, rect, mask, plane,
                s.translucent(s.state(level, s.block(hit))) || s.glassLike(s.state(level, s.block(hit))),
                cull, null, false, s.immutable(s.block(hit)), s.state(level, s.block(hit)), false, null, null, false,s.shot());
        s.trim();
    }

    // A hole on a block with a 3D model inside its hitbox (steel scaffold, poles): where the bullet's line meets the
    // model's first shown pixel, lying in that face's plane at whatever angle, cut to the faces of that plane (in this
    // block and its neighbours) and to their pixels. mesh = {normal x, y, z, then per polygon: vertex count, then
    // x, y, z (from the hole's pos), u, v per vertex}.
    public void meshHole(L level, Object hit, Object config, Object dir) {
        B pos = s.block(hit);
        Vector3d d = new Vector3d(s.coordinate(dir, 0), s.coordinate(dir, 1), s.coordinate(dir, 2));
        Vector3d o = new Vector3d(s.coordinate(s.location(hit), 0) - s.blockCoordinate(pos, 0), s.coordinate(s.location(hit), 1) - s.blockCoordinate(pos, 1), s.coordinate(s.location(hit), 2) - s.blockCoordinate(pos, 2)).sub(new Vector3d(d).mul(1.5));
        double best = Double.POSITIVE_INFINITY;
        Vector3d at = null, normal = null;
        // a shell (door, trapdoor) stopped the bullet where it came in: the hole is on that face, never further in
        // (its far inner face, seen through the window)
        double reach = s.shell(s.state(level, pos)) ? 1.5 + 0.1 : 2.0;
        Map<Q, Boolean> own = s.drawnQuads(level, pos, s.state(level, pos));
        boolean hidden = false;
        for (var e : own.entrySet()) {
            Q q = e.getKey();
            Vector3d n = f.normalOf(q);
            if (n == null) continue;
            double den = n.dot(d);
            // As with ordinary model capture: a back face does not become the hit surface.
            if (den >= -1e-6) continue;
            double t = n.dot(new Vector3d(s.coordinate(q, 0, 0), s.coordinate(q, 0, 1), s.coordinate(q, 0, 2)).sub(o)) / den;
            if (t < 0 || t > reach || t >= best) continue;
            Vector3d pt = new Vector3d(d).mul(t).add(o);
            if (pt.x < -1e-3 || pt.x > 1.001 || pt.y < -1e-3 || pt.y > 1.001 || pt.z < -1e-3 || pt.z > 1.001) continue;
            float[] uv = f.onQuad(q, pt, 0, 0, 0);
            if (uv == null || !s.opaque(q, uv[0], uv[1])) continue;
            best = t;
            at = pt;
            normal = n;
            hidden = !e.getValue();
        }
        if (at == null) return;
        // the first face on the line is one the game does not draw, between this block and the next (the end of a
        // fence's rail against the next fence's rail): the bullet went from one block's solid part into the other's,
        // and a hole there would hang in the air beside the rail
        if (hidden) {
            if (s.debug()) s.dbg("  meshHole: the face met is hidden by the neighbour: no hole");
            return;
        }
        if (normal.dot(d) > 0) normal.negate();
        boolean scorch = s.scorch(config);
        S decalOn = s.ruleState(level, pos, s.state(level, pos));
        int kind = s.kind(decalOn, config);
        float size = (scorch ? s.scorchSize() : s.holeSize()) * s.holeScale(config) * s.fragScale() * s.waterHole() * (0.8F + 0.4F * (float) Rng.shot(s.shot()).nextDouble());
        int turn = (int) (Rng.shot(s.shot()).nextDouble() * 8);
        if (s.scratch() != null) size = scratchSize();
        double half = size * 0.5;
        // the hole's two axes in the face's plane
        Vector3d ref = Math.abs(normal.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        Vector3d t1 = new Vector3d(normal).cross(ref).normalize(), t2 = new Vector3d(normal).cross(t1).normalize();
        if (s.scratch() != null) {
            kind = s.scratchKind(decalOn);
            turn = scratchTurn(t1, t2);
        }
        turn = s.variant(turn);
        // the faces in the same plane, here and around
        List<double[]> polys = new ArrayList<>();
        List<Object[]> same = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            B np = s.offset(pos, dx, dy, dz);
            S st = s.state(level, np);
            if (!s.model(st)) continue;
            for (var qe : (np.equals(pos) ? own : s.drawnQuads(level, np, st)).entrySet()) {
                Q q = qe.getKey();
                Vector3d n = f.normalOf(q);
                // faces the game does not draw there take no part of the hole
                if (!qe.getValue() || n == null || n.dot(normal) < 0.999) continue;
                Vector3d p0 = new Vector3d(s.coordinate(q, 0, 0) + dx, s.coordinate(q, 0, 1) + dy, s.coordinate(q, 0, 2) + dz);
                if (Math.abs(new Vector3d(p0).sub(at).dot(normal)) > 2e-3) continue;
                same.add(new Object[] {q, new int[] {dx, dy, dz}});
            }
        }
        int grid = Math.max(1, (int) Math.ceil(2 * half * 32));
        double cs = 2 * half / grid;
        for (Object[] e : same) {
            @SuppressWarnings("unchecked") Q q = (Q) e[0];
            int[] off = (int[]) e[1];
            List<Vector3d> outline = f.outline(q, off);
            if (s.seeThrough(q)) {
                // The same exact path as drawnHole: texture pixels, rather than a grid around the hole's centre.
                var texture=s.texture(q);
                List<List<double[]>> clipped=new ArrayList<>();
                boolean exact=true;
                for(int triangle=0;triangle<2;triangle++) {
                    int[] corners=triangle==0?new int[]{0,1,2}:new int[]{0,2,3};
                    double[] points=new double[9];float[] coords=new float[6];
                    for(int i=0;i<3;i++) {
                        points[i*3]=s.coordinate(q,corners[i],0)+off[0];points[i*3+1]=s.coordinate(q,corners[i],1)+off[1];points[i*3+2]=s.coordinate(q,corners[i],2)+off[2];
                        coords[i*2]=s.u(q,corners[i]);coords[i*2+1]=s.v(q,corners[i]);
                    }
                    var tri=s.triangle(points,coords,texture);
                    var pc=HolePieces.piece(tri,new Vector3d[]{at,t1,t2,normal},half,2e-3,s.scratch() != null);
                    if(pc!=null && !texels(pc,texture,clipped)){exact=false;break;}
                }
                if(exact) {
                    for(var polygon:clipped) {
                        List<Vector3d> vertices=new ArrayList<>();
                        for(var vertex:polygon)vertices.add(new Vector3d(vertex[2],vertex[3],vertex[4]));
                        addPoly(polys,vertices,at,t1,t2,half,turn);
                    }
                    continue;
                }
                // cell by cell, where the face's pixel is shown
                for (int i = 0; i < grid; i++) for (int j = 0; j < grid; j++) {
                    double cx = -half + (i + 0.5) * cs, cy = -half + (j + 0.5) * cs;
                    Vector3d c = new Vector3d(at).fma(cx, t1).fma(cy, t2);
                    float[] uv = f.onQuad(q, c, off[0], off[1], off[2]);
                    if (uv == null || !s.opaque(q, uv[0], uv[1])) continue;
                    addPoly(polys, clip(square(at, t1, t2, cx - cs / 2, cx + cs / 2, cy - cs / 2, cy + cs / 2), outline, normal), at, t1, t2, half, turn);
                }
            } else {
                addPoly(polys, clip(square(at, t1, t2, -half, half, -half, half), outline, normal), at, t1, t2, half, turn);
            }
        }
        if (polys.isEmpty()) return;
        int count = 3;
        for (double[] pl : polys) count += pl.length + 1;
        float[] mesh = new float[count];
        mesh[0] = (float) normal.x;
        mesh[1] = (float) normal.y;
        mesh[2] = (float) normal.z;
        int k = 3;
        for (double[] pl : polys) {
            mesh[k++] = pl.length / 6;
            for (double v : pl) mesh[k++] = (float) v;
        }
        Object world = s.point(s.blockCoordinate(pos, 0) + at.x, s.blockCoordinate(pos, 1) + at.y, s.blockCoordinate(pos, 2) + at.z);
        int light = s.light(level, pos);
        s.addMade(world, s.face(hit), turn, s.born(), light, kind, size, null, null, Double.NaN,
                s.translucent(s.state(level, pos)) || s.glassLike(s.state(level, pos)), false, mesh,
                !s.glassLike(s.state(level, pos)), s.immutable(pos), s.state(level, pos), false, null, null, false,s.shot());
        s.trim();
    }

    // A hole as a decal over what is drawn there: block models (this block and its neighbours, without the faces a
    // neighbour hides) and what renderers draw (NTM's machines and doors). It goes on the first shown pixel the
    // bullet's line meets; its square lies in that face's plane. Every drawn face near it gets its part: faces turned
    // up to 60 degrees from it projected along its normal (as the shooter sees them: steps, bevels, bars in front),
    // steeper ones up to 90 degrees unfolded into its plane about the line where their planes meet (over a block's
    // edge like over a folded sheet) when they reach that line. Faces hidden behind others towards the shooter are
    // left out. false = nothing drawn to put it on (the hitbox hole instead).
    // every triangle the bullet's line crosses near the hit, and why it was or was not the one the hole goes on
    public void debugCandidates(List<T> tris, java.util.Set<T> plain, Vector3d o, Vector3d d, double reachTo,
            long[] shape, B pos, boolean drawn, boolean reaches, T met, double best) {
        if (!s.debug()) return;
        int ber = 0, models = 0;
        for (T t : tris) if (s.triBlock(t) == null) ber++; else models++;
        if (s.debug()) s.dbg("  tris: {} from renderers, {} from block models (plain {}), renderer tris in the hit block: {}, model reaching in: {}, ray from {} along {}, k range 0..{}",
                ber, models, plain.size(), drawn, reaches, v(o), v(d), reachTo);
        record C(double k, MeshTri t, String why) {
        }
        List<C> cs = new ArrayList<>();
        for (T t : tris) {
            double k = t.cross(o, d);
            if (Double.isNaN(k) || k < -1.0 || k > Math.max(3.0, reachTo + 1.0)) continue;
            double from = !plain.contains(t) ? 0.0 : shape != null && pos.equals(s.triBlock(t)) ? 0.89 : 0.99;
            String why;
            Vector3d pt = new Vector3d(d).mul(k).add(o);
            double[] w = t.weights(pt, 1e-4);
            String uv = "";
            if (w != null) {
                float u = (float) (w[0] * t.uv()[0] + w[1] * t.uv()[2] + w[2] * t.uv()[4]);
                float vv = (float) (w[0] * t.uv()[1] + w[1] * t.uv()[3] + w[2] * t.uv()[5]);
                uv = String.format(java.util.Locale.ROOT, " uv=(%.5f %.5f)", u, vv);
            }
            if (k > reachTo) why = "too far";
            else if (k < from) why = "before the start (" + from + ")";
            else if (t.oneSided() && (t.normal() == null || t.normal().dot(d) > 0)) why = "back face";
            else if (w == null) why = "line misses it";
            else if (!t.opaqueAt(w)) why = "clear pixel";
            else why = t == met ? "CHOSEN" : "ok but farther";
            cs.add(new C(k, t, why + uv));
        }
        cs.sort(java.util.Comparator.comparingDouble(C::k));
        int n = 0;
        for (C c : cs) {
            if (n++ >= 40) break;
            @SuppressWarnings("unchecked") T t = (T) c.t();
            Vector3d nn = t.normal();
            if (s.debug()) s.dbg(String.format(java.util.Locale.ROOT, "    k=%.4f %s | tex=%s oneSided=%s moving=%s block=%s part=%s n=%s corners=(%.3f %.3f %.3f)(%.3f %.3f %.3f)(%.3f %.3f %.3f)",
                    c.k(), c.why(), s.texName(t.tex()), t.oneSided(), s.moving(t), s.triBlock(t),
                    s.partName(t), nn == null ? "-" : v(nn),
                    t.p()[0], t.p()[1], t.p()[2], t.p()[3], t.p()[4], t.p()[5], t.p()[6], t.p()[7], t.p()[8]));
        }
        if (s.debug()) s.dbg("  {} crossing tris, chosen: {}", cs.size(), met == null ? "NONE" : String.format(java.util.Locale.ROOT, "k=%.4f", best));
    }

    // how far the bullet's line runs on from the hit through blocks of the hit block's mod (the machine's cells and
    // core), up to 3 blocks, plus a little past where it leaves them
    public double throughMachine(L level, Object at, Object dir, S hitState) {
        String ns = s.namespace(hitState);
        Object nd = normalize(dir);
        B q = s.mutable();
        double k = 0.0;
        for (; k < 3.0; k += 0.05) {
            s.set(q, floor(s.coordinate(at, 0) + s.coordinate(nd, 0) * (k + 1e-3)), floor(s.coordinate(at, 1) + s.coordinate(nd, 1) * (k + 1e-3)), floor(s.coordinate(at, 2) + s.coordinate(nd, 2) * (k + 1e-3)));
            S st = s.state(level, q);
            if (s.air(st) || !s.namespace(st).equals(ns)) break;
        }
        return Math.min(3.0, k + 0.05);
    }

    public boolean drawnHole(L level, Object hit, Object config, Object dir) {
        long started = s.nanoTime();
        B pos = s.block(hit);
        Object cell = s.cell(pos);
        S hitState = s.state(level, pos);
        long[] shape = s.shape(hitState);
        // a machine's model may lie deeper than a block past where the bullet met its hitbox (a stirling's plate under
        // its top cells, a cyclotron's deck below its side cells, hit at a slant): its surface is looked for as far as
        // the line runs through the machine's blocks
        double through = shape == null ? throughMachine(level, s.location(hit), dir, hitState) : 0.0;
        Object around = s.inflate(cell, 1.0);
        if (through > 1.0) around = s.union(around, s.inflate(s.box(s.location(hit), HoleFaces.add(s.location(hit), HoleFaces.scale(normalize(dir), through, s), s)), 1.0));
        long st0 = s.nanoTime();
        List<T> tris = new ArrayList<>(s.within(level, around));
        long st1 = s.nanoTime();
        boolean drawn = false;
        for (T t : tris) if (s.meets(t, cell)) {
            drawn = true;
            break;
        }
        boolean[] reaches = {false};
        java.util.Set<T> plain = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        tris.addAll(s.models(level, around, pos, cell, reaches, plain));
        // machine windows are air again when the server says so (bulletMachineGlass = false)
        if (!s.windows()) tris.removeIf(windowFilter);
        long st2 = s.nanoTime();
        // blocks whose holes cover their whole face (glass: its clear pixels are glass too)
        Map<B, Boolean> whole = new HashMap<>();
        wholeState.level = level;
        for (int i = 0; i < tris.size(); i++) {
            T t = tris.get(i);
            if (s.triBlock(t) == null || !whole.computeIfAbsent(s.triBlock(t), wholeState)) continue;
            T c = s.whole(t);
            if (plain.remove(t)) plain.add(c);
            tris.set(i, c);
        }
        wholeState.level = null;
        Vector3d d = new Vector3d(s.coordinate(dir, 0), s.coordinate(dir, 1), s.coordinate(dir, 2));
        // from a block before the hit (a renderer's model may stand out of its hitbox), but block models only from the
        // hit on (the bullet went through those before it). A block met by its model's pixels (a door, a scaffold) was
        // met on a 1/16 voxel: its own faces from a voxel before, and nothing much further (a door stops the bullet
        // where it came in: never its far inner face, seen through its window)
        double reachTo = shape == null ? 1.0 + Math.max(1.0, through) : ShapeCells.shell(shape) ? 1.1 : 1.15;
        Vector3d o = new Vector3d(s.coordinate(s.location(hit), 0), s.coordinate(s.location(hit), 1), s.coordinate(s.location(hit), 2)).sub(new Vector3d(d));
        // the nearest shown pixel on the line (of two as near, the one first in the list), looked for only among the
        // triangles in the grid boxes the line passes
        hitRay.prepare(tris, plain, o, d, shape, pos, reachTo);
        new TriGrid<>(tris).each(o, new Vector3d(d).mul(reachTo).add(o), hitRay);
        double best = hitRay.bestK;
        T met = hitRay.bestAt < 0 ? null : tris.get(hitRay.bestAt);
        hitRay.clear();
        long st3 = s.nanoTime();
        if (s.debug()) debugCandidates(tris, plain, o, d, reachTo, shape, pos, drawn, reaches[0], met, best);
        if (met == null) return drawn || reaches[0];
        Vector3d normal = met.normal();
        if (normal == null) return true;
        if (normal.dot(d) > 0) normal.negate();
        Vector3d world = new Vector3d(d).mul(best).add(o);
        boolean scorch = s.scorch(config);
        // a machine's window: a hole as on glass
        s.metWindow(s.window(met.tex()));
        S decalOn = s.metWindow() ? s.glass() : s.ruleState(level, pos, hitState);
        int kind = s.kind(decalOn, config);
        float size = (scorch ? s.scorchSize() : s.holeSize()) * s.holeScale(config) * s.fragScale() * s.waterHole() * (0.8F + 0.4F * (float) Rng.shot(s.shot()).nextDouble());
        int turn = (int) (Rng.shot(s.shot()).nextDouble() * 8);
        if (s.scratch() != null) size = scratchSize();
        double half = size * 0.5;
        Vector3d ref = Math.abs(normal.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        Vector3d t1 = new Vector3d(normal).cross(ref).normalize(), t2 = new Vector3d(normal).cross(t1).normalize();
        if (s.scratch() != null) {
            kind = s.scratchKind(decalOn);
            turn = scratchTurn(t1, t2);
        }
        turn = s.variant(turn);
        Vector3d[] frame = {world, t1, t2, normal};
        // as deep as a step, a bevel or a bar standing out of the face goes (the secure door's ribs)
        double depth = Math.max(1.5 * half, 0.1);
        Object reach = s.inflate(s.box(world.x, world.y, world.z, world.x, world.y, world.z), half * 2.2);
        List<T> near = new ArrayList<>();
        for (T t : tris) if (s.meets(t, reach)) near.add(t);
        TriGrid<T> grid = new TriGrid<>(near);
        List<Piece<T>> pieces = new ArrayList<>();
        for (T t : near) {
            Piece<T> pc = HolePieces.piece(t, frame, half, depth, s.scratch() != null);
            if (pc != null) pieces.add(pc);
        }
        pieces=connectedPieces(pieces,met,frame,half);
        // solid faces first: a see-through face over one in the same plane (grass's side overlay) adds nothing
        pieces.sort(java.util.Comparator.comparing(pc -> pc.tri().tex().seeThrough()));
        long born = s.born(), st4 = s.nanoTime(), hideNs = 0;
        // pieces grouped by what they go with (a block, a renderer's part) and by plane: each group is one hole,
        // facing its own way
        Map<Object, Group<T>> groups = new java.util.LinkedHashMap<>();
        double cs = 1.0 / 32;
        int polyCount = 0, hiddenPieces = 0;
        long shadeNs = 0;
        // the point the hole spreads from, a little out of the face: a piece on another block (the ground behind a
        // door, a wall behind bars) goes only where a straight line from it reaches, not round or under the thing hit
        // several points round it (a small disc on the face) make the shadow's edge soft, like a blast's own size
        Vector3d blast = new Vector3d(normal).mul(0.02).add(world);
        List<Vector3d> blasts = blastPoints(blast, normal, 0.12);
        Map<List<Long>, Double> lit = new HashMap<>();
        for (Piece<T> pc : pieces) {
            // a triangle met only along its edge or at a corner: nothing to draw
            if (!HolePieces.some(pc.poly())) continue;
            boolean elsewhere = s.triBlock(pc.tri()) != null && !s.triBlock(pc.tri()).equals(pos);
            double[] cen = centroid(pc.poly());
            boolean shown = false;
            long sh0 = s.nanoTime();
            Vector3d back = new Vector3d(-s.coordinate(dir, 0), -s.coordinate(dir, 1), -s.coordinate(dir, 2)).normalize();
            for (int s = 0; s <= pc.poly().size() && !shown; s++) {
                double[] sm = s == 0 ? cen : lerp(pc.poly().get(s - 1), cen, 0.2);
                shown = !hidden(grid, pc, sm, back);
            }
            hideNs += s.nanoTime() - sh0;
            if (!shown) {
                hiddenPieces++;
                if (s.debug()) {
                    T by = hiddenBy(grid, pc, cen, pc.frame()[3], 0);
                    if (s.debug()) s.dbg("    piece hidden: on {} n={} corners={} | by {}", s.triBlock(pc.tri()), v(pc.tn()), corners(pc.tri()),
                            by == null ? "-" : s.triBlock(by) + " " + s.texName(by.tex()) + " n=" + (by.normal() == null ? "?" : v(by.normal())) + " corners=" + corners(by));
                }
                continue;
            }
            if (s.debug()) s.dbg("    piece shown: on {} n={} corners={}", s.triBlock(pc.tri()), v(pc.tn()), corners(pc.tri()));
            T t = pc.tri();
            Object owner = s.owner(t);
            // a machine's window and its frame in one plane: two holes, the window's drawn as on glass
            Object key = List.of(owner, Math.round(pc.tn().x * 100), Math.round(pc.tn().y * 100), Math.round(pc.tn().z * 100), Math.round(pc.plane() * 200),
                    s.window(t.tex()));
            Group<T> g = groups.computeIfAbsent(key, k -> new Group<>(t, pc.tn(), pc.plane(), new ArrayList<>(), new ArrayList<>()));
            if (t.tex().seeThrough() && overSolid(g, pc)) continue;
            if (!t.tex().seeThrough()) g.solid().add(pc);
            int before = g.polys().size();
            if (!t.tex().seeThrough()) {
                g.polys().add(pc.poly());
            } else if (t.tex().grid() != null && texels(pc, t.tex(), g.polys())) {
                // cut on the texture's own pixels
            } else {
                // see-through pixels: rows of shown cells (1/32 block, on the hole's grid), alike rows merged
                HolePieces.cells(pc, half, cs, g.polys());
            }
            if (elsewhere && g.polys().size() > before) {
                List<List<double[]>> made = new ArrayList<>(g.polys().subList(before, g.polys().size()));
                g.polys().subList(before, g.polys().size()).clear();
                long st = s.nanoTime();
                for (List<double[]> pl : made) shade(grid, pc, pl, blasts, lit, g.polys());
                shadeNs += s.nanoTime() - st;
                if (g.polys().size() == before) hiddenPieces++;
            }
            polyCount += g.polys().size() - before;
        }
        long st5 = s.nanoTime();
        List<double[]> faces = null;
        Object hitAt = s.point(world.x, world.y, world.z);
        for (Group<T> g : groups.values()) {
            if (g.polys().isEmpty()) continue;
            T first = g.first();
            // the hole's place: the middle of its polygons, positions from there
            Vector3d at = HolePieces.middle(g.polys());
            float[] mesh = HolePieces.pack(g.polys(), g.tn(), at, turn, half);
            B on = s.triBlock(first) != null ? s.triBlock(first) : pos;
            S state = s.state(level, on);
            int light = s.light(level, s.containing(at.x + g.tn().x * 0.05, at.y + g.tn().y * 0.05, at.z + g.tn().z * 0.05));
            // Glass and a solid two-sided plane remain visible from behind.
            // A cutout texture uses each side's own mask.
            if (faces == null && first.oneSided()) faces = oneSidedFaces(near);
            // The two sides of a flat mesh may have different UVs and transparency. Each keeps its own mask.
            boolean front = first.oneSided() && (first.tex().seeThrough() || !backed(faces, g))
                    && !(s.triBlock(first) != null && s.glassLike(state)) && !(s.window(first.tex()));
            // on glass (a glass block, a door's clear window): drawn after the glass behind it, see HoleRender
            boolean late = first.tex().glass() || s.triBlock(first) != null && (s.translucent(state) || s.glassLike(state));
            Object follow = s.anchored(first) ? s.follow(first, at, mesh, light) : null;
            // counted by holeMaxMachines when it is on what a renderer draws (a machine, a door: no block), else by holeMax
            s.addMade(s.point(at.x, at.y, at.z), s.face(hit), turn, born, light, kind, size, null, null, Double.NaN, late, false, mesh,
                    front, s.immutable(on), state, s.moving(first) && !s.anchored(first), follow, hitAt, s.triBlock(first) == null,s.shot());
            if (s.debug()) s.dbg("  hole group: {} polygons at {} on {} tex={} front={} late={} follows={} moving={}", g.polys().size(), v(at), on,
                    s.texName(first.tex()), front, late, follow != null, s.moving(first));
        }
        if (s.debug()) s.dbg("  hole made: at {} normal {}, {} tris near, {} pieces ({} hidden), {} groups, {} polygons", v(world), v(normal), near.size(), pieces.size(),
                hiddenPieces, groups.size(), polyCount);
        s.trim();
        long took = s.nanoTime() - started;
        if (took > 3_000_000L) s.slow(level, pos, took, st1 - st0, st2 - st1, st3 - st2, st4 - st3,
                hideNs, shadeNs, st5 - st4 - hideNs - shadeNs, st5, tris.size(), near.size(), pieces.size(), polyCount);
        return true;
    }
}
