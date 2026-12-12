package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.NtmMeshHits;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

// 1.21.1 only (delta's part): 26.2's marks the dragon's model as the render state's primary (EnderDragonRenderer goes
// round LivingEntityRenderer). 1.21.1's EnderDragonRenderer.render draws its DragonModel up to three times a frame
// (checked with javap against NeoForge 21.1.249): dying, the explosion's alpha (renderToBuffer with a color) and the
// body as a decal, else the body; then the eyes. The body's draws (renderToBuffer without a color: ordinal 0, the
// decal, and 1) are the main model with the dragon's texture, as on 26.2; the explosion's and the eyes' are not taken.
@Mixin(EnderDragonRenderer.class)
public abstract class MixinDragonModelHit {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    private static final String BODY = "Lnet/minecraft/client/renderer/entity/EnderDragonRenderer$DragonModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V";
    private static final String TINTED = "Lnet/minecraft/client/renderer/entity/EnderDragonRenderer$DragonModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V";

    @WrapOperation(method = RENDER, at = {@At(value = "INVOKE", target = BODY, ordinal = 0), @At(value = "INVOKE", target = BODY, ordinal = 1)})
    private void gunfeel$body(EnderDragonRenderer.DragonModel model, PoseStack pose, VertexConsumer consumer, int light, int overlay,
            Operation<Void> original, @Local(argsOnly = true) EnderDragon dragon) {
        if (!NtmMeshHits.active()) { original.call(model, pose, consumer, light, overlay); return; }
        NtmMeshHits.primary(((EnderDragonRenderer) (Object) this).getTextureLocation(dragon), false, true);
        try { original.call(model, pose, consumer, light, overlay); }
        finally { NtmMeshHits.primary(null, false, false); }
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = BODY, ordinal = 2))
    private void gunfeel$eyes(EnderDragonRenderer.DragonModel model, PoseStack pose, VertexConsumer consumer, int light, int overlay,
            Operation<Void> original) {
        NtmMeshHits.suspend(true);
        try { original.call(model, pose, consumer, light, overlay); }
        finally { NtmMeshHits.suspend(false); }
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = TINTED))
    private void gunfeel$explosion(EnderDragonRenderer.DragonModel model, PoseStack pose, VertexConsumer consumer, int light, int overlay,
            int color, Operation<Void> original) {
        NtmMeshHits.suspend(true);
        try { original.call(model, pose, consumer, light, overlay, color); }
        finally { NtmMeshHits.suspend(false); }
    }
}
