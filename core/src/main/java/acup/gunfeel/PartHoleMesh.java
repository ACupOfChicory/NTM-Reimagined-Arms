package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

// A hole on a part a renderer moves (a door's leaf, a press head), its geometry: the hole's mesh taken into the part's
// own space, and put back where the part is with the part's cut (a leaf sliding into its frame). The version (26.2:
// Tracers' Follow) finds the part's pose each frame, its light and the block entity. A mesh is as a hole's: the normal
// (3 floats), then polygons, each its vertex count and per vertex x, y, z, u, v and a sixth value carried along.
public final class PartHoleMesh {
    private PartHoleMesh() {
    }

    // the mesh at c (the hole's centre from the block entity's corner, the mesh's positions around it) into the part's
    // space under pose: the model (positions in the part's space, the normal turned and normalized); center: c there
    public static float[] toPart(Matrix4fc pose, Vector3f c, float[] mesh, Vector3f center) {
        Matrix4f inv = new Matrix4f(pose).invert();
        inv.transformPosition(c, center);
        float[] model = mesh.clone();
        Vector3f n = inv.transformDirection(new Vector3f(mesh[0], mesh[1], mesh[2]), new Vector3f()).normalize();
        model[0] = n.x;
        model[1] = n.y;
        model[2] = n.z;
        for (int k = 3; k < model.length; ) {
            int count = (int) model[k++];
            for (int i = 0; i < count; i++, k += 6) {
                Vector3f v = inv.transformPosition(c.x + mesh[k], c.y + mesh[k + 1], c.z + mesh[k + 2], new Vector3f());
                model[k] = v.x;
                model[k + 1] = v.y;
                model[k + 2] = v.z;
            }
        }
        return model;
    }

    // the model put where the part is (placed), cut by the part's planes (cut, null: none): the mesh around c (the
    // centre there, from the block entity's corner), null when cut away whole. c and n: the centre and the normal there
    public static float @Nullable [] place(Matrix4fc placed, float @Nullable [][] cut, Vector3f center, float[] model, Vector3f c, Vector3f n) {
        placed.transformPosition(center, c);
        placed.transformDirection(n.set(model[0], model[1], model[2])).normalize();
        List<float[]> polys = new ArrayList<>();
        for (int k = 3; k < model.length; ) {
            int count = (int) model[k++];
            List<float[]> poly = new ArrayList<>(count);
            for (int i = 0; i < count; i++, k += 6) poly.add(new float[] {model[k], model[k + 1], model[k + 2], model[k + 3], model[k + 4], model[k + 5]});
            if (cut != null) for (float[] plane : cut) poly = keep(poly, plane);
            if (poly.size() < 3) continue;
            float[] out = new float[poly.size() * 6];
            for (int i = 0; i < poly.size(); i++) {
                float[] v = poly.get(i);
                Vector3f w = placed.transformPosition(v[0], v[1], v[2], new Vector3f());
                out[i * 6] = w.x - c.x;
                out[i * 6 + 1] = w.y - c.y;
                out[i * 6 + 2] = w.z - c.z;
                out[i * 6 + 3] = v[3];
                out[i * 6 + 4] = v[4];
                out[i * 6 + 5] = v[5];
            }
            polys.add(out);
        }
        if (polys.isEmpty()) return null;
        int size = 3;
        for (float[] pl : polys) size += 1 + pl.length;
        float[] m = new float[size];
        m[0] = n.x;
        m[1] = n.y;
        m[2] = n.z;
        int k = 3;
        for (float[] pl : polys) {
            m[k++] = pl.length / 6;
            System.arraycopy(pl, 0, m, k, pl.length);
            k += pl.length;
        }
        return m;
    }

    // the largest change of an element (for the version's Perf)
    public static float poseDiff(Matrix4fc a, @Nullable Matrix4fc b) {
        if (b == null) return Float.NaN;
        float m = 0;
        for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) m = Math.max(m, Math.abs(a.get(c, r) - b.get(c, r)));
        return m;
    }

    public static float cutDiff(float @Nullable [][] a, float @Nullable [][] b) {
        if (a == null || b == null || a.length != b.length) return Float.NaN;
        float m = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i].length != b[i].length) return Float.NaN;
            for (int j = 0; j < a[i].length; j++) m = Math.max(m, Math.abs(a[i][j] - b[i][j]));
        }
        return m;
    }

    public static float[][] copy(float[][] a) {
        float[][] o = new float[a.length][];
        for (int i = 0; i < a.length; i++) o[i] = a[i].clone();
        return o;
    }

    // the polygon's part on the kept side of the plane (n . p - d >= 0), texture coordinates carried along
    static List<float[]> keep(List<float[]> poly, float[] plane) {
        List<float[]> out = new ArrayList<>(poly.size() + 2);
        for (int i = 0; i < poly.size(); i++) {
            float[] a = poly.get(i), b = poly.get((i + 1) % poly.size());
            float da = a[0] * plane[0] + a[1] * plane[1] + a[2] * plane[2] - plane[3];
            float db = b[0] * plane[0] + b[1] * plane[1] + b[2] * plane[2] - plane[3];
            if (da >= 0) out.add(a);
            if ((da >= 0) != (db >= 0)) {
                float t = da / (da - db);
                float[] m = new float[6];
                for (int j = 0; j < 6; j++) m[j] = a[j] + (b[j] - a[j]) * t;
                out.add(m);
            }
        }
        return out;
    }
}
