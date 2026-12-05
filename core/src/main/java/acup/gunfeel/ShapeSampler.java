package acup.gunfeel;

import java.util.*;

final class ShapeSampler {
    private ShapeSampler() {}
    interface Shown { boolean at(float u, float v); }
    interface Cells { long @org.jspecify.annotations.Nullable [] at(int x, int y, int z); }
    // The same grid and samples, with even one large triangle interruptible between pieces.
    static class Sample {
        final double[] p;
        final Shown shown;
        final float[] uv;
        final Cells bits;
        final int n,ox,oy,oz;
        int tx,ty,tz;
        int i,j,lx,ly,lz;
        boolean lastOk;
        long[] lastIn;
        Sample(double[] p,Shown shown,float[] uv,Cells bits) {
            this(p,shown,uv,bits,0,0,0);
        }
        // the points are worked out from the machine's core, not from the world's zero: a point on a cell's border
        // rounds the same way wherever the machine stands (world numbers past 16 lose bits and flip such cells)
        Sample(double[] p,Shown shown,float[] uv,Cells bits,int ox,int oy,int oz) {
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

