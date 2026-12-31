package acup.ntmarms.scope;

import java.util.function.Consumer;

/**
 * Cuts out of what is drawn before the eye all that would be seen through a scope's lens: the lens and the eye make
 * a cone, and of every polygon only what is outside it is left. So the world is seen through the scope
 * whatever draws it: no stencil and no depth is touched, and a shader pack has nothing to break.
 *
 * <p>A vertex is an array whose first three numbers are its place; all the others (its texture, normal, colour) go
 * along with them.
 */
public final class LensCut {
    private final float[][] planes;

    /** {@code rim}: the points round the lens, in order either way, all before {@code eye} */
    public LensCut(float[] eye, float[][] rim) {
        float cx = 0, cy = 0, cz = 0;
        for (float[] p : rim) {
            cx += p[0];
            cy += p[1];
            cz += p[2];
        }
        planes = new float[rim.length][];
        for (int i = 0; i < rim.length; i++) {
            float[] a = from(eye, rim[i]), b = from(eye, rim[(i + 1) % rim.length]);
            float x = a[1] * b[2] - a[2] * b[1], y = a[2] * b[0] - a[0] * b[2], z = a[0] * b[1] - a[1] * b[0];
            float size = (float) Math.sqrt(x * x + y * y + z * z);
            // the middle of the lens is inside
            if (x * (cx / rim.length - eye[0]) + y * (cy / rim.length - eye[1]) + z * (cz / rim.length - eye[2]) < 0) size = -size;
            planes[i] = size == 0 ? new float[4] : new float[] {x / size, y / size, z / size, -(x * eye[0] + y * eye[1] + z * eye[2]) / size};
        }
    }

    private static float[] from(float[] eye, float[] p) {
        return new float[] {p[0] - eye[0], p[1] - eye[1], p[2] - eye[2]};
    }

    private static float side(float[] plane, float[] v) {
        return plane[0] * v[0] + plane[1] * v[1] + plane[2] * v[2] + plane[3];
    }

    /** gives what is left of a flat convex polygon: itself, untouched, if it is all outside; pieces; or nothing */
    public void cut(float[][] polygon, Consumer<float[][]> left) {
        for (float[] plane : planes) if (outside(plane, polygon)) {
            left.accept(polygon);
            return;
        }
        float[][] inside = polygon;
        for (float[] plane : planes) {
            float[][] out = half(inside, plane, false);
            if (out.length >= 3) left.accept(out);
            inside = half(inside, plane, true);
            if (inside.length < 3) return;
        }
    }

    private static boolean outside(float[] plane, float[][] polygon) {
        for (float[] v : polygon) if (side(plane, v) > 0) return false;
        return true;
    }

    /** the half of a polygon on one side of a plane */
    private static float[][] half(float[][] polygon, float[] plane, boolean inside) {
        float[][] out = new float[polygon.length + 2][];
        int n = 0;
        for (int i = 0; i < polygon.length; i++) {
            float[] a = polygon[i], b = polygon[(i + 1) % polygon.length];
            float da = inside ? side(plane, a) : -side(plane, a), db = inside ? side(plane, b) : -side(plane, b);
            if (da >= 0) out[n++] = a;
            if (da > 0 && db < 0 || da < 0 && db > 0) out[n++] = between(a, b, da / (da - db));
        }
        return n == out.length ? out : java.util.Arrays.copyOf(out, n);
    }

    private static float[] between(float[] a, float[] b, float t) {
        float[] v = new float[a.length];
        for (int i = 0; i < v.length; i++) v[i] = a[i] + (b[i] - a[i]) * t;
        return v;
    }
}
