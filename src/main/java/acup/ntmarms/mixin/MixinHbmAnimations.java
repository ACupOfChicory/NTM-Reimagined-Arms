package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.HeldItemAnimations;
import com.hbm.render.anim.AnimationPlayback;

import acup.ntmarms.Arms;
import acup.ntmarms.Wiring;

/**
 * What plays in the hand, in the one place both the gun's drawing (GunRenderState) and NTM's own questions ask. The cue
 * is MixinGunClientState's, the recoil's strength MixinGunRenderState's.
 */
@Mixin(value = HeldItemAnimations.class, remap = false)
public abstract class MixinHbmAnimations {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$playing(int slot, int rail, CallbackInfoReturnable<AnimationPlayback> cir) {
        // Arms.measuring: the gun as it is with no animation playing
        if (Arms.measuring) cir.setReturnValue(null);
        else if (rail == 0 && Wiring.checks().armPreview()) cir.setReturnValue((AnimationPlayback) Wiring.checks().armPreviewAnimation());
    }
}
