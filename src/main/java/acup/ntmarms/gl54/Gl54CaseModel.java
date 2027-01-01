package acup.ntmarms.gl54;

import java.util.ArrayList;
import java.util.List;

import com.hbm.client.model.Meshes;
import com.hbm.particle.casing.Casing;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The body of the GL-54's spent case: a model of its own (models/weapons/gl54_case.hbm_mesh) in the place of NTM's straight
 * case, which it is as wide as and is scaled, falls and smokes as (NTM has three shapes, each a part of its one model).
 */
public final class Gl54CaseModel {
    private static final Identifier MESH = Identifier.fromNamespaceAndPath("ntmarms", "models/weapons/gl54_case.obj");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("ntmarms", "textures/models/weapons/gl54_case.png");
    public static final RenderType TYPE = RenderTypes.entityCutoutCull(TEXTURE);

    private record Body(PoseStack.Pose pose, int light) {
    }

    private static HFRWavefrontObject mesh;
    private static List<Body> frame = new ArrayList<>();

    private Gl54CaseModel() {
    }

    // the models are loaded anew (ItemRenderGl54 is made again)
    static void reload() {
        mesh = Meshes.load(MESH);
    }

    /** NTM's casing is a GL-54's case, and its model is there. */
    public static boolean mine(Casing casing) {
        //? if >=26 {
        return mesh != null && Gl54Grenade.CASING.equals(casing.name());
        //?} else {
        /*return mesh != null && Gl54Grenade.CASING.equals(casing.getName());
        *///?}
    }

    public static void draw(PoseStack.Pose pose, VertexConsumer buffer, int light) {
        for (int i = 0; i < mesh.groups.length; i++) mesh.renderPart(pose, buffer, light, -1, i);
    }

    /** This frame's case, with its model's pose; drawn by submit. */
    public static void add(PoseStack.Pose pose, int light) {
        frame.add(new Body(pose, light));
    }

    /** The frame's cases, in one draw. */
    public static void submit(SubmitNodeCollector collector) {
        if (frame.isEmpty()) return;
        List<Body> bodies = frame;
        frame = new ArrayList<>();
        collector.submitCustomGeometry(new PoseStack(), TYPE, (base, buffer) -> {
            for (Body b : bodies) draw(b.pose, buffer, b.light);
        });
    }
}
