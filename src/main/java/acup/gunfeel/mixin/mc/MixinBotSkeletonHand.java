package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ai.client.BotAnimation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.world.entity.HumanoidArm;

// A skeleton's hand has code of its own in place of the biped's: a bot's item through a throw as MixinBotPose has it.
@Mixin(SkeletonModel.class)
public abstract class MixinBotSkeletonHand {
    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/SkeletonRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void gunfeel$hand(SkeletonRenderState state, HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
        BotAnimation.hand(state, (HumanoidModel<?>) (Object) this, arm, pose);
    }
}
