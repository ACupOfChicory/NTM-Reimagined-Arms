package acup.gunfeel;

import java.util.List;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

// 1.21.1 only (delta's part, step D3; the old port's lines): F3+B's model outlines. 26.2 draws them with a pipeline of
// its own, model_hit_lines, through a GPU mask of who owns each pixel (ModelDebugMask, ModelDebugLines): a line is
// hidden behind a block, another mob or its own body, but not by the mob's outer shell (armor, the skin layers, the
// sheep's wool), as their surfaces are not in the mask. 1.21.1 has no pipelines, nor the mask: the lines are drawn
// after the level with 1.21.1's line shader into the main target, depth-tested against what the level drew, mobs and
// their outer shells included. What lies under armor or a skin layer is hidden here, where 26.2 shows it; the colors
// are the shader's: a line's alpha tells it (as model_hit_lines.fsh), and neither light nor fog changes them.
// Shape is the shared one's (ClientChecks, HeadDebug). CUBE is the root's: a unit cube's twelve triangles.
public final class ModelDebugRender {
    record Shape(int id, boolean custom, List<ModelBox> boxes, List<Vec3d[]> edges, ModelContours.Outline outline, float lineAlpha) {
        Shape(int id, boolean custom, List<ModelBox> boxes, List<Vec3d[]> edges, ModelContours.Outline outline) {
            this(id, custom, boxes, edges, outline, custom ? 1F : 128 / 255F);
        }

        Shape(int id, boolean custom, List<ModelBox> boxes, List<Vec3d[]> edges) { this(id, custom, boxes, edges, null); }
    }

    static final float[] CUBE = ModelMesh.CUBE;

    // 1.21.1's lines() into the main target (with Fabulous graphics they go to the item entities' target, which is in
    // the frame already by the level's end); its state shards are protected
    private static final class Lines extends RenderType {
        static final RenderType TYPE = com.hbm.backport.client.rendertype.RenderTypeFactory.create(
                "ntmgunfeel_model_hitbox_lines", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(java.util.OptionalDouble.empty()))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(MAIN_TARGET)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Lines() {
            super("", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 0, false, false, () -> {}, () -> {});
        }
    }

    private ModelDebugRender() {}

    // 26.2 copies the terrain's depth for the mask here; there is no mask on 1.21.1
    public static void captureTerrain(boolean needed) {}

    // under the level's model-view matrix (ModelHitDebug.render), the camera at the origin
    static void draw(List<Shape> shapes) {
        if (shapes.isEmpty()) return;
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var lines = buffers.getBuffer(Lines.TYPE);
        for (var shape : shapes) {
            float[] color = color(shape.lineAlpha());
            var outline = shape.outline();
            if (outline == null) {
                for (var edges : shape.edges()) segments(lines, edges, null, cam, color);
            } else {
                for (var edges : outline.edges()) segments(lines, edges, outline.frame(), cam, color);
            }
        }
        buffers.endBatch(Lines.TYPE);
    }

    // a strip's pairs; in the outline's frame when it has one, else in the world
    private static void segments(VertexConsumer lines, Vec3d[] edges, ModelContours.Frame frame, Vec3 cam, float[] color) {
        for (int i = 0; i + 1 < edges.length; i += 2) {
            var a = world(edges[i], frame); var b = world(edges[i + 1], frame);
            double ax = a.x() - cam.x, ay = a.y() - cam.y, az = a.z() - cam.z;
            double nx = b.x() - a.x(), ny = b.y() - a.y(), nz = b.z() - a.z();
            double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (!(length >= 1e-8)) continue;
            float fx = (float) (nx / length), fy = (float) (ny / length), fz = (float) (nz / length);
            lines.addVertex((float) ax, (float) ay, (float) az).setColor(color[0], color[1], color[2], 1F).setNormal(fx, fy, fz);
            lines.addVertex((float) (b.x() - cam.x), (float) (b.y() - cam.y), (float) (b.z() - cam.z))
                    .setColor(color[0], color[1], color[2], 1F).setNormal(fx, fy, fz);
        }
    }

    private static Vec3d world(Vec3d p, ModelContours.Frame f) {
        if (f == null) return p;
        return new Vec3d(f.origin().x() + f.u().x() * p.x() + f.v().x() * p.y() + f.w().x() * p.z(),
                f.origin().y() + f.u().y() * p.x() + f.v().y() * p.y() + f.w().y() * p.z(),
                f.origin().z() + f.u().z() * p.x() + f.v().z() * p.y() + f.w().z() * p.z());
    }

    // model_hit_lines.fsh's colors by the line's alpha: the head's green, the model's orange, the plain box's white
    private static float[] color(float alpha) {
        if (alpha < .25F) return new float[]{.15F, 1F, 1F};
        if (alpha < .45F) return new float[]{.8F, .45F, 1F};
        if (alpha > .55F && alpha < .75F) return new float[]{.15F, 1F, .15F};
        if (alpha > .75F) return new float[]{1F, .8F, 1F / 3};
        return new float[]{1F, 1F, 1F};
    }

    // 26.2's GPU probes of the mask (the mob checks): none on 1.21.1
    static void probe() {}

    static boolean probesFinished() { return true; }

    public static void clear() { ModelContours.clear(); }
}
