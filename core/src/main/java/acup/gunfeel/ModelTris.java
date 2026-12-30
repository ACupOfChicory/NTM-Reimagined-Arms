package acup.gunfeel;

import java.util.*;
import org.joml.Vector3fc;

final class ModelTris {
    interface Bounds<Q> extends java.util.function.Function<Object,Box> {
        Iterable<Q> quads(Object state);
        Vector3fc position(Q quad, int corner);
        default Box apply(Object state) { return boundsOf(state,this); }
    }
    interface Sink<TR> {
        TR tri(double[] p, float[] uv, MeshTex tex, boolean cull, boolean moving, Object block);
    }
    interface BoxAccess {
        double minX(Object box);
        double minY(Object box);
        double minZ(Object box);
        double maxX(Object box);
        double maxY(Object box);
        double maxZ(Object box);
    }
    interface Source<P,Q,R,D,TR extends MeshTri> extends Sink<TR>, BoxAccess {
        Object cursor();
        void set(Object cursor, int x, int y, int z);
        int minBuildY(Object context);
        int maxBuildY(Object context);
        R random();
        long section(int x, int y, int z);
        java.util.function.Function<Long,Boolean> reaching(Object context);
        Object state(Object context, Object cursor);
        boolean model(Object state);
        Box reach(Object state);
        boolean collisionEmpty(Object context, Object state, Object cursor);
        Object immutable(Object cursor);
        void collect(Object state, Object block, R random, List<P> parts);
        D direction(int side);
        boolean shouldRenderFace(Object context, Object state, Object block, D direction);
        Iterable<Q> faces(P part, D direction);
        Vector3fc position(Q quad, int corner);
        float u(Q quad, int corner);
        float v(Q quad, int corner);
        MeshTex tex(Q quad);
        MeshPixels.Window window(Q quad, float[] uv);
        // as above, of a face of this block: a pane painted on a block that is no glass itself
        default MeshPixels.Window window(Object state, Q quad, float[] uv) { return window(quad, uv); }
        TR windowTri(TR tri, MeshPixels.Window window);
    }
    interface World<P,Q,R,D,TR extends MeshTri> extends Source<P,Q,R,D,TR> {
        int minY();
        int maxY();
        boolean sectionReaches(long key);
        Object state(Object cursor);
        boolean collisionEmpty(Object state,Object cursor);
        boolean shouldRenderFace(Object state,Object block,D direction);
        default int minBuildY(Object context) { return minY(); }
        default int maxBuildY(Object context) { return maxY(); }
        default Object state(Object context,Object cursor) { return state(cursor); }
        default boolean collisionEmpty(Object context,Object state,Object cursor) { return collisionEmpty(state,cursor); }
        default boolean shouldRenderFace(Object context,Object state,Object block,D direction) { return shouldRenderFace(state,block,direction); }
        default java.util.function.Function<Long,Boolean> reaching(Object context) { return new Reaching(this); }
    }
    static final class Box {
        final double minX,minY,minZ,maxX,maxY,maxZ;
        Box(double x0,double y0,double z0,double x1,double y1,double z1) {
            minX=Math.min(x0,x1);minY=Math.min(y0,y1);minZ=Math.min(z0,z1);
            maxX=Math.max(x0,x1);maxY=Math.max(y0,y1);maxZ=Math.max(z0,z1);
        }
        Box move(double x,double y,double z) {
            return new Box(minX+x,minY+y,minZ+z,maxX+x,maxY+y,maxZ+z);
        }
        boolean intersects(Object b,BoxAccess access) {
            return intersects(access.minX(b),access.minY(b),access.minZ(b),access.maxX(b),access.maxY(b),access.maxZ(b));
        }
        private boolean intersects(double x0,double y0,double z0,double x1,double y1,double z1) {
            return minX < x1 && maxX > x0 && minY < y1 && maxY > y0 && minZ < z1 && maxZ > z0;
        }
    }
    static int floor(double value) { return (int)Math.floor(value); }
    static int ceil(double value) { return (int)Math.ceil(value); }
    static boolean meets(MeshTri t, Object box, BoxAccess access) {
        double[] p=t.p();
        double x0 = Math.min(p[0], Math.min(p[3], p[6])), x1 = Math.max(p[0], Math.max(p[3], p[6]));
        double y0 = Math.min(p[1], Math.min(p[4], p[7])), y1 = Math.max(p[1], Math.max(p[4], p[7]));
        double z0 = Math.min(p[2], Math.min(p[5], p[8])), z1 = Math.max(p[2], Math.max(p[5], p[8]));
        return x1 >= access.minX(box) && x0 <= access.maxX(box) && y1 >= access.minY(box) && y0 <= access.maxY(box) && z1 >= access.minZ(box) && z0 <= access.maxZ(box);
    }
    private static final Map<Object, Box> REACH_OF = new java.util.IdentityHashMap<>();
    static final Box INSIDE = new Box(0, 0, 0, 0, 0, 0);
    private static final int MODEL_REACH = 8;
    private static final class Reaching implements java.util.function.Function<Long,Boolean> {
        private final World<?,?,?,?,?> world;
        Reaching(World<?,?,?,?,?> world) { this.world=world; }
        public Boolean apply(Long key) { return world.sectionReaches(key); }
    }

    // the model's bounds in its block's space; INSIDE when it stays in the block
    static <Q> Box reachOf(Object state, Bounds<Q> bounds) {
        return REACH_OF.computeIfAbsent(state,bounds);
    }
    private static <Q> Box boundsOf(Object st, Bounds<Q> bounds) {
        double x0 = 0, y0 = 0, z0 = 0, x1 = 1, y1 = 1, z1 = 1;
        for (Q q : bounds.quads(st)) for (int i = 0; i < 4; i++) {
            var v = bounds.position(q, i);
            x0 = Math.min(x0, v.x()); y0 = Math.min(y0, v.y()); z0 = Math.min(z0, v.z());
            x1 = Math.max(x1, v.x()); y1 = Math.max(y1, v.y()); z1 = Math.max(z1, v.z());
        }
        boolean out = x0 < -1e-3 || y0 < -1e-3 || z0 < -1e-3 || x1 > 1 + 1e-3 || y1 > 1 + 1e-3 || z1 > 1 + 1e-3;
        return out ? new Box(x0, y0, z0, x1, y1, z1) : INSIDE;
    }


    // The block model triangles in the box: the models of the blocks in it (faces a neighbour hides left out, as the
    // game draws them), and those of blocks around whose model reaches out of their block into the box. reaches[0] is
    // set when one of the latter meets `cell`. The triangles of models that stay in their block go into `plain` too.
    static <P,Q,R,D,TR extends MeshTri> List<TR> models(World<P,Q,R,D,TR> world, Object box, Object cell, boolean[] reaches, java.util.Set<TR> plain) {
        return models(world,null,box,cell,reaches,plain);
    }
    static <P,Q,R,D,TR extends MeshTri> List<TR> models(Source<P,Q,R,D,TR> world, Object context, Object box, Object cell, boolean[] reaches, java.util.Set<TR> plain) {
        List<TR> out = new ArrayList<>();
        Object at = world.cursor();
        int bx0 = floor(world.minX(box)), bx1 = ceil(world.maxX(box)) - 1, by0 = floor(world.minY(box)), by1 = ceil(world.maxY(box)) - 1;
        int bz0 = floor(world.minZ(box)), bz1 = ceil(world.maxZ(box)) - 1;
        int x0 = bx0 - MODEL_REACH, x1 = bx1 + MODEL_REACH;
        int y0 = Math.max(world.minBuildY(context), by0 - MODEL_REACH), y1 = Math.min(world.maxBuildY(context), by1 + MODEL_REACH);
        int z0 = bz0 - MODEL_REACH, z1 = bz1 + MODEL_REACH;
        List<P> parts = new ArrayList<>();
        List<TR> made = new ArrayList<>();
        R random = world.random();
        // sections (16 cubed) with no model reaching out of its block are passed by for the blocks round the box
        Map<Long, Boolean> reaching = new HashMap<>();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            boolean near = x >= bx0 && x <= bx1 && y >= by0 && y <= by1 && z >= bz0 && z <= bz1;
            if (!near && !reaching.computeIfAbsent(world.section(x >> 4, y >> 4, z >> 4), world.reaching(context))) continue;
            world.set(at, x, y, z);
            var st = world.state(context,at);
            if (!world.model(st)) continue;
            Box r = world.reach(st);
            if (r == INSIDE && !near) continue;
            if (r != INSIDE && !r.move(x, y, z).intersects(box,world)) continue;
            // only what a bullet can hit (it goes by collision): no holes on grass, flowers, crops, torches
            if (r == INSIDE && world.collisionEmpty(context,st,at)) continue;
            Object block = world.immutable(at);
            parts.clear();
            world.collect(st, block, random, parts);
            for (P part : parts) {
                for (int side = 0; side <= 6; side++) {
                    D dir = side < 6 ? world.direction(side) : null;
                    if (dir != null && !world.shouldRenderFace(context,st,block,dir)) continue;
                    for (Q q : world.faces(part, dir)) {
                        double[] p = new double[12];
                        float[] uv = new float[8];
                        for (int i = 0; i < 4; i++) {
                            p[i * 3] = x + world.position(q, i).x();
                            p[i * 3 + 1] = y + world.position(q, i).y();
                            p[i * 3 + 2] = z + world.position(q, i).z();
                            uv[i * 2] = world.u(q, i);
                            uv[i * 2 + 1] = world.v(q, i);
                        }
                        made.clear();
                        quad(made, p, uv, world.tex(q), true, false, block, world);
                        for (int k = 0, n = made.size(); k < n; k++) {
                            TR t = made.get(k);
                            MeshPixels.Window win = world.window(st, q, t.uv());
                            if (win != null) made.add(world.windowTri(t, win));
                        }
                        for (TR t : made) {
                            if (r != INSIDE && !reaches[0] && meets(t, cell,world)) reaches[0] = true;
                            if (!meets(t, box,world)) continue;
                            out.add(t);
                            if (r == INSIDE) plain.add(t);
                        }
                    }
                }
            }
        }
        return out;
    }


    static <TR> void quad(List<TR> out, double[] p, float[] uv, MeshTex tex, boolean cull, boolean moving, Object block, Sink<TR> sink) {
        out.add(sink.tri(new double[] {p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8]}, new float[] {uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]}, tex, cull, moving, block));
        out.add(sink.tri(new double[] {p[0], p[1], p[2], p[6], p[7], p[8], p[9], p[10], p[11]}, new float[] {uv[0], uv[1], uv[4], uv[5], uv[6], uv[7]}, tex, cull, moving, block));
    }


}

