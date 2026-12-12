package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ModelPoseCapture;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/**
 * The pose a mob is drawn in, for the model hitboxes: its model, then the passes over it that add to its shape (armour,
 * wool, eyes; not the enchantment's glint nor the red of a hurt mob, the same model drawn again).
 */
@Mixin(RendererLivingEntity.class)
public abstract class MixinLivingModelHits {
    private static final String DO_RENDER = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V";
    private static final String RENDER = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V";
    private static final String RENDER_MODEL = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;renderModel(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V";

    @Shadow
    protected ModelBase mainModel;

    @Inject(method = DO_RENDER, at = @At("HEAD"))
    private void gunfeel$begin(EntityLivingBase mob, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        ModelPoseCapture.begin(mob, mainModel, getClass(), x, y, z, partial);
    }

    @ModifyArg(method = DO_RENDER, index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;rotateCorpse(Lnet/minecraft/entity/EntityLivingBase;FFF)V"))
    private float gunfeel$turned(float bodyYaw) {
        ModelPoseCapture.turned(bodyYaw);
        return bodyYaw;
    }

    @Inject(method = DO_RENDER, at = @At(value = "INVOKE", target = RENDER_MODEL))
    private void gunfeel$model(EntityLivingBase mob, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        ModelPoseCapture.model();
    }

    @Inject(method = DO_RENDER, at = @At(value = "INVOKE", target = RENDER_MODEL, shift = At.Shift.AFTER))
    private void gunfeel$modelDone(EntityLivingBase mob, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        ModelPoseCapture.done();
    }

    // the first call in the loop of passes is the pass, the second its overlay (leather's uncoloured parts)
    @WrapOperation(method = DO_RENDER, at = {@At(value = "INVOKE", target = RENDER, ordinal = 0), @At(value = "INVOKE", target = RENDER, ordinal = 1)})
    private void gunfeel$pass(ModelBase model, Entity mob, float swing, float amount, float age, float yaw, float pitch, float scale,
            Operation<Void> draw) {
        ModelPoseCapture.pass(model);
        draw.call(model, mob, swing, amount, age, yaw, pitch, scale);
        ModelPoseCapture.done();
    }

    @Inject(method = DO_RENDER, at = @At("RETURN"))
    private void gunfeel$end(EntityLivingBase mob, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        ModelPoseCapture.end();
    }
}
