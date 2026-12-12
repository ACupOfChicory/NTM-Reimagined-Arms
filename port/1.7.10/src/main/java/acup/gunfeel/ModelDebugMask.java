package acup.gunfeel;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL20;

import acup.gunfeel.render.GlProgram;

/** The mobs' shapes with their owners' numbers for F3+B (26.2's ModelDebugMask): a shape is on the card once. */
final class ModelDebugMask {
    private static final int KEPT = 256, KEPT_BYTES = 32 << 20;
    // by the mesh's id, 0: the cube; the one not drawn for the longest goes first
    private static final LinkedHashMap<Long, ModelDebugMesh> MESHES = new LinkedHashMap<>(64, .75F, true);
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final Matrix4f AT = new Matrix4f();
    private static int bytes;
    private static GlProgram program;

    private ModelDebugMask() {
    }

    // the mask's target bound, the solid world's depth on texture unit 0
    static void draw(List<ModelDebugRender.Shape> shapes, Matrix4f view, Matrix4f projection, double x, double y, double z) throws IOException {
        if (program == null) program = new GlProgram("model_hit_mask", "core/model_hit_mask.vsh", "core/model_hit_mask.fsh", null);
        GL20.glUseProgram(program.id);
        GL20.glUniform1i(program.uniform("Terrain"), 0);
        matrix(program, "ProjMat", projection);
        for (var shape : shapes) {
            if (shape.boxes().isEmpty()) continue;
            GL20.glUniform4f(program.uniform("Owner"), (shape.id() & 255) / 255F, (shape.id() >> 8 & 255) / 255F, (shape.id() >> 16 & 255) / 255F, 1F);
            for (var box : shape.boxes()) {
                ModelDebugMesh mesh = mesh(box.mesh());
                if (mesh == null) continue;
                frame(AT, box.ux(), box.uy(), box.uz(), box.vx(), box.vy(), box.vz(), box.wx(), box.wy(), box.wz(), box.x() - x, box.y() - y,
                        box.z() - z);
                matrix(program, "ModelViewMat", view.mul(AT, AT));
                mesh.draw();
            }
        }
    }

    static void frame(Matrix4f m, double ux, double uy, double uz, double vx, double vy, double vz, double wx, double wy, double wz, double x,
            double y, double z) {
        m.set((float) ux, (float) uy, (float) uz, 0F, (float) vx, (float) vy, (float) vz, 0F, (float) wx, (float) wy, (float) wz, 0F, (float) x,
                (float) y, (float) z, 1F);
    }

    static void matrix(GlProgram program, String name, Matrix4f m) {
        MATRIX.clear();
        m.get(0, MATRIX);
        GL20.glUniformMatrix4(program.uniform(name), false, MATRIX);
    }

    private static ModelDebugMesh mesh(long id) {
        ModelDebugMesh kept = MESHES.get(id);
        if (kept != null) return kept;
        ModelMesh mesh = id == 0 ? null : ModelMesh.get(id);
        if (id != 0 && mesh == null) return null;
        float[] data = mesh == null ? ModelMesh.CUBE : mesh.triangleData();
        ModelDebugMesh made = new ModelDebugMesh(3).put(data, data.length, true);
        MESHES.put(id, made);
        bytes += made.bytes;
        Iterator<ModelDebugMesh> old = MESHES.values().iterator();
        while ((MESHES.size() > KEPT || bytes > KEPT_BYTES) && MESHES.size() > 1) {
            ModelDebugMesh gone = old.next();
            bytes -= gone.bytes;
            gone.delete();
            old.remove();
        }
        return made;
    }

    static void clear() {
        for (var m : MESHES.values()) m.delete();
        MESHES.clear();
        bytes = 0;
        if (program != null) program.delete();
        program = null;
    }
}
