package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.client.render.GunItemRenderer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.ArmorInstances;
import net.minecraft.client.renderer.LightTexture;

// The guns seen in the world, in others' hands above all: DE turns every vertex of each on the CPU each frame (26.2
// has them drawn by Flywheel), which took half the frame with twenty soldiers about. Their bodies go to the GPU with
// NTM's suits (ArmorInstances); what it does not take, and the balefire's glint, is drawn DE's way.
@Mixin(value = GunItemRenderer.class, remap = false)
public abstract class MixinHeldGuns {
    @WrapOperation(method = "submit(Lcom/hbm/client/render/GunItemRenderer$Argument;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/hbm/backport/client/core/SubmitNodeCollector;IIZI)V",
            require = 1, at = @At(value = "INVOKE",
            target = "Lcom/hbm/client/render/GunItemRenderer;visitDraws(Lcom/hbm/client/render/GunItemRenderer$Argument;Lcom/hbm/client/render/GunItemRenderer$DrawVisitor;)V"))
    private void ntmarms$gpu(GunItemRenderer gun, GunItemRenderer.Argument argument, GunItemRenderer.DrawVisitor ntm, Operation<Void> original,
            @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector collector, @Local(argsOnly = true, ordinal = 0) int light) {
        if (!ArmorInstances.guns(collector)) {
            original.call(gun, argument, ntm);
            return;
        }
        GunItemRenderer.DrawVisitor ours = (index, model, parts, ops, texture, color, fullBright, balefire) -> {
            if (balefire || !ArmorInstances.takeGun(pose, model, parts, ops, texture, fullBright ? LightTexture.FULL_BRIGHT : light, color))
                ntm.accept(index, model, parts, ops, texture, color, fullBright, balefire);
        };
        original.call(gun, argument, ours);
    }
}
