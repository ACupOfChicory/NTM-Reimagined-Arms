package acup.gunfeel;

import java.util.*;
import acup.gunfeel.ShapeFill.Quad;

// Frozen arithmetic and traversal from 18dedc9, with only game types replaced by contract inputs.
final class MeshShapesReference {
    // Keep log arguments evaluated at their original sites without a logging dependency in test fixtures.
    static final Log LOG=new Log();
    static final class Log {
        void debug(String text,Object... values){}
        void info(String text,Object... values){}
        void warn(String text,Object... values){}
    }
static final class Fill {
    private Fill() {}
    interface Pixels {
        boolean opaque(Object sprite, float u, float v);
        ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, Object sprite, boolean glass);
    }
    static long[] cells(List<Quad> quads, List<double[]> boxes, Pixels pixels) {
        long[] bits = new long[65];
        if (shell(boxes, quads)) bits[64] = 1L;
        // the planes faces lie in: a face with a twin facing the other way in its plane is one side of a
        // double-sided plane (a chain's, a ladder's), which is not pushed behind (it would come out two cells thick)
        java.util.Set<String> planes = new java.util.HashSet<>();
        for (Quad q : quads) {
            String k = planeKey(q.p(), false);
            if (k != null) planes.add(k);
        }
        List<ModelSurfaceBase.Face> faces = new ArrayList<>();
        for (Quad q : quads) {
            String twin = planeKey(q.p(), true);
            boolean behind = twin == null || !planes.contains(twin);
            for (int t = 0; t < 2; t++) {
                int a = 0, b = t == 0 ? 1 : 2, c = t == 0 ? 2 : 3;
                float[] u = {q.u()[a], q.u()[b], q.u()[c]};
                float[] v = {q.v()[a], q.v()[b], q.v()[c]};
                Object sprite = q.sprite();
                double[] p = {q.p()[a*3+0], q.p()[a*3+1], q.p()[a*3+2], q.p()[b*3+0], q.p()[b*3+1], q.p()[b*3+2], q.p()[c*3+0], q.p()[c*3+1], q.p()[c*3+2]};
                faces.add(pixels.surface(p, u, v, sprite, false));
                fill(bits, p, behind,
                        (wa, wb, wc) -> pixels.opaque(sprite, (float) (wa * u[0] + wb * u[1] + wc * u[2]), (float) (wa * v[0] + wb * v[1] + wc * v[2])));
            }
        }
        return ShapeCells.shell(bits) ? bits : ModelSurfaceBase.attach(bits, faces);
    }

    interface PixelShown {
        boolean at(double wa, double wb, double wc);
    }

    // The cells a triangle (p = a, b, c as x, y, z) covers with shown pixels. A face or an edge lying on a cell
    // border (a pole's side at 2/16, the edge of a diagonal brace there) goes into the cell of the part it bounds,
    // not the empty one beside it: each point is taken a hair towards the triangle's middle, and (behind) a hair
    // behind the face (its normal points out).
    static void fill(long[] bits, double[] p, boolean behind, PixelShown shown) {
        double ux = p[3] - p[0], uy = p[4] - p[1], uz = p[5] - p[2];
        double vx = p[6] - p[0], vy = p[7] - p[1], vz = p[8] - p[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        double back = behind && nl > 1e-9 ? 1e-3 / nl : 0;
        nx *= back; ny *= back; nz *= back;
        double mx = grid((p[0] + p[3] + p[6]) / 3), my = grid((p[1] + p[4] + p[7]) / 3), mz = grid((p[2] + p[5] + p[8]) / 3);
        double edge = Math.max(Math.sqrt(ux * ux + uy * uy + uz * uz), Math.max(Math.sqrt(vx * vx + vy * vy + vz * vz),
                Math.sqrt((p[6] - p[3]) * (p[6] - p[3]) + (p[7] - p[4]) * (p[7] - p[4]) + (p[8] - p[5]) * (p[8] - p[5]))));
        int n = Math.max(2, (int) Math.ceil(edge * 64));
        final double in = 2e-3;
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n - i; j++) {
                double wa = (double) i / n, wb = (double) j / n, wc = 1 - wa - wb;
                if (!shown.at(wa, wb, wc)) continue;
                double x = grid(wa * p[0] + wb * p[3] + wc * p[6]), y = grid(wa * p[1] + wb * p[4] + wc * p[7]),
                        z = grid(wa * p[2] + wb * p[5] + wc * p[8]);
                x += (mx - x) * in - nx;
                y += (my - y) * in - ny;
                z += (mz - z) * in - nz;
                int cx = (int) Math.floor(x * 16), cy = (int) Math.floor(y * 16), cz = (int) Math.floor(z * 16);
                if (x >= 1.0 && x < 1.0 + 3e-3) cx = 15;
                if (y >= 1.0 && y < 1.0 + 3e-3) cy = 15;
                if (z >= 1.0 && z < 1.0 + 3e-3) cz = 15;
                if (x < 0 && x > -3e-3) cx = 0;
                if (y < 0 && y > -3e-3) cy = 0;
                if (z < 0 && z > -3e-3) cz = 0;
                if (cx < 0 || cx > 15 || cy < 0 || cy > 15 || cz < 0 || cz > 15) continue;
                int k = cx + 16 * (cy + 16 * cz);
                bits[k >> 6] |= 1L << (k & 63);
            }
        }
    }

    // a coordinate a rounding error off a cell border (a plane at 0.5 summed from its corners) put on it
    static double grid(double c) {
        double g = Math.rint(c * 16) / 16;
        return Math.abs(c - g) < 1e-6 ? g : c;
    }

    // the face's plane as text (its normal and distance, rounded), or the plane of a face turned the other way in it
    static String planeKey(float[] q, boolean flipped) {
        double ux = q[3] - q[0], uy = q[4] - q[1], uz = q[5] - q[2], vx = q[6] - q[0], vy = q[7] - q[1], vz = q[8] - q[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-9) return null;
        double f = flipped ? -1 : 1;
        nx *= f / nl; ny *= f / nl; nz *= f / nl;
        double d = nx * q[0] + ny * q[1] + nz * q[2];
        return Math.round(nx * 500) + " " + Math.round(ny * 500) + " " + Math.round(nz * 500) + " " + Math.round(d * 2000);
    }

    // The model's faces (shown pixels or not) cover every face of the block's hitbox: a closed box such as a door,
    // a trapdoor, a lantern or copper grate, entered only through its outer faces. Not: iron bars, a ladder, chains,
    // scaffold poles, whose model lies inside the hitbox.
    static boolean shell(List<double[]> boxes, List<Quad> quads) {
        if (boxes.isEmpty()) return false;
        int points = 0, covered = 0;
        for (var b : boxes) {
            double[] lo = {b[0], b[1], b[2]}, hi = {b[3], b[4], b[5]};
            for (int ax = 0; ax < 3; ax++) {
                int a1 = (ax + 1) % 3, a2 = (ax + 2) % 3;
                for (double plane : new double[] {lo[ax], hi[ax]}) {
                    int facePoints = 0, faceCovered = 0;
                    for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
                        double[] p = new double[3];
                        p[ax] = plane;
                        p[a1] = lo[a1] + (hi[a1] - lo[a1]) * (i + 0.5) / 4;
                        p[a2] = lo[a2] + (hi[a2] - lo[a2]) * (j + 0.5) / 4;
                        // a face shared with another of the boxes is inside the hitbox
                        if (inOther(boxes, b, p, ax)) continue;
                        facePoints++;
                        if (onAnyQuad(quads, p, ax)) faceCovered++;
                    }
                    // a bare face on the block's edge is a seam to the other half
                    // (door halves have no face where they meet)
                    boolean edge = Math.abs(plane) < 1e-4 || Math.abs(plane - 1) < 1e-4;
                    if (edge && faceCovered == 0) continue;
                    points += facePoints;
                    covered += faceCovered;
                }
            }
        }
        return points > 0 && covered >= points * 0.95;
    }

    private static boolean inOther(List<double[]> boxes, double[] self, double[] p, int ax) {
        for (var o : boxes) {
            if (o == self) continue;
            double[] lo = {o[0], o[1], o[2]}, hi = {o[3], o[4], o[5]};
            boolean in = true;
            for (int i = 0; i < 3; i++) in &= p[i] >= lo[i] - 1e-4 && p[i] <= hi[i] + 1e-4;
            if (in) return true;
        }
        return false;
    }

    // an axis-aligned quad of the model lies in that plane over the point
    private static boolean onAnyQuad(List<Quad> quads, double[] p, int ax) {
        for (Quad q : quads) {
            double[] mn = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, mx = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            for (int k = 0; k < 4; k++) {
                double[] c = {q.p()[k*3], q.p()[k*3+1], q.p()[k*3+2]};
                for (int i = 0; i < 3; i++) {
                    mn[i] = Math.min(mn[i], c[i]);
                    mx[i] = Math.max(mx[i], c[i]);
                }
            }
            if (mx[ax] - mn[ax] > 1e-4 || Math.abs(mn[ax] - p[ax]) > 1e-3) continue;
            boolean in = true;
            for (int i = 0; i < 3; i++) if (i != ax) in &= p[i] >= mn[i] - 1e-4 && p[i] <= mx[i] + 1e-4;
            if (in) return true;
        }
        return false;
    }

}

static final class Sampler {
    private Sampler() {}
    // The same grid and samples, with even one large triangle interruptible between pieces.
    static class Sample {
        final double[] p;
        final ShapeSampler.Shown shown;
        final float[] uv;
        final ShapeSampler.Cells bits;
        final int n,ox,oy,oz;
        int tx,ty,tz;
        int i,j,lx,ly,lz;
        boolean lastOk;
        long[] lastIn;
        Sample(double[] p,ShapeSampler.Shown shown,float[] uv,ShapeSampler.Cells bits) {
            this(p,shown,uv,bits,0,0,0);
        }
        // the points are worked out from the machine's core, not from the world's zero: a point on a cell's border
        // rounds the same way wherever the machine stands (world numbers past 16 lose bits and flip such cells)
        Sample(double[] p,ShapeSampler.Shown shown,float[] uv,ShapeSampler.Cells bits,int ox,int oy,int oz) {
            this.ox=ox;this.oy=oy;this.oz=oz;
            this.p=p.clone();
            for(int k=0;k<3;k++){this.p[k*3]-=ox;this.p[k*3+1]-=oy;this.p[k*3+2]-=oz;}
            this.shown=shown;this.uv=uv;this.bits=bits;
            p=this.p;
            double edge=0;
            for(int k=0;k<3;k++) {
                int next=(k+1)%3;
                edge=Math.max(edge,Math.sqrt(sq(p[k*3]-p[next*3])+sq(p[k*3+1]-p[next*3+1])+sq(p[k*3+2]-p[next*3+2])));
            }
            n=Math.max(2,(int)Math.ceil(edge*64));
        }
        boolean step(long deadline) {
            int checked=0;
            while(i<=n) {
                if((checked++&127)==0 && GunClock.nanos()>=deadline)return false;
                j+=point()+1;
                if(j>n-i){i++;j=0;}
            }
            return true;
        }
        // looks at point (i, j); returns how many points after it along the row are sure to change nothing (they fall
        // in the same empty block, or in the same cell once it is filled), to be stepped over
        private int point() {
                double wa = (double) i / n, wb = (double) j / n, wc = 1 - wa - wb;
                double x = wa * p[0] + wb * p[3] + wc * p[6];
                double y = wa * p[1] + wb * p[4] + wc * p[7];
                double z = wa * p[2] + wb * p[5] + wc * p[8];
                float u = (float) (wa * uv[0] + wb * uv[2] + wc * uv[4]);
                float v = (float) (wa * uv[1] + wb * uv[3] + wc * uv[5]);
                long[] in = null;
                double bx = 0, by = 0, bz = 0;
                int fx = (int) Math.floor(x), fy = (int) Math.floor(y), fz = (int) Math.floor(z);
                // away from a block's border every nudge meets the same block: one look, the last one's if it is that
                if (fx == (int) Math.floor(x - 1e-4) && fy == (int) Math.floor(y - 1e-4) && fz == (int) Math.floor(z - 1e-4)) {
                    if (!(lastOk && fx == lx && fy == ly && fz == lz)) {
                        lastIn = bits.at(tx=fx + ox, ty=fy + oy, tz=fz + oz);
                        lx = fx; ly = fy; lz = fz; lastOk = true;
                    } else {tx=fx + ox;ty=fy + oy;tz=fz + oz;}
                    in = lastIn;
                    bx = x; by = y; bz = z;
                    if (in == null) return ahead(x, y, z, fx + 1e-4, fy + 1e-4, fz + 1e-4, fx + 1, fy + 1, fz + 1);
                } else for (int nudge = 0; nudge < 8 && in == null; nudge++) {
                    bx = x - ((nudge & 1) != 0 ? 1e-4 : 0);
                    by = y - ((nudge & 2) != 0 ? 1e-4 : 0);
                    bz = z - ((nudge & 4) != 0 ? 1e-4 : 0);
                    in = bits.at(tx=(int) Math.floor(bx) + ox, ty=(int) Math.floor(by) + oy, tz=(int) Math.floor(bz) + oz);
                }
                if (in == null) return 0;
                int ax = tx - ox, ay = ty - oy, az = tz - oz;
                int cx = Math.clamp((int) Math.floor((bx - ax) * 16), 0, 15);
                int cy = Math.clamp((int) Math.floor((by - ay) * 16), 0, 15);
                int cz = Math.clamp((int) Math.floor((bz - az) * 16), 0, 15);
                int k = cx + 16 * (cy + 16 * cz);
                // a cell already filled needs no look at the texture
                boolean filled = (in[k >> 6] & 1L << (k & 63)) != 0;
                if (!filled) {
                    if (!shown.at(u, v)) return 0;
                    in[k >> 6] |= 1L << (k & 63);
                }
                if (bx != x || by != y || bz != z) return 0;
                return ahead(x, y, z, Math.max(ax + 1e-4, ax + cx / 16.0), Math.max(ay + 1e-4, ay + cy / 16.0), Math.max(az + 1e-4, az + cz / 16.0),
                        ax + (cx + 1) / 16.0, ay + (cy + 1) / 16.0, az + (cz + 1) / 16.0);
        }
        // the points after (x, y, z) along the row (j up) that stay inside the box lo..hi, less one to be safe. The box is
        // shrunk by a hair and a point at its edge steps over nothing: a point's numbers come out an ulp either side of
        // a border the row runs along (a face in the plane y = 0.5)
        private int ahead(double x, double y, double z, double lx, double ly, double lz, double hx, double hy, double hz) {
            final double e = 1e-9;
            lx += e; ly += e; lz += e; hx -= e; hy -= e; hz -= e;
            if (x < lx || y < ly || z < lz || x >= hx || y >= hy || z >= hz) return 0;
            double t = Math.min(steps(x, p[3] - p[6], lx, hx), Math.min(steps(y, p[4] - p[7], ly, hy), steps(z, p[5] - p[8], lz, hz)));
            return t >= Integer.MAX_VALUE ? n : Math.max(0, (int) Math.floor(t) - 1);
        }
        private double steps(double at, double span, double lo, double hi) {
            double d = span / n;
            if (d > 0) return (hi - at) / d;
            if (d < 0) return (at - lo) / -d;
            return Double.MAX_VALUE;
        }
    }

    private static double sq(double d) {
        return d * d;
    }

}

static final class Masks {
    private Masks() {}
    static void clear() { MASKS.clear(); SPRITES.clear(); }
    // glass: the face of a machine's window, its clear pixels shown (MachineGlass)
    static ModelSurfaceBase.Face surface(double[] p, float[] u, float[] v, FaceMasks.Sprite sprite, boolean glass) {
        var contents = sprite;
        int w = contents.width(), h = contents.height();
        String texture = contents.texture();
        boolean areas = glass && !MachineGlass.areas(texture).isEmpty();
        // the sprite's mask is the same for each of its faces: read once a machine
        var key = new SpriteKey(sprite.key(), glass);
        long[] alpha = SPRITES.get(key);
        if (alpha == null) {
            alpha = new long[(w * h + 63) / 64];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                // a window shows its clear pixels, but those in an area listed as empty
                if (contents.isTransparent(x, y) == glass && !(areas && MachineGlass.emptyAt(texture, x, y))) {
                    int k = x + w * y;
                    alpha[k >> 6] |= 1L << (k & 63);
                }
            }
            if (solid(alpha, w * h)) alpha = SOLID;
            SPRITES.put(key, alpha);
        }
        if (alpha == SOLID) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1}, glass);
        double[] uv = new double[6];
        for (int i = 0; i < 3; i++) {
            uv[2 * i] = (u[i] - sprite.u0()) / (sprite.u1() - sprite.u0()) * w;
            uv[2 * i + 1] = (v[i] - sprite.v0()) / (sprite.v1() - sprite.v0()) * h;
        }
        return new ModelSurfaceBase.Face(p, uv, w, h, alpha, glass);
    }

    // Rendered geometry: transparency in the texture's own grid, without client objects.
    static ModelSurfaceBase.Face surface(double[] p, float[] texUv, MeshTex tex, boolean glass) {
        if (!tex.seeThrough()) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1});
        double[] grid = tex.grid();
        double minU = Math.min(texUv[0], Math.min(texUv[2], texUv[4]));
        double maxU = Math.max(texUv[0], Math.max(texUv[2], texUv[4]));
        double minV = Math.min(texUv[1], Math.min(texUv[3], texUv[5]));
        double maxV = Math.max(texUv[1], Math.max(texUv[3], texUv[5]));
        double du = grid == null ? Math.max(1e-8, (maxU - minU) / 64) : grid[1];
        double dv = grid == null ? Math.max(1e-8, (maxV - minV) / 64) : grid[3];
        double u0 = grid == null ? minU : grid[0] + Math.floor((minU - grid[0]) / du) * du;
        double v0 = grid == null ? minV : grid[2] + Math.floor((minV - grid[2]) / dv) * dv;
        int w = Math.max(1, (int) Math.ceil((maxU - u0) / du));
        int h = Math.max(1, (int) Math.ceil((maxV - v0) / dv));
        // the two triangles of a quad, and the same part posed again, read the same pixels: read once
        var key = new MaskKey(tex, u0, v0, du, dv, w, h);
        long[] alpha = MASKS.get(key);
        if (alpha == null) {
            alpha = new long[(w * h + 63) / 64];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                if (tex.opaque((float) (u0 + (x + .5) * du), (float) (v0 + (y + .5) * dv))) {
                    int k = x + w * y;
                    alpha[k >> 6] |= 1L << (k & 63);
                }
            }
            if (solid(alpha, w * h)) alpha = SOLID;
            MASKS.put(key, alpha);
        }
        if (alpha == SOLID) return new ModelSurfaceBase.Face(p, new double[6], 1, 1, new long[] {1}, glass);
        double[] uv = new double[6];
        for (int i = 0; i < 3; i++) {
            uv[2 * i] = (texUv[2 * i] - u0) / du;
            uv[2 * i + 1] = (texUv[2 * i + 1] - v0) / dv;
        }
        return new ModelSurfaceBase.Face(p, uv, w, h, alpha, glass);
    }

    private record MaskKey(MeshTex tex, double u0, double v0, double du, double dv, int w, int h) {
    }

    private record SpriteKey(Object sprite, boolean glass) {
    }

    private static final long[] SOLID = {};
    private static final Map<SpriteKey, long[]> SPRITES = new java.util.concurrent.ConcurrentHashMap<>();
    // the masks read lately (emptied after each machine taken)
    private static final Map<MaskKey, long[]> MASKS = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean solid(long[] alpha, int pixels) {
        for (int i = 0; i < pixels; i++) if ((alpha[i >> 6] >>> (i & 63) & 1L) == 0) return false;
        return true;
    }

}

static final class Cells {
    record Pos(int x,int y,int z) {}
    record BlockQuads(Pos pos,List<ShapeFill.Quad> quads) {}
    interface Bits extends ShapeSampler.Cells { boolean contains(int x,int y,int z); }
    interface Access extends ShapeFill.Pixels {
        boolean glass(MeshTex tex);
        boolean window(Object sprite,float[] uv);
        int[] turn(int x,int z);
        boolean overlaps(ModelSurfaceBase.Face face,int x,int y,int z);
        ModelSurfaceBase.Face local(ModelSurfaceBase.Face face,int x,int y,int z);
        String key(int x,int y,int z);
    }
    // Packed positions only where every coordinate fits; elsewhere equality retains all three ints.
    static Object key(int x,int y,int z){return new Pos(x,y,z);}
    // window: the sprite of a block model's face whose clear pixels may be a window (looked into on the worker)
    private record Triangle(double[] p,float[] uv,ShapeSampler.Shown shown,java.util.function.Supplier<ModelSurfaceBase.Face> face,Object window) {
        Triangle(double[] p,float[] uv,ShapeSampler.Shown shown,java.util.function.Supplier<ModelSurfaceBase.Face> face){this(p,uv,shown,face,null);}
    }
    final List<Triangle> triangles=new ArrayList<>();
    final Pos core;
    final List<Pos> blocks;
    final boolean rendered;
    final Bits bits;
    final Access access;
    final List<? extends MeshTri> drawn;
    final List<BlockQuads> blockQuads;
    final Map<String,long[]> out;
    Cells(Pos core,List<Pos> blocks,boolean rendered,Bits bits,Access access,List<? extends MeshTri> drawn,List<BlockQuads> blockQuads,Map<String,long[]> out) {
        this.core=core;this.blocks=blocks;this.rendered=rendered;this.bits=bits;this.access=access;this.drawn=drawn;this.blockQuads=blockQuads;this.out=out;
    }
    // Plain classes, not lambdas, for what a frame's piece makes: a lambda's first call links it there (over a
    // millisecond in a client that has taken no machine yet).
    // a triangle the renderer drew: a window (MachineGlass) is a face of its own and fills no cells
    private record TriShown(MeshTri tri,Access access) implements ShapeSampler.Shown {
        public boolean at(float u,float v){return !access.glass(tri.tex()) && tri.tex().opaque(u,v);}
    }
    private record TriFace(MeshTri tri,Access access) implements java.util.function.Supplier<ModelSurfaceBase.Face> {
        public ModelSurfaceBase.Face get(){return Masks.surface(tri.p(),tri.uv(),tri.tex(),access.glass(tri.tex()));}
    }
    private record SpriteShown(Object sprite,Access access) implements ShapeSampler.Shown {
        public boolean at(float u,float v){return access.opaque(sprite,u,v);}
    }
    private record QuadFace(double[] p,float[] uv,Object sprite,Access access) implements java.util.function.Supplier<ModelSurfaceBase.Face> {
        public ModelSurfaceBase.Face get(){return access.surface(p,new float[]{uv[0],uv[2],uv[4]},new float[]{uv[1],uv[3],uv[5]},sprite,false);}
    }
        // the triangles of one face of a block's model
        private void quad(Pos pos,ShapeFill.Quad quad) {
            for(int k=0;k<2;k++) {
                int[] corners=k==0?new int[]{0,1,2}:new int[]{0,2,3};
                double[] p=new double[9];float[] uv=new float[6];
                for(int i=0;i<3;i++) {
                    p[i*3]=pos.x()+(double)quad.p()[corners[i]*3];p[i*3+1]=pos.y()+(double)quad.p()[corners[i]*3+1];p[i*3+2]=pos.z()+(double)quad.p()[corners[i]*3+2];
                    uv[i*2]=quad.u()[corners[i]];uv[i*2+1]=quad.v()[corners[i]];
                }
                var sprite=quad.sprite();
                triangles.add(new Triangle(p,uv,new SpriteShown(sprite,access),new QuadFace(p,uv,sprite,access),sprite));
            }
        }
        // on the worker: the cells the triangles cover, the faces, each block turned to face north
        void cells() {
            // what the renderer drew comes first, then the blocks' models. A window (MachineGlass) is a face of its own
            // and fills no cells: the cells are what the casing holds
            for(var tri:drawn)triangles.add(new Triangle(tri.p(),tri.uv(),new TriShown(tri,access),new TriFace(tri,access)));
            for(var b:blockQuads)for(var q:b.quads())quad(b.pos(),q);
            List<ModelSurfaceBase.Face> surfaces=new ArrayList<>();
            long tf=0,ts=0,c0=System.nanoTime();
            for(var tri:triangles) {
                long a=System.nanoTime();
                surfaces.add(tri.face().get());
                long b=System.nanoTime();tf+=b-a;
                // the machine's window baked into its block model (the chemical plant's): a glass face, no cells
                if(tri.window()!=null && access.window(tri.window(),tri.uv())) {
                    float[] uv=tri.uv();
                    surfaces.add(access.surface(tri.p(),new float[]{uv[0],uv[2],uv[4]},new float[]{uv[1],uv[3],uv[5]},tri.window(),true));
                }
                long c=System.nanoTime();
                new Sampler.Sample(tri.p(),tri.shown(),tri.uv(),bits,core.x(),core.y(),core.z()).step(Long.MAX_VALUE);
                ts+=System.nanoTime()-c;
            }
            long c1=System.nanoTime();
            // the faces by the blocks their bounds reach: a big machine has thousands of blocks and faces
            Map<Object,List<ModelSurfaceBase.Face>> near=new java.util.HashMap<>();
            if(rendered)for(var face:surfaces) {
                double[] p=face.p();int[] lo=new int[3],hi=new int[3];
                for(int a=0;a<3;a++){double min=Math.min(p[a],Math.min(p[a+3],p[a+6])),max=Math.max(p[a],Math.max(p[a+3],p[a+6]));lo[a]=(int)Math.floor(min-1e-3);hi[a]=(int)Math.floor(max+1e-3);}
                for(int x=lo[0];x<=hi[0];x++)for(int y=lo[1];y<=hi[1];y++)for(int z=lo[2];z<=hi[2];z++) {
                    Object at=key(x,y,z);
                    if(bits.contains(x,y,z))near.computeIfAbsent(at,k->new ArrayList<>()).add(face);
                }
            }
            for(var pos:blocks) {
                var world=bits.at(pos.x(),pos.y(),pos.z());if(world==null)continue;
                long[] north=new long[65];
                for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
                    int[] n=access.turn(x,z);
                    for(int y=0;y<16;y++)if(ShapeCells.cell(world,x,y,z)) {
                        int at=n[0]+16*(y+16*n[1]);north[at>>6]|=1L<<(at&63);
                    }
                }
                if(rendered) {
                    List<ModelSurfaceBase.Face> local=new ArrayList<>();
                    for(var face:near.getOrDefault(key(pos.x(),pos.y(),pos.z()),List.of()))if(access.overlaps(face,pos.x(),pos.y(),pos.z())){var cut=ModelSurfaceBase.crop(access.local(face,pos.x(),pos.y(),pos.z()));if(cut!=null)local.add(cut);}
                    north=ModelSurfaceBase.attach(north,local);
                }
                out.put(access.key(pos.x()-core.x(),pos.y()-core.y(),pos.z()-core.z()),north);
            }
            Masks.clear();
            LOG.debug("Machine cells of {} triangles: faces {} ms, sample {} ms, blocks {} ms",triangles.size(),tf/1_000_000,ts/1_000_000,(System.nanoTime()-c1)/1_000_000);
        }
}

}
