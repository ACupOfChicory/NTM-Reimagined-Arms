package acup.gunfeel;

import java.util.BitSet;
import java.util.List;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.S_Face;

import net.minecraftforge.client.model.obj.Vertex;

/**
 * Geometry of one NTM gun model, limited to the parts NTM draws in first person: core's GunGeometryBase on NTM's OBJ
 * model, whose groups are the parts. The model stays here as the key Arms finds a gun's geometry by.
 */
public final class GunGeometry extends GunGeometryBase {
    public final HFRWavefrontObject model;

    public GunGeometry(HFRWavefrontObject model, BitSet parts, int variant) {
        super(new Obj(model), parts, variant);
        this.model = model;
    }

    private record Obj(HFRWavefrontObject model) implements Model {
        @Override
        public int groups() {
            return model.groupObjects.size();
        }

        @Override
        public String name(int p) {
            return model.groupObjects.get(p).name;
        }

        @Override
        public float[] bounds(int p) {
            float[] q = quads(p);
            float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            if (q.length == 0) return new float[6];
            for (int i = 0; i < q.length; i += STRIDE) for (int k = 0; k < 3; k++) {
                b[k] = Math.min(b[k], q[i + k]);
                b[k + 3] = Math.max(b[k + 3], q[i + k]);
            }
            return b;
        }

        @Override
        public float[] quads(int p) {
            return GunGeometry.quads(model.groupObjects.get(p).faces);
        }
    }

    /**
     * A group's faces as 26.2 has them: a quad as it is, any other face as a fan of triangles, each a quad whose last
     * corner is there twice. The position only (STRIDE floats a vertex, the rest 0): nothing asks for more.
     */
    static float[] quads(List<S_Face> faces) {
        int n = 0;
        for (S_Face f : faces) n += f.vertices.length == 4 ? 4 : Math.max(0, f.vertices.length - 2) * 4;
        float[] out = new float[n * STRIDE];
        int o = 0;
        for (S_Face f : faces) {
            Vertex[] v = f.vertices;
            if (v.length == 4) {
                for (Vertex c : v) o = put(out, o, c);
                continue;
            }
            for (int i = 1; i + 1 < v.length; i++) {
                o = put(out, o, v[0]);
                o = put(out, o, v[i]);
                o = put(out, o, v[i + 1]);
                o = put(out, o, v[i + 1]);
            }
        }
        return out;
    }

    private static int put(float[] out, int o, Vertex v) {
        out[o] = v.x;
        out[o + 1] = v.y;
        out[o + 2] = v.z;
        return o + STRIDE;
    }
}
