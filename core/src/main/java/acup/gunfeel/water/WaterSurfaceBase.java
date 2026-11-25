package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

// The version-free part of the water's surface where effects sit on it: the top water cell of a column (falling water
// is no surface; a cell under a waterfall is a surface at its own height), the height, flow and depth over a point,
// and which cells round a ring's own make one connected surface. The version reads its liquids through Cells (one
// read of the world a cell, as the game's own code had them) and gives a cell's corner heights as its renderer draws
// them (26.2: FluidRenderer's mean); Top hands each cell's corners to connected.
public final class WaterSurfaceBase {
    private WaterSurfaceBase() {
    }

    // y = the surface there; fx, fz = the flow; depth = the water column from the surface to the bottom (NaN when not
    // asked)
    public record Info(double y, double fx, double fz, boolean still, double depth) implements WaterView.Column {
    }

    // The version's liquids, S a cell's liquid as the version has it (26.2: FluidState): fluid is one read of the
    // world, the rest only look at what it gave, but flow and corners, which read round the cell as the version does.
    public interface Cells<S> {
        S fluid(int x, int y, int z);

        // water for the effects: any liquid but lava
        boolean wet(S s);

        // a falling stream
        boolean falling(S s);

        // the same liquid, flowing or still
        boolean same(S a, S b);

        // the liquid's own level in its cell, 0..1, whatever is above
        float ownHeight(S s);

        // the flow in the cell s is at: out[0] = x, out[1] = z
        void flow(int x, int y, int z, S s, double[] out);

        // the cell's corner heights as the version draws them, {NW, SW, SE, NE}, 0..1 above its floor, into out[0..3]
        void corners(int x, int y, int z, S s, double[] out);
    }

    // the flow's scratch: the surface is asked on the client's main thread only, one call at a time
    private static final double[] FLOW = new double[2];

    // the top water cell of the column (bx, bz) near height y and its corners' world heights {NW, SW, SE, NE} and its
    // block y; null: no surface there (no water, falling water, or water on top of it)
    public static <S> double @Nullable [] top(Cells<S> w, int bx, int bz, double y, int below) {
        int from = (int) Math.floor(y) + 1;
        for (int by = from; by >= from - 1 - below; by--) {
            S fs = w.fluid(bx, by, bz);
            if (!w.wet(fs) || w.falling(fs)) continue;
            S up = w.fluid(bx, by + 1, bz);
            boolean covered = w.wet(up) && w.same(up, fs);
            if (covered && !w.falling(up)) continue;
            double[] c = new double[5];
            if (covered) {
                // under a waterfall: the water's own level, not the stream's 1
                float h = w.ownHeight(fs);
                c[0] = c[1] = c[2] = c[3] = by + h;
            } else {
                w.corners(bx, by, bz, fs, c);
                for (int i = 0; i < 4; i++) c[i] += by;
            }
            c[4] = by;
            return c;
        }
        return null;
    }

    // the surface under (x, z) near height y, searched from floor(y)+1 down to floor(y)-3 (the demo's surfaceAt);
    // depth = false: the particles' and rings' every-tick ask, without the walk down the column (depth is NaN then)
    public static <S> @Nullable Info at(Cells<S> w, double x, double y, double z, boolean depth) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double[] c = top(w, bx, bz, y, 3);
        if (c == null) return null;
        int by = (int) c[4];
        double u = x - bx, v = z - bz;
        double h = c[0] * (1 - u) * (1 - v) + c[3] * u * (1 - v) + c[1] * (1 - u) * v + c[2] * u * v;
        S fs = w.fluid(bx, by, bz);
        double[] flow = FLOW;
        w.flow(bx, by, bz, fs, flow);
        double fx = flow[0], fz = flow[1];
        double d = Double.NaN;
        if (depth) {
            d = h - by;
            for (int i = 0, qy = by - 1; i < 64 && w.wet(w.fluid(bx, qy, bz)); i++, qy--) d += 1;
        }
        return new Info(h, fx, fz, fx == 0 && fz == 0, d);
    }

    // The first surface at or under y in the column (x, z), looking `below` blocks down: its corners NW, SW, SE, NE as
    // world heights and its block y, or null where there is none.
    public interface Top {
        double @Nullable [] top(int x, int z, double y, int below);
    }

    // edge corners shared with the neighbour in direction d (N S W E): mine a, mine b, theirs a, theirs b
    private static final int[][] EDGE = {{0, 3, 1, 2}, {1, 2, 0, 3}, {0, 1, 3, 2}, {3, 2, 0, 1}};
    private static final int[] DX = {0, 0, -1, 1}, DZ = {-1, 1, 0, 0};
    // a ring's reach in cells around its own: as far as it grows and drifts, at most MAX_SPAN
    public static final int MAX_SPAN = acup.gunfeel.WaterRingGeometry.MAX_SPAN;
    // one queue for every call: the surface is only asked on the client's render thread, one call at a time
    private static final int[] QUEUE = new int[(2 * MAX_SPAN + 1) * (2 * MAX_SPAN + 1)];

    // The cells of the surface connected to (cx, cz) within span cells: neighbours whose shared corners agree within
    // 0.12. Past a step, a drop or air the ring does not go on, nor show again lower down. allow[(dz+span)*side +
    // dx+span] = that cell's corners (null: not connected). Returns how many.
    public static int connected(Top level, int cx, int cz, double y, double[][] allow, int span) {
        int side = 2 * span + 1;
        java.util.Arrays.fill(allow, 0, side * side, null);
        double[] c0 = level.top(cx, cz, y, 2);
        if (c0 == null) return 0;
        int n = 1;
        allow[span * side + span] = c0;
        int[] queue = QUEUE;
        int head = 0, tail = 0;
        queue[tail++] = span * side + span;
        while (head < tail) {
            int k = queue[head++];
            int x = k % side, z = k / side;
            double[] c = allow[k];
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], nz = z + DZ[d];
                if (nx < 0 || nz < 0 || nx >= side || nz >= side) continue;
                int nk = nz * side + nx;
                if (allow[nk] != null) continue;
                int[] e = EDGE[d];
                double[] cn = level.top(cx + nx - span, cz + nz - span, (c[e[0]] + c[e[1]]) / 2, 2);
                if (cn == null) continue;
                if (Math.abs(c[e[0]] - cn[e[2]]) > 0.12 || Math.abs(c[e[1]] - cn[e[3]]) > 0.12) continue;
                allow[nk] = cn;
                queue[tail++] = nk;
                n++;
            }
        }
        return n;
    }
}
