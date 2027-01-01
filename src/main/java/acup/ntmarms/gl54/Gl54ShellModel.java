package acup.ntmarms.gl54;

import com.hbm.client.model.Meshes;
import com.hbm.client.render.BulletMK4Renderer;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The GL-54's grenades without their case, in flight and in the magazine: models/weapons/gl54_shell.hbm_mesh has a part for each kind, named by
 * its key, one wide, its nose to +z. NTM draws only the rounds a tracer is set for (BulletMK4Renderer.setRenderer).
 */
final class Gl54ShellModel {
    private static final Identifier MESH = Identifier.fromNamespaceAndPath("ntmarms", "models/weapons/gl54_shell.obj");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("ntmarms", "textures/models/weapons/gl54_shell.png");
    // blocks across: as wide as NTM's 40 mm grenade flies
    private static final float SIZE = 0.0625F;

    // as the GL-54's own renderer needs them for the grenades in its magazine
    static RenderType type;
    static HFRWavefrontObject mesh;

    private Gl54ShellModel() {
    }

    // the models are loaded anew (Gl54Client.setup)
    static void setup() {
        HFRWavefrontObject mesh = Gl54ShellModel.mesh = Meshes.load(MESH);
        RenderType type = Gl54ShellModel.type = RenderTypes.entityCutoutCull(TEXTURE);
        for (GrenadeKind kind : GrenadeKind.values()) {
            int part = mesh.partId(kind.key);
            BulletMK4Renderer.setRenderer(Gl54Ammo.type(kind.key), (state, pose, collector) -> {
                pose.pushPose();
                // a round flies to -x there
                pose.mulPose(Axis.YP.rotationDegrees(-90F));
                pose.scale(SIZE, SIZE, SIZE);
                collector.submitCustomGeometry(pose, type, (p, buffer) -> mesh.renderPart(p, buffer, state.light, -1, part));
                pose.popPose();
            });
        }
    }
}
