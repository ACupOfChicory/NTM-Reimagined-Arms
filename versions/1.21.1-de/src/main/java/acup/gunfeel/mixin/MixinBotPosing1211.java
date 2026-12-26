package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.backport.client.core.HumanoidRenderState;

import acup.gunfeel.ai.client.BotAnimation;
import acup.gunfeel.ai.client.BotPosing;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1's only: a bot's pose at the end of the biped's own setupAnim, as 26.2's MixinBotPose has it: a mob's own model
// goes on from there (a zombie's arms held out), and the pose is worked out from vanilla's biped, the same for every mob.
@Mixin(HumanoidModel.class)
public abstract class MixinBotPosing1211 implements BotPosing.Posed {
    @Unique
    private @Nullable HumanoidRenderState gunfeel$posing;
    @Unique
    private float gunfeel$swim = -1F;

    @Override
    public void gunfeel$posing(@Nullable HumanoidRenderState state, float swim) {
        gunfeel$posing = state;
        gunfeel$swim = swim;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void gunfeel$bot(LivingEntity entity, float walkPos, float walkSpeed, float bob, float headYaw, float headPitch,
            CallbackInfo ci) {
        HumanoidRenderState state = gunfeel$posing;
        if (state == null) return;
        if (gunfeel$swim >= 0F) BotAnimation.swimBack((HumanoidModel<?>) (Object) this, state, gunfeel$swim);
        BotAnimation.pose((HumanoidModel<?>) (Object) this, state);
    }
}
