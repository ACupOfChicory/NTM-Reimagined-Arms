package acup.gunfeel;

import java.util.List;

import com.hbm.render.loader.S_Face;
import com.hbm.render.loader.S_GroupObject;

import net.minecraftforge.client.model.obj.Face;
import net.minecraftforge.client.model.obj.GroupObject;
import net.minecraftforge.client.model.obj.TextureCoordinate;
import net.minecraftforge.client.model.obj.Vertex;

/**
 * A group of an OBJ model, NTM's own (S_GroupObject) or Forge's, as the triangles hits take, cut by its texture: made
 * once for a texture, the pose only moves it (26.2's ModelMeshCapture).
 */
final class ModelMeshCapture {
    private ModelMeshCapture() {
    }

    static ModelSurfaceGeometry geometry(Object group, ModelTextureMask.Mask mask) {
        ModelSurfaceGeometry g = mask.groups.get(group);
        if (g == null) mask.groups.put(group, g = bake(group, mask));
        return g;
    }

    private static ModelSurfaceGeometry bake(Object group, ModelTextureMask.Mask mask) {
        float[] data = triangles(group);
        ModelSurfaceGeometry g;
        try {
            g = ModelSurfaceGeometry.bake(data, mask.alpha);
        } catch (IllegalArgumentException ex) {
            // a texture repeated too often over one face
            ModelHitLog.event("client", "mesh_uncut", null, ex::toString);
            g = ModelSurfaceGeometry.bake(data, null);
        }
        for (ModelMesh mesh : g.meshes()) mesh.grouped = true;
        return g;
    }

    /** x, y, z, u, v a corner, three corners a triangle */
    static float[] triangles(Object group) {
        if (group instanceof S_GroupObject g) {
            List<S_Face> faces = g.faces;
            int n = 0;
            for (S_Face f : faces) n += count(f.vertices);
            float[] out = new float[n * 15];
            int o = 0;
            for (S_Face f : faces) o = put(out, o, f.vertices, f.textureCoordinates);
            return out;
        }
        List<Face> faces = ((GroupObject) group).faces;
        int n = 0;
        for (Face f : faces) n += count(f.vertices);
        float[] out = new float[n * 15];
        int o = 0;
        for (Face f : faces) o = put(out, o, f.vertices, f.textureCoordinates);
        return out;
    }

    private static int count(Vertex[] v) {
        return v == null ? 0 : Math.max(0, v.length - 2);
    }

    private static int put(float[] out, int o, Vertex[] v, TextureCoordinate[] uv) {
        for (int i = 1; i <= count(v); i++) for (int c = 0; c < 3; c++) {
            int k = c == 0 ? 0 : i + c - 1;
            out[o] = v[k].x;
            out[o + 1] = v[k].y;
            out[o + 2] = v[k].z;
            if (uv != null && uv.length > k) {
                out[o + 3] = uv[k].u;
                out[o + 4] = uv[k].v;
            }
            o += 5;
        }
        return o;
    }
}
