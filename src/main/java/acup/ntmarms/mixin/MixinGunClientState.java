package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.weapon.GunClientState;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import acup.ntmarms.NtmAnimState;
import acup.ntmarms.Wiring;
import net.minecraft.world.entity.player.Player;

/** The cue: the animation the gun in the hand was told of last, and how long ago. */
@Mixin(value = GunClientState.class, remap = false)
public abstract class MixinGunClientState {
    // the name of the animation that plays, for the hands (PlayingName); before NTM puts it in, if the gun has it
    @Inject(method = "recordAnimation", at = @At("HEAD"))
    private static void ntmarms$started(Player player, GunAnimation type, int config, CallbackInfo ci) {
        if (config == 0) NtmAnimState.started(type);
    }

    @Inject(method = "getLastAnimation", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$previewCue(int config, CallbackInfoReturnable<GunAnimation> cir) {
        if (config == 0 && Wiring.checks().armPreview()) cir.setReturnValue((GunAnimation) Wiring.checks().armPreviewType());
    }

    @Inject(method = "getAnimationAge", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$previewAge(int config, CallbackInfoReturnable<Integer> cir) {
        if (config == 0 && Wiring.checks().armPreview()) cir.setReturnValue(Wiring.checks().armPreviewMillis() / 50);
    }
}
