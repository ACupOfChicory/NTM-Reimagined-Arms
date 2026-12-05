package acup.gunfeel;

import java.util.*;
import org.joml.Vector3d;
import static acup.gunfeel.HoleMakingContract.*;
import acup.gunfeel.HoleMakingContract.Clock;
import acup.gunfeel.HoleMakingContract.Vec3;
import acup.gunfeel.HoleMakingContract.Direction;
import acup.gunfeel.HoleMakingContract.BlockPos;
import acup.gunfeel.HoleMakingContract.Mth;
import acup.gunfeel.HoleMakingContract.BlockHitResult;
import acup.gunfeel.HoleMakingContract.BulletConfig;
import acup.gunfeel.HoleMakingContract.ExplosiveAmmo;
import acup.gunfeel.HoleMakingContract.BulletRules;
import acup.gunfeel.HoleMakingContract.RenderShape;
import acup.gunfeel.HoleMakingContract.BlockState;
import acup.gunfeel.HoleMakingContract.VoxelShape;
import acup.gunfeel.HoleMakingContract.ClientLevel;
import acup.gunfeel.HoleMakingContract.PassableClip;
import acup.gunfeel.HoleMakingContract.Cells;
import acup.gunfeel.HoleMakingContract.Structures;
import acup.gunfeel.HoleMakingContract.LightCoordsUtil;
import acup.gunfeel.HoleMakingContract.Blocks;
import acup.gunfeel.HoleMakingContract.BuiltInRegistries;
import acup.gunfeel.HoleMakingContract.GunFeel;
import acup.gunfeel.HoleMakingContract.MachineGlass;
import acup.gunfeel.HoleMakingContract.TextureAtlasSprite;
import acup.gunfeel.HoleMakingContract.Material;
import acup.gunfeel.HoleMakingContract.BakedQuad;
import acup.gunfeel.HoleMakingContract.UVPair;
import acup.gunfeel.HoleMakingContract.MeshShapes;
import acup.gunfeel.HoleMakingContract.RenderedMesh;
import acup.gunfeel.HoleMakingContract.AABB;
import acup.gunfeel.HoleMakingContract.Mask;
import acup.gunfeel.HoleMakingContract.Follow;
import acup.gunfeel.HoleMakingContract.Hole;
import acup.gunfeel.HoleMakingContract.Config;
import acup.gunfeel.HoleMakingContract.Decals;
import static acup.gunfeel.HolePieces.*;
import static acup.gunfeel.HoleShade.*;
import acup.gunfeel.HolePieces.Piece;
import acup.gunfeel.HolePieces.Group;

// Oracle: bodies copied from be4067e. Only fake API names and the deterministic clock differ.
final class OldTracersHoles {
    private static final int SCRATCH_TURN = HoleDecals.SCRATCH_TURN;

    public static float waterHole, fragScale;
    public static int makingShot;
    public static Vec3 scratch;
    public static boolean debugHoles, metWindow;
    private static final Mask NO_PIXELS = HoleMakingContract.NO_PIXELS;
    static void reset() {
        waterHole=scene.water; fragScale=scene.frag; makingShot=scene.shot;
        scratch=scene.scratch; debugHoles=scene.debug; metWindow=false;
    }
    static void dbg(String fmt,Object... args) { if(debugHoles) HoleMakingContract.dbg(fmt,args); }
    static String v(Vec3 p) { return String.format(java.util.Locale.ROOT,"(%.4f %.4f %.4f)",p.x,p.y,p.z); }
    static String v(Vector3d p) { return String.format(java.util.Locale.ROOT,"(%.4f %.4f %.4f)",p.x,p.y,p.z); }
    static Vector3d v(org.joml.Vector3fc p) { return new Vector3d(p.x(),p.y(),p.z()); }
    static String corners(RenderedMesh.Tri t) { return v(t.corner(0))+" "+v(t.corner(1))+" "+v(t.corner(2)); }
    static String ms(long ns) { return String.format(java.util.Locale.ROOT,"%.1f",ns/1e6); }
    static int withVariant(int turn) { return HoleMakingContract.variant(turn); }
    static int holeKind(BlockState st,BulletConfig config) { return HoleMakingContract.kind(st,config); }
    static long holeBorn() { return HoleMakingContract.born(); }
    static boolean hitboxOnly(BlockState st) { return HoleMakingContract.hitboxOnly(st); }
    static boolean glassLike(BlockState st) { return HoleMakingContract.glassLike(st); }
    static boolean translucent(BlockState st) { return HoleMakingContract.translucent(st); }
    static boolean seeThrough(TextureAtlasSprite sp) { return HoleMakingContract.seeThrough(sp); }
    static Map<BakedQuad,Boolean> drawnQuads(ClientLevel l,BlockPos p,BlockState st) { return HoleMakingContract.drawnQuads(l,p,st); }
    static List<BakedQuad> quadsOf(ClientLevel l,BlockPos p,Map<BlockPos,List<BakedQuad>> cache,Direction.Axis axis) { return HoleMakingContract.quadsOf(l,p,cache,axis); }
    static void addMade(Hole hole) { HoleMakingContract.addMade(hole); }
    static void trimHoles() { HoleMakingContract.trimHoles(); }
    // a scratch's turn: the angle that lays its texture's forward (u) along the bullet's way; ea, eb = the world
    // directions the texture's a, b grow along
    public static int scratchTurn(Vector3d ea, Vector3d eb) {
        Vector3d d = new Vector3d(scratch.x, scratch.y, scratch.z);
        int deg = (int) Math.round(Math.toDegrees(Math.atan2(d.dot(eb), d.dot(ea))));
        return SCRATCH_TURN + Math.floorMod(deg, 360);
    }

    public static float scratchSize() {
        return Config.holeSize * 1.4F * (0.9F + 0.2F * (float) Rng.shot(makingShot).nextDouble());
    }

    public static void makeHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        if (debugHoles) {
            BlockState hs = level.getBlockState(hit.getBlockPos());
            dbg("HIT {} {} face={} at={} inside={} dir={} shape={} structureCells={} hitboxOnly={}", hit.getBlockPos(), PassableClip.key(hs), hit.getDirection(),
                    v(hit.getLocation()), hit.isInside(), v(dir), PassableClip.shape(hs) != null, Structures.cells(level, hit.getBlockPos(), hs) != null, hitboxOnly(hs));
        }
        if (drawnHole(level, hit, config, dir)) return;
        dbg("  drawnHole gave up: other paths");
        // a block met by its model's pixels (a door, a scaffold) with nothing found to put the decal on
        if (PassableClip.shape(level.getBlockState(hit.getBlockPos())) != null) {
            meshHole(level, hit, config, dir);
            return;
        }
        // where the ray met the hitbox, on the face's axis
        double boxFace = comp(hit.getLocation(), hit.getDirection().getAxis().ordinal());
        if (!hitboxOnly(level.getBlockState(hit.getBlockPos()))) {
            Vec3 onPixels = alongRay(level, hit, dir, new HashMap<>());
            if (onPixels == null) { dbg("  no shown pixel along the ray (alongRay): no hole"); return; }
            hit = new BlockHitResult(onPixels, hit.getDirection(), hit.getBlockPos(), false);
        }
        BlockPos lightAt = hit.getBlockPos().relative(hit.getDirection());
        int light = LightCoordsUtil.getLightCoords(level, lightAt);
        boolean scorch = config.onImpact != null;
        BlockState decalOn = Cells.ruleState(level, hit.getBlockPos(), level.getBlockState(hit.getBlockPos()));
        int kind = holeKind(decalOn, config);
        float size = (scorch ? Config.scorchSize : Config.holeSize) * ExplosiveAmmo.holeScale(config) * fragScale * waterHole * (0.8F + 0.4F * (float) Rng.shot(makingShot).nextDouble());
        int turn = (int) (Rng.shot(makingShot).nextDouble() * 8);
        if (scratch != null) {
            int[] ax = axes(hit.getDirection());
            double[] ea = new double[3], eb = new double[3];
            ea[ax[0]] = 1;
            eb[ax[1]] = 1;
            kind = Decals.scratch(BulletRules.decal(decalOn).scratch());
            turn = scratchTurn(new Vector3d(ea[0], ea[1], ea[2]), new Vector3d(eb[0], eb[1], eb[2]));
            size = scratchSize();
        }
        turn = withVariant(turn);
        double[] rect = faceRect(level, hit.getBlockPos(), hit.getDirection());
        Mask mask = null;
        double plane = Double.NaN;
        if (!hitboxOnly(level.getBlockState(hit.getBlockPos()))) {
            mask = mask(level, hit, size * 0.5F, rect);
            if (mask == NO_PIXELS) { dbg("  mask: no pixels around the hit: no hole"); return; }
            plane = mask.plane();
            boolean[] solid = mask.solid();
            boolean all = true;
            for (boolean b : solid) all &= b;
            if (all) mask = null;
        }
        // one-sided (seen only from outside, like the face itself) when the pixels lie on the hitbox's face: a closed
        // box such as a full cube (copper grate) or an iron door, whose far inner face shows through its see-through
        // pixels without its holes. Pixels inside the hitbox (iron bars: a plane in the middle) stay two-sided.
        double onAxis = Double.isNaN(plane) ? comp(hit.getLocation(), hit.getDirection().getAxis().ordinal()) : plane;
        boolean cull = (level.getBlockState(hit.getBlockPos()).isCollisionShapeFullBlock(level, hit.getBlockPos()) || Math.abs(onAxis - boxFace) < 1e-3)
                && !glassLike(level.getBlockState(hit.getBlockPos()));
        addMade(new Hole(hit.getLocation(), hit.getDirection(), turn, holeBorn(), light, kind, size, rect, mask, plane,
                translucent(level.getBlockState(hit.getBlockPos())) || glassLike(level.getBlockState(hit.getBlockPos())),
                cull, null, false, hit.getBlockPos().immutable(), level.getBlockState(hit.getBlockPos()), false, null, null, false,makingShot));
        trimHoles();
    }

    // A hole on a block with a 3D model inside its hitbox (steel scaffold, poles): where the bullet's line meets the
    // model's first shown pixel, lying in that face's plane at whatever angle, cut to the faces of that plane (in this
    // block and its neighbours) and to their pixels. mesh = {normal x, y, z, then per polygon: vertex count, then
    // x, y, z (from the hole's pos), u, v per vertex}.
    public static void meshHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        BlockPos pos = hit.getBlockPos();
        Vector3d d = new Vector3d(dir.x, dir.y, dir.z);
        Vector3d o = new Vector3d(hit.getLocation().x - pos.getX(), hit.getLocation().y - pos.getY(), hit.getLocation().z - pos.getZ()).sub(new Vector3d(d).mul(1.5));
        double best = Double.POSITIVE_INFINITY;
        Vector3d at = null, normal = null;
        // a shell (door, trapdoor) stopped the bullet where it came in: the hole is on that face, never further in
        // (its far inner face, seen through the window)
        double reach = PassableClip.shell(level.getBlockState(pos)) ? 1.5 + 0.1 : 2.0;
        Map<BakedQuad, Boolean> own = drawnQuads(level, pos, level.getBlockState(pos));
        boolean hidden = false;
        for (var e : own.entrySet()) {
            BakedQuad q = e.getKey();
            Vector3d n = normalOf(q);
            if (n == null) continue;
            double den = n.dot(d);
            // As with ordinary model capture: a back face does not become the hit surface.
            if (den >= -1e-6) continue;
            double t = n.dot(new Vector3d(q.position0().x(), q.position0().y(), q.position0().z()).sub(o)) / den;
            if (t < 0 || t > reach || t >= best) continue;
            Vector3d pt = new Vector3d(d).mul(t).add(o);
            if (pt.x < -1e-3 || pt.x > 1.001 || pt.y < -1e-3 || pt.y > 1.001 || pt.z < -1e-3 || pt.z > 1.001) continue;
            float[] uv = onQuad(q, pt, 0, 0, 0);
            if (uv == null || !MeshShapes.opaque(q.materialInfo().sprite(), uv[0], uv[1])) continue;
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
            dbg("  meshHole: the face met is hidden by the neighbour: no hole");
            return;
        }
        if (normal.dot(d) > 0) normal.negate();
        boolean scorch = config.onImpact != null;
        BlockState decalOn = Cells.ruleState(level, pos, level.getBlockState(pos));
        int kind = holeKind(decalOn, config);
        float size = (scorch ? Config.scorchSize : Config.holeSize) * ExplosiveAmmo.holeScale(config) * fragScale * waterHole * (0.8F + 0.4F * (float) Rng.shot(makingShot).nextDouble());
        int turn = (int) (Rng.shot(makingShot).nextDouble() * 8);
        if (scratch != null) size = scratchSize();
        double half = size * 0.5;
        // the hole's two axes in the face's plane
        Vector3d ref = Math.abs(normal.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        Vector3d t1 = new Vector3d(normal).cross(ref).normalize(), t2 = new Vector3d(normal).cross(t1).normalize();
        if (scratch != null) {
            kind = Decals.scratch(BulletRules.decal(decalOn).scratch());
            turn = scratchTurn(t1, t2);
        }
        turn = withVariant(turn);
        // the faces in the same plane, here and around
        List<double[]> polys = new ArrayList<>();
        List<Object[]> same = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos np = pos.offset(dx, dy, dz);
            BlockState st = level.getBlockState(np);
            if (st.getRenderShape() != RenderShape.MODEL) continue;
            for (var qe : (np.equals(pos) ? own : drawnQuads(level, np, st)).entrySet()) {
                BakedQuad q = qe.getKey();
                Vector3d n = normalOf(q);
                // faces the game does not draw there take no part of the hole
                if (!qe.getValue() || n == null || n.dot(normal) < 0.999) continue;
                Vector3d p0 = new Vector3d(q.position0().x() + dx, q.position0().y() + dy, q.position0().z() + dz);
                if (Math.abs(new Vector3d(p0).sub(at).dot(normal)) > 2e-3) continue;
                same.add(new Object[] {q, new int[] {dx, dy, dz}});
            }
        }
        int grid = Math.max(1, (int) Math.ceil(2 * half * 32));
        double cs = 2 * half / grid;
        for (Object[] e : same) {
            BakedQuad q = (BakedQuad) e[0];
            int[] off = (int[]) e[1];
            List<Vector3d> outline = outline(q, off);
            if (seeThrough(q.materialInfo().sprite())) {
                // The same exact path as drawnHole: texture pixels, rather than a grid around the hole's centre.
                var texture=RenderedMesh.atlasSprite(q.materialInfo().sprite());
                List<List<double[]>> clipped=new ArrayList<>();
                boolean exact=true;
                for(int triangle=0;triangle<2;triangle++) {
                    int[] corners=triangle==0?new int[]{0,1,2}:new int[]{0,2,3};
                    double[] points=new double[9];float[] coords=new float[6];
                    for(int i=0;i<3;i++) {
                        var v=q.position(corners[i]);points[i*3]=v.x()+off[0];points[i*3+1]=v.y()+off[1];points[i*3+2]=v.z()+off[2];
                        coords[i*2]=UVPair.unpackU(q.packedUV(corners[i]));coords[i*2+1]=UVPair.unpackV(q.packedUV(corners[i]));
                    }
                    var tri=new RenderedMesh.Tri(points,coords,texture,true,false,null,null);
                    var pc=HolePieces.piece(tri,new Vector3d[]{at,t1,t2,normal},half,2e-3,scratch != null);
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
                    float[] uv = onQuad(q, c, off[0], off[1], off[2]);
                    if (uv == null || !MeshShapes.opaque(q.materialInfo().sprite(), uv[0], uv[1])) continue;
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
        Vec3 world = new Vec3(pos.getX() + at.x, pos.getY() + at.y, pos.getZ() + at.z);
        int light = LightCoordsUtil.getLightCoords(level, pos);
        addMade(new Hole(world, hit.getDirection(), turn, holeBorn(), light, kind, size, null, null, Double.NaN,
                translucent(level.getBlockState(pos)) || glassLike(level.getBlockState(pos)), false, mesh,
                !glassLike(level.getBlockState(pos)), pos.immutable(), level.getBlockState(pos), false, null, null, false,makingShot));
        trimHoles();
    }

    // A hole as a decal over what is drawn there: block models (this block and its neighbours, without the faces a
    // neighbour hides) and what renderers draw (NTM's machines and doors). It goes on the first shown pixel the
    // bullet's line meets; its square lies in that face's plane. Every drawn face near it gets its part: faces turned
    // up to 60 degrees from it projected along its normal (as the shooter sees them: steps, bevels, bars in front),
    // steeper ones up to 90 degrees unfolded into its plane about the line where their planes meet (over a block's
    // edge like over a folded sheet) when they reach that line. Faces hidden behind others towards the shooter are
    // left out. false = nothing drawn to put it on (the hitbox hole instead).
    // every triangle the bullet's line crosses near the hit, and why it was or was not the one the hole goes on
    public static void debugCandidates(List<RenderedMesh.Tri> tris, java.util.Set<RenderedMesh.Tri> plain, Vector3d o, Vector3d d, double reachTo,
            long[] shape, BlockPos pos, boolean drawn, boolean reaches, RenderedMesh.Tri met, double best) {
        int ber = 0, models = 0;
        for (RenderedMesh.Tri t : tris) if (t.block() == null) ber++; else models++;
        dbg("  tris: {} from renderers, {} from block models (plain {}), renderer tris in the hit block: {}, model reaching in: {}, ray from {} along {}, k range 0..{}",
                ber, models, plain.size(), drawn, reaches, v(o), v(d), reachTo);
        record C(double k, RenderedMesh.Tri t, String why) {
        }
        List<C> cs = new ArrayList<>();
        for (RenderedMesh.Tri t : tris) {
            double k = t.cross(o, d);
            if (Double.isNaN(k) || k < -1.0 || k > Math.max(3.0, reachTo + 1.0)) continue;
            double from = !plain.contains(t) ? 0.0 : shape != null && pos.equals(t.block()) ? 0.89 : 0.99;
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
            RenderedMesh.Tri t = c.t();
            Vector3d nn = t.normal();
            dbg(String.format(java.util.Locale.ROOT, "    k=%.4f %s | tex=%s oneSided=%s moving=%s block=%s part=%s n=%s corners=(%.3f %.3f %.3f)(%.3f %.3f %.3f)(%.3f %.3f %.3f)",
                    c.k(), c.why(), RenderedMesh.texName(t.tex()), t.oneSided(), t.moving(), t.block(),
                    t.anchor() == null ? "-" : t.anchor().key().code().getSimpleName() + "#" + t.anchor().key().n(), nn == null ? "-" : v(nn),
                    t.p()[0], t.p()[1], t.p()[2], t.p()[3], t.p()[4], t.p()[5], t.p()[6], t.p()[7], t.p()[8]));
        }
        dbg("  {} crossing tris, chosen: {}", cs.size(), met == null ? "NONE" : String.format(java.util.Locale.ROOT, "k=%.4f", best));
    }

    // how far the bullet's line runs on from the hit through blocks of the hit block's mod (the machine's cells and
    // core), up to 3 blocks, plus a little past where it leaves them
    public static double throughMachine(ClientLevel level, Vec3 at, Vec3 dir, BlockState hitState) {
        String ns = BuiltInRegistries.BLOCK.getKey(hitState.getBlock()).getNamespace();
        Vec3 nd = dir.normalize();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        double k = 0.0;
        for (; k < 3.0; k += 0.05) {
            q.set(Mth.floor(at.x + nd.x * (k + 1e-3)), Mth.floor(at.y + nd.y * (k + 1e-3)), Mth.floor(at.z + nd.z * (k + 1e-3)));
            BlockState st = level.getBlockState(q);
            if (st.isAir() || !BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace().equals(ns)) break;
        }
        return Math.min(3.0, k + 0.05);
    }

    public static boolean drawnHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        long started = Clock.nanoTime();
        BlockPos pos = hit.getBlockPos();
        AABB cell = new AABB(pos);
        BlockState hitState = level.getBlockState(pos);
        long[] shape = PassableClip.shape(hitState);
        // a machine's model may lie deeper than a block past where the bullet met its hitbox (a stirling's plate under
        // its top cells, a cyclotron's deck below its side cells, hit at a slant): its surface is looked for as far as
        // the line runs through the machine's blocks
        double through = shape == null ? throughMachine(level, hit.getLocation(), dir, hitState) : 0.0;
        AABB around = cell.inflate(1.0);
        if (through > 1.0) around = around.minmax(new AABB(hit.getLocation(), hit.getLocation().add(dir.normalize().scale(through))).inflate(1.0));
        long st0 = Clock.nanoTime();
        List<RenderedMesh.Tri> tris = new ArrayList<>(RenderedMesh.within(level, around));
        long st1 = Clock.nanoTime();
        boolean drawn = false;
        for (RenderedMesh.Tri t : tris) if (t.meets(cell)) {
            drawn = true;
            break;
        }
        boolean[] reaches = {false};
        java.util.Set<RenderedMesh.Tri> plain = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        tris.addAll(RenderedMesh.models(level, around, pos, cell, reaches, plain));
        // machine windows are air again when the server says so (bulletMachineGlass = false)
        if (!MachineGlass.on()) tris.removeIf(t -> t.tex() instanceof RenderedMesh.Window);
        long st2 = Clock.nanoTime();
        // blocks whose holes cover their whole face (glass: its clear pixels are glass too)
        Map<BlockPos, Boolean> whole = new HashMap<>();
        for (int i = 0; i < tris.size(); i++) {
            RenderedMesh.Tri t = tris.get(i);
            if (t.block() == null || !whole.computeIfAbsent(t.block(), b -> hitboxOnly(level.getBlockState(b)))) continue;
            RenderedMesh.Tri c = new RenderedMesh.Tri(t.p(), t.uv(), RenderedMesh.GLASS_TEX, t.oneSided(), t.moving(), t.anchor(), t.block());
            if (plain.remove(t)) plain.add(c);
            tris.set(i, c);
        }
        Vector3d d = new Vector3d(dir.x, dir.y, dir.z);
        // from a block before the hit (a renderer's model may stand out of its hitbox), but block models only from the
        // hit on (the bullet went through those before it). A block met by its model's pixels (a door, a scaffold) was
        // met on a 1/16 voxel: its own faces from a voxel before, and nothing much further (a door stops the bullet
        // where it came in: never its far inner face, seen through its window)
        double reachTo = shape == null ? 1.0 + Math.max(1.0, through) : ShapeCells.shell(shape) ? 1.1 : 1.15;
        Vector3d o = new Vector3d(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z).sub(new Vector3d(d));
        // the nearest shown pixel on the line (of two as near, the one first in the list), looked for only among the
        // triangles in the grid boxes the line passes
        double[] bestK = {Double.POSITIVE_INFINITY};
        int[] bestAt = {-1};
        new TriGrid<>(tris).each(o, new Vector3d(d).mul(reachTo).add(o), i -> {
            RenderedMesh.Tri t = tris.get(i);
            double k = t.cross(o, d);
            double from = !plain.contains(t) ? 0.0 : shape != null && pos.equals(t.block()) ? 0.89 : 0.99;
            if (Double.isNaN(k) || k > reachTo || k < from || k > bestK[0] || (k == bestK[0] && i > bestAt[0])) return false;
            if (t.oneSided()) {
                Vector3d tn = t.normal();
                if (tn == null || tn.dot(d) > 0) return false;
            }
            Vector3d pt = new Vector3d(d).mul(k).add(o);
            double[] w = t.weights(pt, 1e-4);
            if (w == null || !t.opaqueAt(w)) return false;
            bestK[0] = k;
            bestAt[0] = i;
            return false;
        });
        double best = bestK[0];
        RenderedMesh.Tri met = bestAt[0] < 0 ? null : tris.get(bestAt[0]);
        long st3 = Clock.nanoTime();
        if (debugHoles) debugCandidates(tris, plain, o, d, reachTo, shape, pos, drawn, reaches[0], met, best);
        if (met == null) return drawn || reaches[0];
        Vector3d normal = met.normal();
        if (normal == null) return true;
        if (normal.dot(d) > 0) normal.negate();
        Vector3d world = new Vector3d(d).mul(best).add(o);
        boolean scorch = config.onImpact != null;
        // a machine's window: a hole as on glass
        metWindow = met.tex() instanceof RenderedMesh.Window;
        BlockState decalOn = metWindow ? Blocks.GLASS.defaultBlockState() : Cells.ruleState(level, pos, hitState);
        int kind = holeKind(decalOn, config);
        float size = (scorch ? Config.scorchSize : Config.holeSize) * ExplosiveAmmo.holeScale(config) * fragScale * waterHole * (0.8F + 0.4F * (float) Rng.shot(makingShot).nextDouble());
        int turn = (int) (Rng.shot(makingShot).nextDouble() * 8);
        if (scratch != null) size = scratchSize();
        double half = size * 0.5;
        Vector3d ref = Math.abs(normal.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0);
        Vector3d t1 = new Vector3d(normal).cross(ref).normalize(), t2 = new Vector3d(normal).cross(t1).normalize();
        if (scratch != null) {
            kind = Decals.scratch(BulletRules.decal(decalOn).scratch());
            turn = scratchTurn(t1, t2);
        }
        turn = withVariant(turn);
        Vector3d[] frame = {world, t1, t2, normal};
        // as deep as a step, a bevel or a bar standing out of the face goes (the secure door's ribs)
        double depth = Math.max(1.5 * half, 0.1);
        AABB reach = new AABB(world.x, world.y, world.z, world.x, world.y, world.z).inflate(half * 2.2);
        List<RenderedMesh.Tri> near = new ArrayList<>();
        for (RenderedMesh.Tri t : tris) if (t.meets(reach)) near.add(t);
        TriGrid<RenderedMesh.Tri> grid = new TriGrid<>(near);
        List<Piece<RenderedMesh.Tri>> pieces = new ArrayList<>();
        for (RenderedMesh.Tri t : near) {
            Piece<RenderedMesh.Tri> pc = HolePieces.piece(t, frame, half, depth, scratch != null);
            if (pc != null) pieces.add(pc);
        }
        pieces=connectedPieces(pieces,met,frame,half);
        // solid faces first: a see-through face over one in the same plane (grass's side overlay) adds nothing
        pieces.sort(java.util.Comparator.comparing(pc -> pc.tri().tex().seeThrough()));
        long born = holeBorn(), st4 = Clock.nanoTime(), hideNs = 0;
        // pieces grouped by what they go with (a block, a renderer's part) and by plane: each group is one hole,
        // facing its own way
        Map<Object, Group<RenderedMesh.Tri>> groups = new java.util.LinkedHashMap<>();
        double cs = 1.0 / 32;
        int polyCount = 0, hiddenPieces = 0;
        long shadeNs = 0;
        // the point the hole spreads from, a little out of the face: a piece on another block (the ground behind a
        // door, a wall behind bars) goes only where a straight line from it reaches, not round or under the thing hit
        // several points round it (a small disc on the face) make the shadow's edge soft, like a blast's own size
        Vector3d blast = new Vector3d(normal).mul(0.02).add(world);
        List<Vector3d> blasts = blastPoints(blast, normal, 0.12);
        Map<List<Long>, Double> lit = new HashMap<>();
        for (Piece<RenderedMesh.Tri> pc : pieces) {
            // a triangle met only along its edge or at a corner: nothing to draw
            if (!HolePieces.some(pc.poly())) continue;
            boolean elsewhere = pc.tri().block() != null && !pc.tri().block().equals(pos);
            double[] cen = centroid(pc.poly());
            boolean shown = false;
            long sh0 = Clock.nanoTime();
            Vector3d back = new Vector3d(-dir.x, -dir.y, -dir.z).normalize();
            for (int s = 0; s <= pc.poly().size() && !shown; s++) {
                double[] sm = s == 0 ? cen : lerp(pc.poly().get(s - 1), cen, 0.2);
                shown = !hidden(grid, pc, sm, back);
            }
            hideNs += Clock.nanoTime() - sh0;
            if (!shown) {
                hiddenPieces++;
                if (debugHoles) {
                    RenderedMesh.Tri by = hiddenBy(grid, pc, cen, pc.frame()[3], 0);
                    dbg("    piece hidden: on {} n={} corners={} | by {}", pc.tri().block(), v(pc.tn()), corners(pc.tri()),
                            by == null ? "-" : by.block() + " " + RenderedMesh.texName(by.tex()) + " n=" + (by.normal() == null ? "?" : v(by.normal())) + " corners=" + corners(by));
                }
                continue;
            }
            if (debugHoles) dbg("    piece shown: on {} n={} corners={}", pc.tri().block(), v(pc.tn()), corners(pc.tri()));
            RenderedMesh.Tri t = pc.tri();
            Object owner = t.anchor() != null ? List.of(t.anchor().be(), t.anchor().key()) : t.block() != null ? t.block() : "";
            // a machine's window and its frame in one plane: two holes, the window's drawn as on glass
            Object key = List.of(owner, Math.round(pc.tn().x * 100), Math.round(pc.tn().y * 100), Math.round(pc.tn().z * 100), Math.round(pc.plane() * 200),
                    t.tex() instanceof RenderedMesh.Window);
            Group<RenderedMesh.Tri> g = groups.computeIfAbsent(key, k -> new Group<>(t, pc.tn(), pc.plane(), new ArrayList<>(), new ArrayList<>()));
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
                long st = Clock.nanoTime();
                for (List<double[]> pl : made) shade(grid, pc, pl, blasts, lit, g.polys());
                shadeNs += Clock.nanoTime() - st;
                if (g.polys().size() == before) hiddenPieces++;
            }
            polyCount += g.polys().size() - before;
        }
        long st5 = Clock.nanoTime();
        List<double[]> faces = null;
        Vec3 hitAt = new Vec3(world.x, world.y, world.z);
        for (Group<RenderedMesh.Tri> g : groups.values()) {
            if (g.polys().isEmpty()) continue;
            RenderedMesh.Tri first = g.first();
            // the hole's place: the middle of its polygons, positions from there
            Vector3d at = HolePieces.middle(g.polys());
            float[] mesh = HolePieces.pack(g.polys(), g.tn(), at, turn, half);
            BlockPos on = first.block() != null ? first.block() : pos;
            BlockState state = level.getBlockState(on);
            int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.x + g.tn().x * 0.05, at.y + g.tn().y * 0.05, at.z + g.tn().z * 0.05));
            // Glass and a solid two-sided plane remain visible from behind.
            // A cutout texture uses each side's own mask.
            if (faces == null && first.oneSided()) faces = oneSidedFaces(near);
            // The two sides of a flat mesh may have different UVs and transparency. Each keeps its own mask.
            boolean front = first.oneSided() && (first.tex().seeThrough() || !backed(faces, g))
                    && !(first.block() != null && glassLike(state)) && !(first.tex() instanceof RenderedMesh.Window);
            // on glass (a glass block, a door's clear window): drawn after the glass behind it, see HoleRender
            boolean late = first.tex().glass() || first.block() != null && (translucent(state) || glassLike(state));
            Follow follow = first.anchor() == null ? null : new Follow(first.anchor(), at, mesh, light);
            // counted by holeMaxMachines when it is on what a renderer draws (a machine, a door: no block), else by holeMax
            addMade(new Hole(new Vec3(at.x, at.y, at.z), hit.getDirection(), turn, born, light, kind, size, null, null, Double.NaN, late, false, mesh,
                    front, on.immutable(), state, first.moving() && first.anchor() == null, follow, hitAt, first.block() == null,makingShot));
            dbg("  hole group: {} polygons at {} on {} tex={} front={} late={} follows={} moving={}", g.polys().size(), v(at), on,
                    RenderedMesh.texName(first.tex()), front, late, follow != null, first.moving());
        }
        dbg("  hole made: at {} normal {}, {} tris near, {} pieces ({} hidden), {} groups, {} polygons", v(world), v(normal), near.size(), pieces.size(),
                hiddenPieces, groups.size(), polyCount);
        trimHoles();
        long took = Clock.nanoTime() - started;
        if (took > 3_000_000L) GunFeel.LOGGER.info("Bullet hole on {} took {} ms: renderers {}, block models {}, hit point {}, pieces {}, hidden test {}, shadow {}, cells {}, meshes {} ({} triangles, {} near, {} pieces, {} polygons)",
                level.getBlockState(pos), took / 1_000_000L, ms(st1 - st0), ms(st2 - st1), ms(st3 - st2), ms(st4 - st3), ms(hideNs), ms(shadeNs),
                ms(st5 - st4 - hideNs - shadeNs), ms(Clock.nanoTime() - st5), tris.size(), near.size(), pieces.size(), polyCount);
        return true;
    }

    public static Vector3d normalOf(BakedQuad q) {
        Vector3d p0 = v(q.position0()), p1 = v(q.position1()), p2 = v(q.position2()), p3 = v(q.position3());
        Vector3d n = new Vector3d(p1).sub(p0).cross(new Vector3d(p2).sub(p0));
        if (n.lengthSquared() < 1e-12) n = new Vector3d(p2).sub(p0).cross(new Vector3d(p3).sub(p0));
        if (n.lengthSquared() < 1e-12) return null;
        return n.normalize();
    }

    // atlas (u, v) of the quad at the point in its plane (block offset off), null = not on it
    public static float[] onQuad(BakedQuad q, Vector3d pt, int ox, int oy, int oz) {
        for (int t = 0; t < 2; t++) {
            int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
            Vector3d pa = v(q.position(a)).add(ox, oy, oz), pb = v(q.position(b)).add(ox, oy, oz), pc = v(q.position(c)).add(ox, oy, oz);
            Vector3d e0 = new Vector3d(pb).sub(pa), e1 = new Vector3d(pc).sub(pa), e2 = new Vector3d(pt).sub(pa);
            double d00 = e0.dot(e0), d01 = e0.dot(e1), d11 = e1.dot(e1), d20 = e2.dot(e0), d21 = e2.dot(e1);
            double den = d00 * d11 - d01 * d01;
            if (Math.abs(den) < 1e-14) continue;
            double wb = (d11 * d20 - d01 * d21) / den, wc = (d00 * d21 - d01 * d20) / den, wa = 1 - wb - wc;
            if (wa < -1e-4 || wb < -1e-4 || wc < -1e-4) continue;
            float u = (float) (wa * UVPair.unpackU(q.packedUV(a)) + wb * UVPair.unpackU(q.packedUV(b)) + wc * UVPair.unpackU(q.packedUV(c)));
            float vv = (float) (wa * UVPair.unpackV(q.packedUV(a)) + wb * UVPair.unpackV(q.packedUV(b)) + wc * UVPair.unpackV(q.packedUV(c)));
            return new float[] {u, vv};
        }
        return null;
    }

    public static List<Vector3d> outline(BakedQuad q, int[] off) {
        List<Vector3d> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Vector3d p = v(q.position(i)).add(off[0], off[1], off[2]);
            if (out.isEmpty() || out.get(out.size() - 1).distanceSquared(p) > 1e-12) out.add(p);
        }
        if (out.size() > 1 && out.get(0).distanceSquared(out.get(out.size() - 1)) < 1e-12) out.remove(out.size() - 1);
        return out;
    }

    // the quad's pixel at (lu, lv) of the block on the face's two axes: -1 the quad is not there, 0 see-through, 1 shown
    public static int sample(BakedQuad q, int[] ax, double lu, double lv) {
        org.joml.Vector3fc p0 = q.position0(), p1 = q.position1(), p3 = q.position3();
        double ax0 = p0.get(ax[0]), ay0 = p0.get(ax[1]);
        double e1x = p1.get(ax[0]) - ax0, e1y = p1.get(ax[1]) - ay0, e2x = p3.get(ax[0]) - ax0, e2y = p3.get(ax[1]) - ay0;
        double det = e1x * e2y - e1y * e2x;
        if (Math.abs(det) < 1e-9) return -1;
        double dx = lu - ax0, dy = lv - ay0;
        double a = (dx * e2y - dy * e2x) / det, b = (e1x * dy - e1y * dx) / det;
        if (a < -1e-4 || a > 1 + 1e-4 || b < -1e-4 || b > 1 + 1e-4) return -1;
        TextureAtlasSprite sprite = q.materialInfo().sprite();
        var contents = sprite.contents();
        float du = sprite.getU1() - sprite.getU0(), dv = sprite.getV1() - sprite.getV0();
        if (du == 0F || dv == 0F) return 1;
        long uv0 = q.packedUV0(), uv1 = q.packedUV1(), uv3 = q.packedUV3();
        float tu = UVPair.unpackU(uv0), tv = UVPair.unpackV(uv0);
        float u = (float) (tu + a * (UVPair.unpackU(uv1) - tu) + b * (UVPair.unpackU(uv3) - tu));
        float v = (float) (tv + a * (UVPair.unpackV(uv1) - tv) + b * (UVPair.unpackV(uv3) - tv));
        int px = Math.clamp((int) ((u - sprite.getU0()) / du * contents.width()), 0, contents.width() - 1);
        int py = Math.clamp((int) ((v - sprite.getV0()) / dv * contents.height()), 0, contents.height() - 1);
        return contents.isTransparent(0, px, py) ? 0 : 1;
    }

    // Where along the face's axis the block's model shows a pixel at (lu, lv) of the block (0..1 inside the block),
    // NaN = nowhere. Only the model's face nearest to the hit side counts: through a see-through pixel of a cube's
    // front (copper grate) the back face shows, but the hole is not on it.
    public static double shows(ClientLevel level, BlockPos pos, Map<BlockPos, List<BakedQuad>> cache, Direction face, int[] ax, double lu, double lv) {
        int normal = face.getAxis().ordinal();
        int step = face.getAxisDirection().getStep();
        double near = Double.NaN;
        boolean shown = false;
        for (BakedQuad q : quadsOf(level, pos, cache, face.getAxis())) {
            int px = sample(q, ax, lu, lv);
            if (px < 0) continue;
            double depth = q.position0().get(normal);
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
    public static Vec3 alongRay(ClientLevel level, BlockHitResult hit, Vec3 dir, Map<BlockPos, List<BakedQuad>> cache) {
        Direction face = hit.getDirection();
        int[] ax = axes(face);
        int normal = face.getAxis().ordinal();
        int step = face.getAxisDirection().getStep();
        BlockPos pos = hit.getBlockPos();
        Vec3 at = hit.getLocation();
        double dn = comp(dir, normal);
        if (Math.abs(dn) < 1e-6) return at;
        double base = normal == 0 ? pos.getX() : normal == 1 ? pos.getY() : pos.getZ();
        double hp = comp(at, normal) - base;
        List<BakedQuad> quads = quadsOf(level, pos, cache, face.getAxis());
        // the model's planes from the hit side inward
        java.util.TreeSet<Double> planes = new java.util.TreeSet<>((x, y) -> Double.compare((hp - x) * step, (hp - y) * step));
        for (BakedQuad q : quads) {
            double d = q.position0().get(normal);
            if ((hp - d) * step >= -1e-4) planes.add(d);
        }
        for (double d : planes) {
            Vec3 p = at.add(dir.scale((d - hp) / dn));
            double lu = comp(p, ax[0]) - (ax[0] == 0 ? pos.getX() : ax[0] == 1 ? pos.getY() : pos.getZ());
            double lv = comp(p, ax[1]) - (ax[1] == 0 ? pos.getX() : ax[1] == 1 ? pos.getY() : pos.getZ());
            if (lu < -1e-4 || lu > 1 + 1e-4 || lv < -1e-4 || lv > 1 + 1e-4) return null;
            // the first of the model's faces on the line decides: its pixel shown = the hole is here; see-through =
            // none (the bullet was stopped on the edge of a pixel; a hole on the back face, seen through the front, looks wrong)
            boolean covered = false;
            for (BakedQuad q : quads) {
                if (Math.abs(q.position0().get(normal) - d) > 1e-4) continue;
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
    public static Mask mask(ClientLevel level, BlockHitResult hit, float half, double[] rect) {
        Direction face = hit.getDirection();
        int[] ax = axes(face);
        int normal = face.getAxis().ordinal();
        double pu = comp(hit.getLocation(), ax[0]), pv = comp(hit.getLocation(), ax[1]);
        double u0 = Math.max(pu - half, rect[0]), u1 = Math.min(pu + half, rect[1]);
        double v0 = Math.max(pv - half, rect[2]), v1 = Math.min(pv + half, rect[3]);
        if (u0 >= u1 || v0 >= v1) return NO_PIXELS;
        int i0 = (int) Math.floor(u0 * 16), i1 = (int) Math.ceil(u1 * 16), j0 = (int) Math.floor(v0 * 16), j1 = (int) Math.ceil(v1 * 16);
        int w = i1 - i0, h = j1 - j0;
        boolean[] solid = new boolean[w * h];
        boolean any = false;
        // the hole lies on the shown pixels nearest to the side it was hit from
        double plane = Double.NaN;
        int step = face.getAxisDirection().getStep();
        Map<BlockPos, List<BakedQuad>> quads = new HashMap<>();
        int depth = normal == 0 ? hit.getBlockPos().getX() : normal == 1 ? hit.getBlockPos().getY() : hit.getBlockPos().getZ();
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                double cu = (i0 + i + 0.5) / 16.0, cv = (j0 + j + 0.5) / 16.0;
                int[] at = new int[3];
                at[ax[0]] = (int) Math.floor(cu);
                at[ax[1]] = (int) Math.floor(cv);
                at[normal] = depth;
                BlockPos bp = new BlockPos(at[0], at[1], at[2]);
                BlockState st = level.getBlockState(bp);
                boolean s;
                if (hitboxOnly(st)) {
                    s = true;
                } else {
                    double d = shows(level, bp, quads, face, ax, cu - at[ax[0]], cv - at[ax[1]]);
                    s = !Double.isNaN(d);
                    if (s && (Double.isNaN(plane) || (d + depth - plane) * step > 0)) plane = d + depth;
                }
                solid[j * w + i] = s;
                any |= s;
            }
        }
        if (!any) return NO_PIXELS;
        // never in front of the hit point (the hitbox's face)
        if (!Double.isNaN(plane) && (plane - comp(hit.getLocation(), normal)) * step > 0) plane = comp(hit.getLocation(), normal);
        return new Mask(i0, j0, w, h, solid, plane);
    }

    // the face's two axes: u, v as world axis indices (0 x, 1 y, 2 z)
    public static int[] axes(Direction face) {
        return switch (face.getAxis()) {
            case X -> new int[] {2, 1};
            case Y -> new int[] {0, 2};
            default -> new int[] {0, 1};
        };
    }

    public static double comp(Vec3 v, int axis) {
        return axis == 0 ? v.x : axis == 1 ? v.y : v.z;
    }

    // The part of the face a hole may cover: the hit block's hitbox face, carried over onto a neighbour in the same
    // wall (its hitbox has a face in the same plane, not covered by a block in front), so a mark on the seam of two
    // blocks is not cut there: a wall of full blocks, a row of iron bars, scaffolding.
    public static double[] faceRect(ClientLevel level, BlockPos pos, Direction face) {
        int[] ax = axes(face);
        int normal = face.getAxis().ordinal();
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        AABB box = bounds(level, pos);
        double plane = positive ? comp(box.getMaxPosition(), normal) : comp(box.getMinPosition(), normal);
        double[] r = {comp(box.getMinPosition(), ax[0]), comp(box.getMaxPosition(), ax[0]), comp(box.getMinPosition(), ax[1]), comp(box.getMaxPosition(), ax[1])};
        for (Direction d : Direction.values()) {
            if (d.getAxis() == face.getAxis()) continue;
            int axis = d.getAxis().ordinal();
            boolean up = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int slot = (axis == ax[0] ? 0 : 2) + (up ? 1 : 0);
            // only where this block's face reaches its side of the block
            double edge = up ? Math.ceil(r[slot] - 1e-4) : Math.floor(r[slot] + 1e-4);
            if (Math.abs(r[slot] - edge) > 1e-4) continue;
            BlockPos n = pos.relative(d);
            if (level.getBlockState(n).getCollisionShape(level, n).isEmpty()) continue;
            AABB nb = bounds(level, n);
            double np = positive ? comp(nb.getMaxPosition(), normal) : comp(nb.getMinPosition(), normal);
            if (Math.abs(np - plane) > 1e-4) continue;
            BlockPos front = n.relative(face);
            if (level.getBlockState(front).isCollisionShapeFullBlock(level, front)) continue;
            r[slot] = up ? comp(nb.getMaxPosition(), axis) : comp(nb.getMinPosition(), axis);
        }
        return r;
    }

    public static AABB bounds(ClientLevel level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
    }
}
