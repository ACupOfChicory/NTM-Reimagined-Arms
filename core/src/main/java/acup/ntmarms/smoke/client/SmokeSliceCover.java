package acup.ntmarms.smoke.client;

import java.util.Arrays;

/**
 * Where a cloud drawn as slices covers what is behind it. The game lays its other translucent layers (dropped items,
 * particles, the rain, the sky's clouds) by the picture's depth, whole or not at all: a slice that writes none has them all
 * over it, and one that writes its own has them cut out along its thinnest edge. So a slice's quad gives its depth only
 * where the smoke from the eye to it already hides more than half.
 */
public final class SmokeSliceCover {
    /** the light still coming through from where a quad covers on */
    public static final double THROUGH = 0.5;
    private static final double CORNER = 0.7;
    private static final float STEP = SmokeSliceMesh.STEP;

    private SmokeSliceCover() {
    }

    /**
     * The numbers of the mesh's quads that cover, seen from the eye (from the cloud's cell (0, 0, 0)). Every quad behind the
     * first that does is among them, so between two neighbours half a block apart there is no gap to look through.
     */
    public static int[] quads(SmokeSliceMesh.Mesh m, int axis, double eyeX, double eyeY, double eyeZ) {
        int n = m.count();
        if (n == 0) return new int[0];
        float[] q = m.corners();
        int ua = axis == 0 ? 1 : 0, va = axis == 2 ? 1 : 2;
        double[] eye = {eyeX, eyeY, eyeZ};
        double ew = eye[axis], eu = eye[ua], ev = eye[va];
        float w0 = Float.MAX_VALUE, w1 = -Float.MAX_VALUE, u0 = w0, u1 = w1, v0 = w0, v1 = w1;
        for (int i = 0; i < n * 4; i++) {
            float w = q[i * 3 + axis], u = q[i * 3 + ua], v = q[i * 3 + va];
            w0 = Math.min(w0, w);
            w1 = Math.max(w1, w);
            u0 = Math.min(u0, u);
            u1 = Math.max(u1, u);
            v0 = Math.min(v0, v);
            v1 = Math.max(v1, v);
        }
        int ns = Math.round((w1 - w0) / STEP) + 1, nu = Math.round(u1 - u0) + 1, nv = Math.round(v1 - v0) + 1;
        // the slices' corners; one of two quads of a corner next to a wall may be denser there: the thinner one counts
        float[][] alpha = new float[ns][];
        for (int i = 0; i < n * 4; i++) {
            int s = Math.round((q[i * 3 + axis] - w0) / STEP), at = Math.round(q[i * 3 + ua] - u0) * nv + Math.round(q[i * 3 + va] - v0);
            if (alpha[s] == null) Arrays.fill(alpha[s] = new float[nu * nv], 2F);
            alpha[s][at] = Math.min(alpha[s][at], (m.colours()[i] >>> 24) / 255F);
        }
        // the light left behind each slice, away from the eye both ways (it may be in the cloud)
        float[][] through = new float[ns][];
        int first = (int) Math.ceil((ew - w0) / STEP);
        for (int s = Math.max(0, first); s < ns; s++) through[s] = behind(alpha[s], s > 0 && s > first ? through[s - 1] : null, w0 + s * STEP, STEP, ew, eu, ev, u0, v0, nu, nv);
        for (int s = Math.min(ns, first) - 1; s >= 0; s--) through[s] = behind(alpha[s], s + 1 < ns && s + 1 < first ? through[s + 1] : null, w0 + s * STEP, STEP, ew, eu, ev, u0, v0, nu, nv);
        int[] out = new int[n];
        int count = 0;
        for (int i = 0; i < n; i++) {
            // in its middle, and no corner of it almost clear: by its thinnest corner the dense smoke's own rim would be left out
            float left = 0, most = 0;
            for (int k = i * 4; k < i * 4 + 4; k++) {
                float l = through[Math.round((q[k * 3 + axis] - w0) / STEP)][Math.round(q[k * 3 + ua] - u0) * nv + Math.round(q[k * 3 + va] - v0)];
                left += l;
                most = Math.max(most, l);
            }
            if (left <= THROUGH * 4 && most <= CORNER) out[count++] = i;
        }
        return Arrays.copyOf(out, count);
    }

    // the light left at each corner of the slice at w: what the ray to it had left at the slice before, less this one's
    private static float[] behind(float[] alpha, float[] before, float w, float step, double ew, double eu, double ev, float u0, float v0, int nu, int nv) {
        float[] out = new float[nu * nv];
        double far = Math.abs(w - ew), back = far > step ? (far - step) / far : 0;
        for (int iu = 0; iu < nu; iu++)
            for (int iv = 0; iv < nv; iv++) {
                double left = before == null ? 1 : at(before, eu + (u0 + iu - eu) * back - u0, ev + (v0 + iv - ev) * back - v0, nu, nv);
                float a = alpha == null ? 0F : alpha[iu * nv + iv];
                out[iu * nv + iv] = (float) (left * (a > 1F ? 1 : 1 - a));
            }
        return out;
    }

    private static double at(float[] a, double u, double v, int nu, int nv) {
        int iu = (int) Math.floor(u), iv = (int) Math.floor(v);
        double fu = u - iu, fv = v - iv;
        return (one(a, iu, iv, nu, nv) * (1 - fv) + one(a, iu, iv + 1, nu, nv) * fv) * (1 - fu)
                + (one(a, iu + 1, iv, nu, nv) * (1 - fv) + one(a, iu + 1, iv + 1, nu, nv) * fv) * fu;
    }

    private static double one(float[] a, int iu, int iv, int nu, int nv) {
        return iu < 0 || iv < 0 || iu >= nu || iv >= nv ? 1 : a[iu * nv + iv];
    }
}
