package acup.ntmarms.mixin;

import acup.ntmarms.NtmMeshHits;
import acup.ntmarms.smoke.client.SmokeLights;
import com.hbm.backport.client.core.ImmediateSubmitNodeCollector;
import com.hbm.backport.client.core.SubmitNodeCollector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// 1.21.1 only (delta's part; the old port's): what DE's renderers submit is drawn at once by ImmediateSubmitNodeCollector,
// inside the entity's frame. A custom geometry (and a model, which DE submits as one) is read as 26.2's
// SubmitNodeCollection hands it to NtmMeshHits.wrap; a light is kept for the smoke too (SmokeLights).
@Mixin(value = ImmediateSubmitNodeCollector.class, remap = false)
public abstract class MixinBackportGeometryHits {
    @WrapOperation(method = "submitCustomGeometry", at = @At(value = "INVOKE",
            target = "Lcom/hbm/backport/client/core/SubmitNodeCollector$CustomGeometryRenderer;render(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"),
            require = 1)
    private void ntmarms$geometry(SubmitNodeCollector.CustomGeometryRenderer renderer, PoseStack.Pose pose, VertexConsumer buffer,
            Operation<Void> original, @Local(argsOnly = true) RenderType type) {
        // the smoke and flash of the gun in the hands wait for a shader pack's picture
        if (acup.ntmarms.MuzzleOverPack.keep(pose, type, renderer)) return;
        original.call(SmokeLights.wrap(NtmMeshHits.wrap(renderer, type), renderer, type), pose, buffer);
    }
}
