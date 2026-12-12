package acup.gunfeel.mixin;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.client.render.ArmorWorldRenderer;
import com.hbm.render.loader.HFRWavefrontObject;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ArmorInstances;
import acup.gunfeel.ModelPoseCapture;
import acup.gunfeel.NtmMeshHits;
import acup.gunfeel.ai.client.BotModel;
import acup.gunfeel.ai.client.SuitBend;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;

// NTM fits a suit's own mesh (HEV, T-51 and the rest) to the limb under it by the limb's largest box of its own: the
// boot's sole goes to that box's bottom. The FBI agent's and the test dummy's legs and arms are split (BotModel): the
// thigh is the leg's own box, the shin its child, so the legs and boots sat 6 px up, on the knees. The fit measures the
// whole straight limb instead; the mesh is posed by the limb itself.
//
// On such a limb the mesh bends with it (SuitBend): cut at the knee or the elbow, what is below goes with the shin or
// the forearm, nothing across the cut (the owner's, 12-11). A straight limb's piece and a bent one's halves are drawn by
// the GPU (ArmorInstances) and measured for the hits as pieces of their own (NtmMeshHits.group).
@Mixin(value = ArmorWorldRenderer.class, remap = false)
public abstract class MixinBotSuitFit {
    //? if >=26 {
    private static final String LIMB = "limb(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "ILcom/hbm/render/loader/HFRWavefrontObject;Lnet/minecraft/client/model/geom/ModelPart;"
            + "Lcom/hbm/client/render/ArmorWorldRenderer$Bone;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;"
            + "Lnet/minecraft/resources/Identifier;IFII)V";
    private static final String ENTER = "Lcom/hbm/client/render/ArmorWorldRenderer;enterFrame(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart;Lcom/hbm/client/render/ArmorWorldRenderer$Bone;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V";
    private static final String SUBMIT = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V";
    //?} else {
    /*// DE's: its backported collector and humanoid state, ResourceLocation
    private static final String LIMB = "limb(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/hbm/backport/client/core/SubmitNodeCollector;"
            + "ILcom/hbm/render/loader/HFRWavefrontObject;Lnet/minecraft/client/model/geom/ModelPart;"
            + "Lcom/hbm/client/render/ArmorWorldRenderer$Bone;Lcom/hbm/backport/client/core/HumanoidRenderState;"
            + "Lnet/minecraft/resources/ResourceLocation;IFII)V";
    private static final String ENTER = "Lcom/hbm/client/render/ArmorWorldRenderer;enterFrame(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart;Lcom/hbm/client/render/ArmorWorldRenderer$Bone;Lcom/hbm/backport/client/core/HumanoidRenderState;)V";
    private static final String SUBMIT = "Lcom/hbm/backport/client/core/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/backport/client/core/SubmitNodeCollector$CustomGeometryRenderer;)V";
    *///?}

    /** the pose a split limb's mesh is entered from (its parent's), on the render thread; set only while gunfeel$split */
    @Unique
    private static final Matrix4f gunfeel$parent = new Matrix4f();
    @Unique
    private static boolean gunfeel$split;
    /** a bent limb's joint, for the submit at hand only */
    @Unique
    private static final Matrix4f gunfeel$turn = new Matrix4f();
    @Unique
    private static final org.joml.Vector3f gunfeel$pivot = new org.joml.Vector3f();

    @ModifyVariable(method = "fit", at = @At("HEAD"), argsOnly = true, require = 1)
    private static ModelPart gunfeel$wholeLimb(ModelPart limb) {
        return BotModel.whole(limb, ModelPoseCapture.ACCESS);
    }

    @WrapOperation(method = LIMB, require = 1, at = @At(value = "INVOKE",
            target = ENTER))
    private static void gunfeel$enter(PoseStack pose, ModelPart limb, ArmorWorldRenderer.Bone bone, HumanoidRenderState state, Operation<Void> original) {
        gunfeel$split = BotModel.lower(limb) != null && state.entityType != net.minecraft.world.entity.EntityTypes.ARMOR_STAND;
        if (gunfeel$split) gunfeel$parent.set(pose.last().pose());
        original.call(pose, limb, bone, state);
    }

    @WrapOperation(method = LIMB, require = 1, at = @At(value = "INVOKE",
            target = SUBMIT))
    private static void gunfeel$bend(SubmitNodeCollector collector, PoseStack pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer,
            Operation<Void> original, @Local(argsOnly = true) HFRWavefrontObject mesh, @Local(argsOnly = true) ModelPart limb,
            @Local(argsOnly = true) ArmorWorldRenderer.Bone bone, @Local(argsOnly = true, ordinal = 1) int group,
            @Local(argsOnly = true, ordinal = 2) int light, @Local(argsOnly = true, ordinal = 3) int tint) {
        boolean split = gunfeel$split;
        gunfeel$split = false;
        if (!split || !SuitBend.on || !SuitBend.bent(gunfeel$parent, limb, pose.last().pose(), gunfeel$turn, gunfeel$pivot)) {
            // a straight limb: its piece drawn by the GPU (ArmorInstances); where the hits on the model are taken it is
            // still submitted, to be measured only
            if (!ArmorInstances.take(pose, type, mesh, group, light, tint, renderer)) original.call(collector, pose, type, renderer);
            else if (NtmMeshHits.measuring()) original.call(collector, pose, type, ArmorInstances.measure(mesh, group));
            return;
        }
        // a bent one: two rigid halves, the lower turned on the joint; by the GPU, and measured each as a straight piece
        boolean smoothing = mesh.smoothing();
        var piece = mesh.groups[group];
        SuitBend.Cut cut = SuitBend.cut(piece, smoothing, gunfeel$pivot.y);
        if (SuitBend.capture == null && ArmorInstances.takeHalves(pose, type, cut.upper(), cut.lower(), smoothing, gunfeel$turn, light, tint, renderer)) {
            if (NtmMeshHits.measuring()) {
                if (cut.upper() != null) original.call(collector, pose, type, ArmorInstances.measure(cut.upper()));
                if (cut.lower() != null) {
                    pose.pushPose();
                    pose.mulPose(gunfeel$turn);
                    original.call(collector, pose, type, ArmorInstances.measure(cut.lower()));
                    pose.popPose();
                }
            }
            return;
        }
        // NTM's way, on the CPU (a shader pack, the inventory's picture, the stand's record)
        SuitBend.Drawing drawing = SuitBend.Drawing.take();
        drawing.turn.set(gunfeel$turn);
        drawing.pivot.set(gunfeel$pivot);
        original.call(collector, pose, type, drawing.of(cut, piece, bone.name(), light, tint, smoothing));
    }
}
