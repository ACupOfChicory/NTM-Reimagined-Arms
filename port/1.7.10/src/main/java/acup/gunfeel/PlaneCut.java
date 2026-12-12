package acup.gunfeel;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** GL's clip planes over the polygons they cut (a door's leaf sliding into its frame): the planes 26.2 cuts with itself. */
final class PlaneCut {
    private PlaneCut() {
    }

    /**
     * A plane GL holds in the eye's space (kept where a x + b y + c z + d >= 0) in the space {@code pose} takes a part
     * from: nx, ny, nz, d, kept where n . p - d >= 0.
     */
    static float[] local(Matrix4fc pose, double a, double b, double c, double d, Vector4f to) {
        pose.transformTranspose(to.set((float) a, (float) b, (float) c, (float) d));
        return new float[] {to.x, to.y, to.z, -to.w};
    }

    /** a polygon (x, y, z, u, v of each corner) and its corners' alpha */
    static final class Poly {
        float[] v;
        int[] alpha;
        int n;

        Poly(float[] v, int[] alpha, int n) {
            this.v = v;
            this.alpha = alpha;
            this.n = n;
        }
    }

    /** what the planes leave of a convex polygon: itself when uncut, no corners (n 0) when nothing */
    static Poly cut(Poly p, float @Nullable [][] planes) {
        if (planes != null) for (float[] plane : planes) {
            if (p.n == 0) return p;
            p = cut(p, plane);
        }
        return p;
    }

    private static double side(Poly p, int i, float[] plane) {
        return (double) plane[0] * p.v[i * 5] + (double) plane[1] * p.v[i * 5 + 1] + (double) plane[2] * p.v[i * 5 + 2] - plane[3];
    }

    private static Poly cut(Poly p, float[] plane) {
        boolean in = true;
        for (int i = 0; i < p.n; i++) in &= side(p, i, plane) >= 0;
        if (in) return p;
        // a plane adds one corner at most to a convex polygon
        Poly out = new Poly(new float[(p.n + 1) * 5], new int[p.n + 1], 0);
        for (int i = 0; i < p.n; i++) {
            int next = (i + 1) % p.n;
            double a = side(p, i, plane), b = side(p, next, plane);
            if (a >= 0) put(out, p, i, i, 0);
            if (a >= 0 != b >= 0) put(out, p, i, next, a / (a - b));
        }
        return out;
    }

    private static void put(Poly out, Poly p, int from, int to, double t) {
        if (out.n == out.alpha.length) {
            out.v = java.util.Arrays.copyOf(out.v, out.v.length + 5);
            out.alpha = java.util.Arrays.copyOf(out.alpha, out.n + 1);
        }
        for (int k = 0; k < 5; k++) out.v[out.n * 5 + k] = (float) (p.v[from * 5 + k] + (p.v[to * 5 + k] - p.v[from * 5 + k]) * t);
        out.alpha[out.n++] = (int) Math.round(p.alpha[from] + (p.alpha[to] - p.alpha[from]) * t);
    }
}
