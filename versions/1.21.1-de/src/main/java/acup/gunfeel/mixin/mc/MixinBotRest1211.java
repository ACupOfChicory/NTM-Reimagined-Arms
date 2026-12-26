package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ai.client.BotPoseCache;
import acup.gunfeel.ai.client.BotPoseModel;
import acup.gunfeel.ai.client.BotPoser;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1's only: 26.2's setupAnim puts every part back at rest before it poses the model; 1.21.1's writes only some of
// their numbers (never the head's x and z). A bot's pose adds to what it finds (a hit's push, a step, a lean), so on
// parts left as the last mob had them it grew with every mob drawn: the agents' heads flew off for hundreds of blocks,
// and the model hitbox with them. Only a model that has posed a bot has its parts kept; any other is left alone.
@Mixin(HumanoidModel.class)
public abstract class MixinBotRest1211 {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void gunfeel$rest(LivingEntity entity, float walkPos, float walkSpeed, float bob, float headYaw, float headPitch, CallbackInfo ci) {
        BotPoseCache.Model parts = ((BotPoseModel) this).gunfeel$botParts();
        if (parts != null) BotPoser.toRest(parts.parts());
    }
}
