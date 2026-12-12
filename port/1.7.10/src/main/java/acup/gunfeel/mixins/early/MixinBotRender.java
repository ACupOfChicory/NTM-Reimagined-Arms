package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ai.client.BotRender;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

// Client: an AI mob's frame held through its draw (BotRender; 26.2: MixinBotExtract), and the draw's numbers from it:
// the body's and the head's yaw (before rotateCorpse is called, so all that reads it takes the same), the walk's swing
// for every model drawn, no death tip when the bot plays its own fall
@Mixin(RendererLivingEntity.class)
public abstract class MixinBotRender {
    private static final String DO_RENDER = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V";

    @Inject(method = DO_RENDER, at = @At("HEAD"), require = 1)
    private void gunfeel$begin(EntityLivingBase e, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        BotRender.begin(e, partial);
    }

    @Inject(method = DO_RENDER, at = @At("RETURN"), require = 1)
    private void gunfeel$end(EntityLivingBase e, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        BotRender.end();
    }

    @WrapOperation(method = DO_RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;interpolateRotation(FFF)F", ordinal = 0), require = 1)
    private float gunfeel$bodyYaw(RendererLivingEntity self, float from, float to, float partial, Operation<Float> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) EntityLivingBase e) {
        return BotRender.bodyYaw(e, original.call(self, from, to, partial));
    }

    @WrapOperation(method = DO_RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;interpolateRotation(FFF)F", ordinal = 1), require = 1)
    private float gunfeel$headYaw(RendererLivingEntity self, float from, float to, float partial, Operation<Float> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) EntityLivingBase e) {
        return BotRender.headYaw(e, original.call(self, from, to, partial));
    }

    @WrapOperation(method = DO_RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RendererLivingEntity;renderModel(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V"),
            require = 1)
    private void gunfeel$walk(RendererLivingEntity self, EntityLivingBase e, float swing, float amount, float age, float headYaw,
            float pitch, float scale, Operation<Void> original) {
        original.call(self, e, BotRender.walkPos(e, swing), BotRender.walk(e, amount), age, headYaw, pitch, scale);
    }

    @WrapOperation(method = DO_RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void gunfeel$walkPass(ModelBase model, Entity e, float swing, float amount, float age, float headYaw, float pitch, float scale,
            Operation<Void> original) {
        original.call(model, e, BotRender.walkPos(e, swing), BotRender.walk(e, amount), age, headYaw, pitch, scale);
    }

    @WrapOperation(method = "rotateCorpse", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/EntityLivingBase;deathTime:I",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 1)
    private int gunfeel$death(EntityLivingBase e, Operation<Integer> original) {
        return BotRender.deathTime(e, original.call(e));
    }
}
