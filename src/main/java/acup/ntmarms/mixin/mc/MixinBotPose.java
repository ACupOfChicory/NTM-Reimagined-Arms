package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
//? if >=26 {
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.ai.client.BotAnimation;
//?}
import net.minecraft.client.model.HumanoidModel;
//? if >=26 {
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
//?}

// An AI mob's pose on top of vanilla's, in the model's parts: the hitbox read from them takes it too. The armour
// layers' models run the same setupAnim on the same state, so the armour follows. Its item is held in the hand at the
// end of the forearm (BotModel), not at the end of a straight arm. 1.21.1's model is posed from the mob, not a state:
// there these are run around every setupAnim of a humanoid model (BotPosing) and the hand's layer, and the model only
// keeps its parts.
@Mixin(HumanoidModel.class)
public abstract class MixinBotPose implements acup.ntmarms.ai.client.BotPoseModel {
    //? if >=26 {
    @org.spongepowered.asm.mixin.Unique
    private float ntmarms$swim = -1F;
    //?}
    @org.spongepowered.asm.mixin.Unique
    private acup.ntmarms.ai.client.BotPoseCache.@org.jspecify.annotations.Nullable Model ntmarms$botParts;

    @Override
    public acup.ntmarms.ai.client.BotPoseCache.@org.jspecify.annotations.Nullable Model ntmarms$botParts() {
        return ntmarms$botParts;
    }

    @Override
    public void ntmarms$setBotParts(acup.ntmarms.ai.client.BotPoseCache.Model parts) {
        ntmarms$botParts = parts;
    }

    //? if >=26 {
    // Lying, vanilla's swim stroke is not run on a bot (BotAnimation.noSwim): the pose layer lies it down itself
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("HEAD"))
    private void ntmarms$noSwim(HumanoidRenderState state, CallbackInfo ci) {
        ntmarms$swim = BotAnimation.noSwim(state);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void ntmarms$bot(HumanoidRenderState state, CallbackInfo ci) {
        if (ntmarms$swim >= 0F) BotAnimation.swimBack((HumanoidModel<?>) (Object) this, state, ntmarms$swim);
        ntmarms$swim = -1F;
        BotAnimation.pose((HumanoidModel<?>) (Object) this, state);
    }

    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void ntmarms$hand(HumanoidRenderState state, HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
        BotAnimation.hand(state, (HumanoidModel<?>) (Object) this, arm, pose);
    }
    //?}
}
