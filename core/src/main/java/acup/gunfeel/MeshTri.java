package acup.gunfeel;

import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

// A drawn triangle a bullet hole is cut on: corners in world space (p: x, y, z of each), their texture coordinates
// (uv), its texture; oneSided = drawn with back faces culled. The version's triangle (26.2: RenderedMesh.Tri, with the
// block or the renderer's part it belongs to) implements it; the geometry is here.
public interface MeshTri {
    double[] p();

    float[] uv();

    MeshTex tex();

    boolean oneSided();

    default Vector3d corner(int i) {
        double[] p = p();
        return new Vector3d(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
    }

    default @Nullable Vector3d normal() {
        Vector3d a = corner(0), n = corner(1).sub(a).cross(corner(2).sub(a));
        return n.lengthSquared() < 1e-14 ? null : n.normalize();
    }

    // barycentric weights of a point in the triangle's plane (null when outside it, by more than eps)
    default double @Nullable [] weights(Vector3d pt, double eps) {
        double[] p = p();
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

    default boolean opaqueAt(double[] w) {
        float[] uv = uv();
        float u = (float) (w[0] * uv[0] + w[1] * uv[2] + w[2] * uv[4]);
        float v = (float) (w[0] * uv[1] + w[1] * uv[3] + w[2] * uv[5]);
        return tex().opaque(u, v);
    }

    // the point of the triangle nearest to pt (C. Ericson, Real-Time Collision Detection, 5.1.5)
    default Vector3d closest(Vector3d pt) {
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
    default double cross(Vector3d o, Vector3d d) {
        double[] p = p();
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
