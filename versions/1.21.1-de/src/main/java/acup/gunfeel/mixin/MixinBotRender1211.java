package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.backport.client.core.HumanoidRenderState;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotStateHolder;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1's only: 26.2 draws an AI mob from its render state, which BotAnimation.extract turns and walks; 1.21.1's render
// works these out from the mob again. A bot's body turn, head turn and walk are taken from its state (BotStateHolder),
// vanilla's tip onto its side is left out where the state has none (its own fall), and the model is posed around its
// setupAnim as 26.2's MixinBotPose does around its own. Any other mob is left as it is.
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
        HumanoidRenderState state = BotStateHolder.of(entity);
        if (state == null || !(model instanceof HumanoidModel<?> humanoid)) {
            original.call(model, entity, walkPos, walkSpeed, bob, headYaw, headPitch);
            return;
        }
        // 1.21.1's model keeps its own swim amount (prepareMobModel): it is set aside with the state's
        float swim = BotAnimation.noSwim(state);
        if (swim >= 0F) humanoid.swimAmount = 0F;
        original.call(model, entity, state.walkAnimationPos, state.walkAnimationSpeed, bob, state.yRot, headPitch);
        if (swim >= 0F) {
            BotAnimation.swimBack(humanoid, state, swim);
            humanoid.swimAmount = swim;
        }
        BotAnimation.pose(humanoid, state);
        // 1.21.1's hat is a part of its own that setupAnim set to the head's pose (26.2's sits on the head): again,
        // to the head as posed
        humanoid.hat.copyFrom(humanoid.head);
    }

    @ModifyExpressionValue(method = "setupRotations", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;deathTime:I"))
    private int gunfeel$death(int deathTime, @Local(argsOnly = true) LivingEntity entity) {
        HumanoidRenderState state = BotStateHolder.of(entity);
        return state != null && state.deathTime == 0F ? 0 : deathTime;
    }
}
