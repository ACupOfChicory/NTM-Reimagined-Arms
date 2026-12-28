package acup.gunfeel;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

// A bullet's path through blocks, the same on the server (hits) and the client (tracers, holes).
final class BulletClip<L,S,P,V,H,Q> {
    interface Access<L,S,P,V,H,Q> {
        V location(H hit);
        P pos(H hit);
        int face(H hit);
        boolean inside(H hit);
        boolean miss(H hit);
        /** a pane or a wire: a pixel thick, whatever else the block holds */
        boolean glass(H hit);
        int x(P pos);
        int y(P pos);
        int z(P pos);
        double vx(V v);
        double vy(V v);
        double vz(V v);
        V subtract(V a, V b);
        V addScaled(V at, V dir, double scale);
        double distanceSqr(V a, V b);
        P relative(P pos, int face);
        P immutable(P pos);
        H hit(double x, double y, double z, int face, P pos);
        V makePoint(double x, double y, double z);
        H hit(V at, int face, P pos);
        H miss(V to, double dx, double dy, double dz);
        H walk(L level, V from, V to, Set<P> skip);
        /**
         * the first block of a moving build (a ship of Sable's, 1.21.1) on the way: its point in the world, its place where
         * the level keeps the build, far off ({@link BulletClip#elsewhere}). Null: none, or a game without such builds
         */
        default H moving(L level, V from, V to) { return null; }
        S state(L level, P pos);
        long[] shape(S state);
        /** of the block at pos: a copycat's by what it is clad in, else its state's */
        default long[] shape(L level, P pos, S state) { return shape(state); }
        long[] cells(L level, P pos, S state);
        boolean present(long[] bits);
        H model(long[] bits, P pos, V from, V to, boolean exit, boolean cells, int hidden);
        H solid(L level, P pos, S state, V from, V to);
        long[][] mask(S state);
        boolean fullCube(S state);
        boolean shown(S state, S neighbour, int face);
        Object[] faces();
        int ordinal(Object face);
        void step(L level, int step, H hit, S state);
        void modelStep(L level, H in, H solid);
        void gap(L level, S state, H hit, long[] cells, long[] vox);
        boolean anyThrough();
        P cursor();
        P set(P pos, int x, int y, int z);
        boolean air(S state);
        ThroughWalk.Visit<P> throughVisit(L level, V from, V end, Consumer<H> passed);
        Q collision(L level, P pos, S state);
        Q outline(L level, P pos, S state);
        boolean empty(Q shape);
        Q blockShape();
        H shapeClip(Q shape, V from, V to, P pos);
        boolean passable(S state);
        boolean through(S state);
        boolean isLevel(L level);
        double glassPath();
        H interaction(L level, Object context, S state, P pos, V from, V to);
        V contextFrom(Object context);
        V contextTo(Object context);
    }
    private final Access<L,S,P,V,H,Q> a;
    BulletClip(Access<L,S,P,V,H,Q> access) { a = access; }

    static <C,H> H walk(double fx, double fy, double fz, double tx, double ty, double tz, C context,
            BlockWalk.Visit<C,H> visit, BlockWalk.Miss<C,H> miss) {
        return BlockWalk.walk(fx, fy, fz, tx, ty, tz, context, visit, miss);
    }
    // a model inside its hitbox: only the model's cells stop a bullet (march), whatever the collision box
    // (scaffolding has none unless you stand on it). A shell (door, trapdoor) keeps its hitbox: see clip().
    int blockShape(S state, L level, P pos, Set<P> skip) {
        if (skip instanceof Passed<P> passed) passed.at = pos;
        if (a.passable(state) || skip.contains(pos) || a.through(state)) return -1;
        long[] vox = a.shape(level, pos, state);
        if (vox != null && !ShapeCells.shell(vox)) return 1;
        if (a.isLevel(level) && a.cells(level, pos, state) != null) return 1;
        return 0;
    }

    H blockHit(L level, Object context, P pos) {
        S state = a.state(level, pos);
        V from = a.contextFrom(context), to = a.contextTo(context);
        H block = a.interaction(level, context, state, pos, from, to);
        // No fluid is read: this context's is Fluid.NONE (its one constructor), whose canPick is false, so the game's
        // fluid shape here is always empty and its clip null (the owner's word, 2026-11-20: the empty read gone). The
        // game's choice between the block and the fluid stays as it was against that null: a hit at a distance that is
        // NaN or past Double.MAX_VALUE (+infinity) was not the block's but the fluid's null, and still is
        double b = block == null ? Double.MAX_VALUE : a.distanceSqr(a.contextFrom(context), a.location(block));
        return b <= Double.MAX_VALUE ? block : null;
    }

    // NTM's multiblock shapes name the block that holds the hit point (BlockPos.containing): a point on the top face
    // of a block (the elevator's platform on its base) is then put in the block above it. The block whose face it is.
    H owner(H hit) {
        int f = a.face(hit);
        P pos = a.pos(hit);
        V at = a.location(hit);
        if (!HitOwner.moves(f, a.vx(at), a.vy(at), a.vz(at), a.x(pos), a.y(pos), a.z(pos), a.inside(hit))) return hit;
        return a.hit(at, f, a.relative(pos, f ^ 1));
    }

    // the first block that stops it, the world's own or a moving build's
    H clip0(L level, V from, V to) {
        H hit = still(level, from, to);
        // the walk asks for blocks by their places in the world and does not meet a build's: asked for apart, up to there
        H moving = a.moving(level, from, a.miss(hit) ? to : a.location(hit));
        return moving == null ? hit : moving;
    }

    /**
     * A hit whose point lies nowhere near the block it names: a moving build's ({@link Access#moving}). A bullet stops
     * in it and no more: pierced, worn and holed are the blocks where they stand.
     */
    static boolean elsewhere(double px, double py, double pz, int x, int y, int z) {
        return Math.abs(px - x) > ELSEWHERE || Math.abs(py - y) > ELSEWHERE || Math.abs(pz - z) > ELSEWHERE;
    }
    private static final double ELSEWHERE = 64;
    private boolean elsewhere(H hit) {
        V at = a.location(hit);
        P pos = a.pos(hit);
        return elsewhere(a.vx(at), a.vy(at), a.vz(at), a.x(pos), a.y(pos), a.z(pos));
    }

    /** The blocks a bullet left behind on its way, and the one its walk looked at last (the walk's own cursor). */
    private static final class Passed<P> extends HashSet<P> {
        private static final long serialVersionUID = 1;
        transient P at;
    }

    H still(L level, V from, V to) {
        Passed<P> skip = new Passed<>();
        // to the end of the way, however many see-through blocks stand on it: each round leaves one more behind
        for (int i = 0;; i++) {
            H met = a.walk(level, from, to, skip);
            if (a.miss(met)) return met;
            H hit = owner(met);
            // a shape wider than its block (NTM's cargo elevator is one box for all its blocks) names others than the one
            // the walk stands at: when those were passed already, it is this one's turn, or the walk comes here for ever
            if (skip.at != null && skip.contains(a.pos(hit)) && skip.contains(a.pos(met)))
                hit = a.hit(a.location(met), a.face(met), a.immutable(skip.at));
            S state = a.state(level, a.pos(hit));
            a.step(level, i, hit, state);
            long[] vox = a.shape(level, a.pos(hit), state);
            long[] cells = vox == null ? a.cells(level, a.pos(hit), state) : null;
            if (cells != null) {
                // a block of a big model (NTM's cargo door): its cells as drawn, then its solid parts (an elevator's
                // platform) as NTM has them
                // whichever the bullet meets first: the elevator's platform lies over its base, in the same block
                H in = a.present(cells) ? a.model(cells, a.pos(hit), from, to, false, true, 0)
                        : march(cells, hit, a.subtract(to, from), 64);
                H solid = a.solid(level, a.pos(hit), state, from, to);
                a.modelStep(level, in, solid);
                if (solid != null && (in == null || a.distanceSqr(a.location(solid), from) < a.distanceSqr(a.location(in), from))) in = solid;
                if (in != null) return in;
            } else if (vox != null) {
                // a shell (its model closes the hitbox all round: a door, a trapdoor, a lantern) is decided where the
                // bullet comes in, as a mask block is: a shown pixel stops it there, a see-through one lets it through
                // the whole block (not onto its far inner face, seen through the window). Already inside it (came in
                // through a see-through pixel the last tick): flies on.
                H in = a.present(vox) ? a.model(vox, a.pos(hit), from, to, false, false, hiddenSides(level, a.pos(hit), state))
                        : !ShapeCells.shell(vox) ? march(vox, hit, a.subtract(to, from), 64)
                        : a.inside(hit) ? null : march(vox, hit, a.subtract(to, from), 1);
                if (in != null) return in;
            } else if (a.inside(hit) && a.mask(state) != null) {
                // already inside a see-through block (the last tick or frame ended there after it came in through a
                // clear pixel): its faces were passed, it flies on
            } else if (a.mask(state) != null && hiddenFace(level, hit, state)) {
                // came in through a face its neighbour hides (two copper grates or iron bars side by side are drawn as
                // one thick grate, with no face between them): no pixel there to meet
            } else if (solid(state, hit)) {
                return hit;
            }
            a.gap(level, state, hit, cells, vox);
            // the block it is put down to (owner) was passed already: the one the walk met is, or it would meet it for ever
            if (!skip.add(a.immutable(a.pos(hit)))) skip.add(a.immutable(a.pos(met)));
        }
    }

    // as clip(), and every block the bullet always flies through (bullet rules "through") that it crossed before it
    // stopped, entered from outside: one hit each (a path starting inside such a block does not count it again)
    H passed(L level, V from, V to, H r, Consumer<H> passed) {
        if (!a.anyThrough()) return r;
        V end = a.miss(r) ? to : a.location(r);
        P at = a.cursor();
        ThroughWalk.walk(a.vx(from), a.vy(from), a.vz(from), a.vx(end), a.vy(end), a.vz(end), at,
                a.throughVisit(level, from, end, passed));
        return r;
    }

    void throughAt(L level, V from, V end, Consumer<H> passed, P cursor, int x, int y, int z) {
        P pos = a.set(cursor, x, y, z);
        S state = a.state(level, pos);
        if (a.air(state) || !a.through(state)) return;
        H in = a.shapeClip(a.outline(level, pos, state), from, end, pos);
        if (in != null) passed.accept(in);
    }

    // a bullet that pierces the block it hit (bullet rules "pierce"): where it comes out of the block's shape, going
    // along `dir` (unit), as a hit on that far face from outside; null when its shape gives no way out
    H exit(L level, H in, V dir) {
        if (elsewhere(in)) return null;
        P pos = a.pos(in);
        // a machine's window, a wire: out a pixel further on, into the block (what is inside it is met on its own)
        if (a.glass(in)) return a.hit(a.addScaled(a.location(in), dir, a.glassPath()), a.face(in) ^ 1, pos);
        S state = a.state(level, pos);
        // a model's cells (a scaffold's post, a board): out where its pixels end along the way, not through the
        // whole hitbox
        long[] vox = a.shape(level, pos, state);
        long[] cells = vox != null ? (ShapeCells.shell(vox) ? null : vox) : a.cells(level, pos, state);
        if (vox != null && a.present(vox)) {
            H out = a.model(vox, pos, a.location(in), a.addScaled(a.location(in), dir, 2), true, false, 0);
            if (out != null) return out;
        }
        if (cells != null) return leave(cells, in, dir);
        Q shape = a.collision(level, pos, state);
        if (a.empty(shape)) shape = a.outline(level, pos, state);
        if (a.empty(shape)) shape = a.blockShape();
        V far = a.addScaled(a.location(in), dir, 2.0);
        H out = a.shapeClip(shape, far, a.location(in), pos);
        return out == null || a.inside(out) ? null : out;
    }

    // From where the bullet enters the block's hitbox, along its way, to the first set cell: the hit there, or null
    // when it leaves the block without meeting one (the walk: ShapeCells.march).
    H march(long[] bits, H hit, V way, int cells) {
        P pos = a.pos(hit);
        double wx = a.vx(way), wy = a.vy(way), wz = a.vz(way);
        double len = Math.sqrt(wx * wx + wy * wy + wz * wz);
        if (len < 1e-9) return hit;
        double dx = wx / len, dy = wy / len, dz = wz / len;
        double px = (a.vx(a.location(hit)) - a.x(pos)) * 16, py = (a.vy(a.location(hit)) - a.y(pos)) * 16,
                pz = (a.vz(a.location(hit)) - a.z(pos)) * 16;
        double[] t = new double[1];
        int face = ShapeCells.march(bits, px, py, pz, dx, dy, dz, cells, t);
        if (face < 0) return null;
        V at = a.makePoint(a.x(pos) + (px + dx * t[0]) / 16, a.y(pos) + (py + dy * t[0]) / 16,
                a.z(pos) + (pz + dz * t[0]) / 16);
        return a.hit(at, face == ShapeCells.KEPT ? a.face(hit) : face, pos);
    }

    // From where the bullet meets a set cell, along `dir` (unit), to the first empty cell or the block's side: the
    // hit there on that far face, as exit() gives it (the walk: ShapeCells.leave)
    H leave(long[] bits, H in, V dir) {
        P pos = a.pos(in);
        // a little into the cell it met: on its boundary the floor may name the empty one before it
        double px = (a.vx(a.location(in)) - a.x(pos)) * 16 + a.vx(dir) * 1e-3,
                py = (a.vy(a.location(in)) - a.y(pos)) * 16 + a.vy(dir) * 1e-3,
                pz = (a.vz(a.location(in)) - a.z(pos)) * 16 + a.vz(dir) * 1e-3;
        double[] t = new double[1];
        int face = ShapeCells.leave(bits, px, py, pz, a.vx(dir), a.vy(dir), a.vz(dir), t);
        V at = a.makePoint(a.x(pos) + (px + a.vx(dir) * t[0]) / 16, a.y(pos) + (py + a.vy(dir) * t[0]) / 16,
                a.z(pos) + (pz + a.vz(dir) * t[0]) / 16);
        return a.hit(at, face == ShapeCells.KEPT ? a.face(in) ^ 1 : face, pos);
    }

    // the block's sides its neighbours hide (bit Direction.ordinal): the game does not draw its faces there
    int hiddenSides(L level, P pos, S state) {
        int out = 0;
        for (Object face : a.faces()) {
            int d = a.ordinal(face);
            if (!a.shown(state, a.state(level, a.relative(pos, d)), d)) out |= 1 << d;
        }
        return out;
    }

    // the hit lies on the block's own face toward a neighbour that hides that face (it is not drawn)
    boolean hiddenFace(L level, H hit, S state) {
        int face = a.face(hit);
        P pos = a.pos(hit);
        V at = a.location(hit);
        if (!MaskPixels.onFace(face, a.vx(at) - a.x(pos), a.vy(at) - a.y(pos), a.vz(at) - a.z(pos))) return false;
        return !a.shown(state, a.state(level, a.relative(pos, face)), face);
    }

    // true unless the block has a mask and the hit lands on one of its clear pixels (MaskPixels)
    boolean solid(S state, H hit) {
        long[][] m = a.mask(state);
        if (m == null) return true;
        int face = a.face(hit);
        long[] bits = MaskPixels.side(m, face);
        if (bits == null) return true;
        V at = a.location(hit);
        P pos = a.pos(hit);
        return MaskPixels.shown(bits, face, a.vx(at) - a.x(pos), a.vy(at) - a.y(pos), a.vz(at) - a.z(pos), a.fullCube(state));
    }
}
