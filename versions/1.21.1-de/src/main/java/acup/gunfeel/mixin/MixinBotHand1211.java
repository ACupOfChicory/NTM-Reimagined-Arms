package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.backport.client.core.HumanoidRenderState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotStateHolder;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1's only: 26.2's MixinBotPose puts a bot's item at the end of its forearm after translateToHand, which takes the
// state there; 1.21.1's takes none, so it is done where the layer calls it, the mob known.
@Mixin(ItemInHandLayer.class)
public abstract class MixinBotHand1211 {
    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void gunfeel$hand(ArmedModel model, HumanoidArm arm, PoseStack pose, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity entity) {
        original.call(model, arm, pose);
        HumanoidRenderState state = BotStateHolder.of(entity);
        if (state != null && model instanceof HumanoidModel<?> humanoid) BotAnimation.hand(state, humanoid, arm, pose);
    }
}
