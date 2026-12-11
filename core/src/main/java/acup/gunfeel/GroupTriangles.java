package acup.gunfeel;

import java.util.ArrayList;

/**
 * An NTM model group's quads (GroupObject.quads: 32 numbers a quad, 8 a vertex: x, y, z, u, v and the normal) as the
 * triangles the hits take: 26.2's ModelMeshCapture keeps them by group.
 */
public final class GroupTriangles {
    private GroupTriangles() {
    }

    /** the triangles x, y, z, u, v, the texture point scaled and moved as the group is drawn */
    public static float[] surface(float[] quads, float us, float vs, float uo, float vo) {
        float[] triangles = new float[quads.length / 32 * 30];
        int at = 0;
        for (int face = 0; face < quads.length; face += 32) for (int v : new int[] {0, 1, 2, 0, 2, 3}) {
            int p = face + v * 8;
            for (int a = 0; a < 3; a++) triangles[at++] = quads[p + a];
            triangles[at++] = quads[p + 3] * us + uo; triangles[at++] = quads[p + 4] * vs + vo;
        }
        return triangles;
    }

    /** the triangles x, y, z within the group's {@code bounds} (0 to 1 an axis), those of no area left out */
    public static float[] normalized(float[] q, float[] bounds) {
        ArrayList<Float> data = new ArrayList<>();
        for (int face = 0; face < q.length; face += 32) {
            triangle(data, q, face, 0, 8, 16, bounds);
            triangle(data, q, face, 0, 16, 24, bounds);
        }
        float[] triangles = new float[data.size()];
        for (int i = 0; i < triangles.length; i++) triangles[i] = data.get(i);
        return triangles;
    }

    private static void triangle(ArrayList<Float> out, float[] q, int base, int a, int b, int c, float[] bounds) {
        double ux = q[base + b] - q[base + a], uy = q[base + b + 1] - q[base + a + 1], uz = q[base + b + 2] - q[base + a + 2];
        double vx = q[base + c] - q[base + a], vy = q[base + c + 1] - q[base + a + 1], vz = q[base + c + 2] - q[base + a + 2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        if (nx * nx + ny * ny + nz * nz < 1e-18) return;
        for (int vertex : new int[] {a, b, c}) for (int axis = 0; axis < 3; axis++) {
            float span = bounds[axis + 3] - bounds[axis];
            out.add(span == 0 ? 0 : Math.clamp((q[base + vertex + axis] - bounds[axis]) / span, 0, 1));
        }
    }
}
