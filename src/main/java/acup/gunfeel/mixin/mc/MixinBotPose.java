package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
//? if >=26 {
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.ai.client.BotAnimation;
//?}
import net.minecraft.client.model.HumanoidModel;
//? if >=26 {
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
//?}

// An AI mob's pose on top of vanilla's, in the model's parts: the hitbox read from them takes it too. The armour
// layers' models run the same setupAnim on the same state, so the armour follows. Its item is held in the hand at the
// end of the forearm (BotModel), not at the end of a straight arm. 1.21.1's model is posed from the mob, not a state:
// there these are run around the renderer's setupAnim, the armour's copy and the hand's layer (MixinBotRender1211), and
// the model only keeps its parts.
@Mixin(HumanoidModel.class)
public abstract class MixinBotPose implements acup.gunfeel.ai.client.BotPoseModel {
    //? if >=26 {
    @org.spongepowered.asm.mixin.Unique
    private float gunfeel$swim = -1F;
    //?}
    @org.spongepowered.asm.mixin.Unique
    private acup.gunfeel.ai.client.BotPoseCache.@org.jspecify.annotations.Nullable Model gunfeel$botParts;

    @Override
    public acup.gunfeel.ai.client.BotPoseCache.@org.jspecify.annotations.Nullable Model gunfeel$botParts() {
        return gunfeel$botParts;
    }

    @Override
    public void gunfeel$setBotParts(acup.gunfeel.ai.client.BotPoseCache.Model parts) {
        gunfeel$botParts = parts;
    }

    //? if >=26 {
    // Lying, vanilla's swim stroke is not run on a bot (BotAnimation.noSwim): the pose layer lies it down itself
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("HEAD"))
    private void gunfeel$noSwim(HumanoidRenderState state, CallbackInfo ci) {
        gunfeel$swim = BotAnimation.noSwim(state);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void gunfeel$bot(HumanoidRenderState state, CallbackInfo ci) {
        if (gunfeel$swim >= 0F) BotAnimation.swimBack((HumanoidModel<?>) (Object) this, state, gunfeel$swim);
        gunfeel$swim = -1F;
        BotAnimation.pose((HumanoidModel<?>) (Object) this, state);
    }

    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void gunfeel$hand(HumanoidRenderState state, HumanoidArm arm, PoseStack pose, CallbackInfo ci) {
        BotAnimation.hand(state, (HumanoidModel<?>) (Object) this, arm, pose);
    }
    //?}
}
