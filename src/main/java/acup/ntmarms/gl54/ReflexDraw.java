package acup.ntmarms.gl54;

import java.util.LinkedHashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
//? if >=26 {
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
//?} else {
/*// 1.21.1: no pipeline (ReflexType)
*///?}
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.Tracers;
import acup.ntmarms.Vecs;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
//? if >=26 {
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*// (no pipelines on 1.21.1)
*///?}
import net.minecraft.client.renderer.SubmitNodeCollector;
//? if >=26 {
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
//?} else {
/*import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// Draws the marks of the GL-54's reflex sight (ReflexMarks: what they are and where), only in the first-person hand, as the
// sight's own light: an LED seen in the glass, the same at noon, at midnight and in a cave (no lightmap, no shading, no hurt
// tint: PIPELINE).
public final class ReflexDraw {
    // Light that keeps its own brightness: the vertex colour only (fog aside), no lightmap, no shading, no overlay, blended
    // as premultiplied colour (an opaque core covers what is behind, a glow with alpha 0 only adds). Depth is tested, so the
    // gun's body in front of the pane hides it, and not written.
    //? if >=26 {
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("ntmarms", "pipeline/reflex_light"))
            .withVertexShader("core/rendertype_lightning")
            .withFragmentShader("core/rendertype_lightning")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();
    //?} else {
    /*// 1.21.1: the same light as a render type of its own (ReflexType.light)
    *///?}
    private static RenderType type;

    // dev (Gl54ReflexStand): the points of the last frame, name -> {view x, y, z, screen px x, y, fov}
    public static volatile boolean PROBE;
    public static volatile Map<String, float[]> POINTS = Map.of();

    private ReflexDraw() {
    }

    // `pose` is at the model's origin in the hand; called once a frame while the gun is drawn
    public static void render(SubmitNodeCollector collector, PoseStack pose, ItemStack stack) {
        Gl54Reflex r = Gl54Reflex.get();
        if (!r.present()) return;
        Minecraft mc = Minecraft.getInstance();
        //? if >=26 {
        Camera camera = mc.gameRenderer.mainCamera();
        float world = camera.getFov(), hud = Tracers.hudFov(camera);
        //?} else {
        /*Camera camera = mc.gameRenderer.getMainCamera();
        // both as drawn now, the aim's zoom and the sprint's in them: the aim ring's place on the glass is by the two
        float world = Tracers.worldFov(), hud = Tracers.hudFov(camera);
        *///?}
        float width = mc.getWindow().getWidth(), height = mc.getWindow().getHeight();
        // the hand is drawn in a pose that undoes the camera's turn (NTM puts the inverse of the model-view matrix in it); the
        // model-view matrix then gives the view space, which is where the sight's geometry is the same at every turn of the view
        //? if >=26 {
        Matrix4f m = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrixCopy()).mul(pose.last().pose());
        //?} else {
        /*Matrix4f m = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        *///?}
        ReflexMarks.Hints hints = GunBaseNTItem.getIsAiming(stack) && acup.ntmarms.NtmClient.aim() >= ReflexMarks.SETTLED && Gl54Range.smart(stack) ? hints(stack, camera) : null;
        float projection = (height / 2F) / (float) Math.tan(Math.toRadians(hud * 0.5));
        Map<String, float[]> probe = PROBE ? new LinkedHashMap<>() : null;
        ReflexMarks marks = new ReflexMarks(r, m, world, hud, hints, probe == null ? null : new ReflexMarks.Probe() {
            @Override
            public void point(String name, Vector3f v) {
                probe.put(name, new float[] {v.x, v.y, v.z, width / 2F + v.x / -v.z * projection, height / 2F - v.y / -v.z * projection, world});
            }

            @Override
            public void numbers(String name, float... values) {
                probe.put(name, values);
            }
        });
        if (probe != null) POINTS = probe;
        //? if >=26 {
        // a shader pack: Iris knows nothing of PIPELINE
        RenderType pack = acup.ntmarms.PackRibbons.light();
        if (pack != null) {
            collector.submitCustomGeometry(pose, pack, (p, to) -> {
                var vc = acup.ntmarms.PackRibbons.lit(to);
                // (a colour goes on after its place, already turned by the pose)
                marks.write((x, y, z, argb) -> vc.addVertex(p, x, y, z).setColor(argb));
            });
            return;
        }
        //?}
        collector.submitCustomGeometry(pose, type(), (p, vc) -> marks.write((x, y, z, argb) -> vc.addVertex(p, x, y, z).setColor(argb)));
    }

    private static ReflexMarks.Hints hints(ItemStack stack, Camera camera) {
        //? if >=26 {
        net.minecraft.world.phys.Vec3 eye = camera.position();
        //?} else {
        /*net.minecraft.world.phys.Vec3 eye = camera.getPosition();
        *///?}
        net.minecraft.world.phys.Vec3 target = Gl54Range.target(stack);
        return new ReflexMarks.Hints(Gl54Range.get(stack), Gl54Range.offset(stack), target == null ? null : Vecs.of(target), Vecs.of(eye), camera.rotation(),
                net.minecraft.util.Util.getMillis());
    }

    /** the distance the sight shows now, or would if the gun in the hands were aimed, without the burst's shift;
     * nothing with the rangefinder off */
    public static String number(ItemStack stack) {
        if (!Gl54Range.smart(stack)) return "";
        //? if >=26 {
        return ReflexMarks.number(hints(stack, Minecraft.getInstance().gameRenderer.mainCamera()));
        //?} else {
        /*return ReflexMarks.number(hints(stack, Minecraft.getInstance().gameRenderer.getMainCamera()));
        *///?}
    }

    //? if >=26 {
    public static RenderType type() {
        if (type == null) type = acup.ntmarms.HoleRender.create("ntmarms_reflex_light", RenderSetup.builder(PIPELINE).createRenderSetup());
        return type;
    }
    //?} else {
    /*public static RenderType type() {
        if (type == null) type = ReflexType.light();
        return type;
    }
    *///?}
}
