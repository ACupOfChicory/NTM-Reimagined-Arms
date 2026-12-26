package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.backport.client.core.HumanoidRenderState;
import com.hbm.backport.client.core.VanillaMobRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotAnimator;
import acup.gunfeel.ai.client.BotPosing;
import acup.gunfeel.ai.client.BotRenderData;
import acup.gunfeel.ai.client.BotStateHolder;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

// 1.21.1's only: 26.2 draws an AI mob from its render state, which BotAnimation.extract turns and walks; 1.21.1's render
// works these out from the mob again. A bot's body turn, head turn and walk are taken from its state (BotStateHolder),
// vanilla's tip onto its side is left out where the state has none (its own fall), and the model is posed as
// 26.2's MixinBotPose does (BotPosing). Any other mob is left as it is.
@Mixin(LivingEntityRenderer.class)
public abstract class MixinBotRender1211 {
    private static final String RENDER =
            "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V"))
    private void gunfeel$body(LivingEntityRenderer<?, ?> self, LivingEntity entity, PoseStack pose, float bob, float bodyRot,
            float partial, float scale, Operation<Void> original) {
        HumanoidRenderState state = BotStateHolder.of(entity);
        original.call(self, entity, pose, bob, state != null ? state.bodyRot : bodyRot, partial, scale);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void gunfeel$pose(EntityModel<?> model, Entity entity, float walkPos, float walkSpeed, float bob, float headYaw,
            float headPitch, Operation<Void> original) {
        BotPosing.setupAnim(model, entity, walkPos, walkSpeed, bob, headYaw, headPitch, original);
    }

    // A mob of vanilla's or another mod's has no state here (NTM's have DE's VanillaMobRenderer, MixinBotExtract): filled
    // as DE fills one, for a bot only
    @Inject(method = RENDER, at = @At("HEAD"))
    private void gunfeel$state(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        if (!(entity instanceof Mob mob) || (Object) this instanceof VanillaMobRenderer<?, ?, ?>
                || !(((LivingEntityRenderer<?, ?>) (Object) this).getModel() instanceof HumanoidModel<?>)) return;
        BotStateHolder holder = (BotStateHolder) mob;
        if (!BotAnimation.animated(mob)) {
            if (holder.gunfeel$botState() == null) return;
            holder.gunfeel$setBotState(null);
            BotAnimator.forget(mob);
            return;
        }
        HumanoidRenderState state = HumanoidRenderState.of(mob, partial, light);
        BotAnimation.extract(mob, state, partial);
        holder.gunfeel$setBotState(((BotRenderData) state).gunfeel$bot() != null ? state : null);
    }

    @ModifyExpressionValue(method = "setupRotations", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;deathTime:I"))
    private int gunfeel$death(int deathTime, @Local(argsOnly = true) LivingEntity entity) {
        HumanoidRenderState state = BotStateHolder.of(entity);
        return state != null && state.deathTime == 0F ? 0 : deathTime;
    }
}
