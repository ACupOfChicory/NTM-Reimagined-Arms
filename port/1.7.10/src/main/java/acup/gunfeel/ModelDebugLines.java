package acup.gunfeel;

import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import acup.gunfeel.render.GlProgram;
import net.minecraft.client.renderer.Tessellator;

/**
 * F3+B's lines (26.2's ModelDebugLines): an outline is kept on the card in its own frame and only its matrix goes with
 * the pose; one that changes each frame goes through a common buffer until it has stood for a while.
 */
final class ModelDebugLines {
    private static final int KEPT = 2048, KEPT_BYTES = 64 << 20, STANDING = 8;
    private static final float WIDTH = 2.5F;
    // a corner of a line's strip: its two ends, which of them (0, 1), which side of it (-1, 1)
    private static final int VERTEX = 8;
    private static final float[][] CORNERS = {{0, -1}, {0, 1}, {1, 1}, {0, -1}, {1, 1}, {1, -1}};

    // an outline by itself: core gives the same list while the shape stands
    private record Key(List<Vec3d[]> edges) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && k.edges == edges;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(edges);
        }
    }

    private static final class Kept {
        int frames;
        ModelDebugMesh mesh;
    }

    private static final LinkedHashMap<Key, Kept> OUTLINES = new LinkedHashMap<>(64, .75F, true);
    private static final Matrix4f AT = new Matrix4f();
    private static int bytes;
    private static ModelDebugMesh stream;
    private static float[] data = new float[4096];
    private static GlProgram program;

    private ModelDebugLines() {
    }

    // texture units: 0 the solid world's depth, 1 the mask's owners, 2 its depth
    static void draw(List<ModelDebugRender.Shape> shapes, Matrix4f view, Matrix4f projection, double x, double y, double z, int width, int height)
            throws IOException {
        if (program == null) program = new GlProgram("model_hit_lines", "core/model_hit_lines.vsh", "core/model_hit_lines.fsh", null);
        GL20.glUseProgram(program.id);
        GL20.glUniform1i(program.uniform("Terrain"), 0);
        GL20.glUniform1i(program.uniform("Owners"), 1);
        GL20.glUniform1i(program.uniform("Shapes"), 2);
        GL20.glUniform2f(program.uniform("ScreenSize"), width, height);
        GL20.glUniform1f(program.uniform("LineWidth"), WIDTH);
        ModelDebugMask.matrix(program, "ProjMat", projection);
        for (var shape : shapes) {
            var outline = shape.outline();
            if (outline == null || outline.edges().isEmpty()) continue;
            ModelDebugMask.matrix(program, "ModelViewMat", view.mul(frame(outline.frame(), x, y, z), AT));
            GL20.glUniform4f(program.uniform("Owner"), (shape.id() & 255) / 255F, (shape.id() >> 8 & 255) / 255F, (shape.id() >> 16 & 255) / 255F, 1F);
            float[] c = shape.colour();
            GL20.glUniform4f(program.uniform("Colour"), c[0], c[1], c[2], 1F);
            mesh(outline.edges()).draw();
        }
    }

    private static Matrix4f frame(ModelContours.Frame f, double x, double y, double z) {
        ModelDebugMask.frame(AT, f.u().x(), f.u().y(), f.u().z(), f.v().x(), f.v().y(), f.v().z(), f.w().x(), f.w().y(), f.w().z(),
                f.origin().x() - x, f.origin().y() - y, f.origin().z() - z);
        return AT;
    }

    private static ModelDebugMesh mesh(List<Vec3d[]> edges) {
        Kept kept = OUTLINES.computeIfAbsent(new Key(edges), k -> new Kept());
        if (kept.mesh != null) return kept.mesh;
        int length = strips(edges);
        if (++kept.frames < STANDING) {
            trim();
            if (stream == null) stream = new ModelDebugMesh(3, 3, 2);
            return stream.put(data, length, false);
        }
        kept.mesh = new ModelDebugMesh(3, 3, 2).put(data, length, true);
        bytes += kept.mesh.bytes;
        trim();
        return kept.mesh;
    }

    private static void trim() {
        Iterator<Kept> old = OUTLINES.values().iterator();
        while ((OUTLINES.size() > KEPT || bytes > KEPT_BYTES) && OUTLINES.size() > 1) {
            Kept gone = old.next();
            if (gone.mesh != null) {
                bytes -= gone.mesh.bytes;
                gone.mesh.delete();
            }
            old.remove();
        }
    }

    private static int strips(List<Vec3d[]> edges) {
        int segments = 0;
        for (Vec3d[] strip : edges) segments += Math.max(0, strip.length - 1);
        int length = segments * CORNERS.length * VERTEX;
        if (data.length < length) data = new float[length];
        int o = 0;
        for (Vec3d[] strip : edges) for (int i = 1; i < strip.length; i++) {
            Vec3d a = strip[i - 1], b = strip[i];
            for (float[] corner : CORNERS) {
                data[o++] = (float) a.x();
                data[o++] = (float) a.y();
                data[o++] = (float) a.z();
                data[o++] = (float) b.x();
                data[o++] = (float) b.y();
                data[o++] = (float) b.z();
                data[o++] = corner[0];
                data[o++] = corner[1];
            }
        }
        return length;
    }

    /** no shaders or no copy of the world's depth: the game's own lines against the depth there is */
    static void plain(List<ModelDebugRender.Shape> shapes, double x, double y, double z) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(false);
            GL11.glLineWidth(WIDTH);
            Tessellator t = Tessellator.instance;
            t.startDrawing(GL11.GL_LINES);
            for (var shape : shapes) {
                var outline = shape.outline();
                if (outline == null) continue;
                float[] c = shape.colour();
                t.setColorRGBA_F(c[0], c[1], c[2], 1F);
                for (Vec3d[] strip : outline.edges()) for (int i = 1; i < strip.length; i++) for (int end = i - 1; end <= i; end++) {
                    Vec3d p = outline.frame().world(strip[end]);
                    t.addVertex(p.x() - x, p.y() - y, p.z() - z);
                }
            }
            t.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    static void clear() {
        for (var k : OUTLINES.values()) if (k.mesh != null) k.mesh.delete();
        OUTLINES.clear();
        bytes = 0;
        if (stream != null) stream.delete();
        stream = null;
        if (program != null) program.delete();
        program = null;
    }
}
