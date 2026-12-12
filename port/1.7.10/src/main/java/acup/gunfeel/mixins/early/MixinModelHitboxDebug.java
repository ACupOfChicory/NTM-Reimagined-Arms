package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ModelHitDebug;
import acup.gunfeel.ModelPoseCapture;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/** The model hitboxes at the game's dispatcher: F3+B's box of a mob, and the mobs whose renderer is no RendererLivingEntity. */
@Mixin(RenderManager.class)
public abstract class MixinModelHitboxDebug {
    @Inject(method = "renderDebugBoundingBox(Lnet/minecraft/entity/Entity;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void gunfeel$box(Entity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        if (ModelHitDebug.defer(entity, x, y, z)) ci.cancel();
    }

    @WrapOperation(method = "func_147939_a(Lnet/minecraft/entity/Entity;DDDFFZ)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/Render;doRender(Lnet/minecraft/entity/Entity;DDDFF)V"))
    private void gunfeel$plain(Render renderer, Entity entity, double x, double y, double z, float yaw, float partial, Operation<Void> draw) {
        if (!(entity instanceof EntityLivingBase mob) || renderer instanceof RendererLivingEntity) {
            draw.call(renderer, entity, x, y, z, yaw, partial);
            return;
        }
        ModelPoseCapture.beginPlain(mob, renderer, x, y, z, partial);
        try {
            draw.call(renderer, entity, x, y, z, yaw, partial);
        } finally {
            ModelPoseCapture.end();
        }
    }
}
