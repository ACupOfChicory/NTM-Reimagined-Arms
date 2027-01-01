package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.render.ArmorHeadRenderer;

import acup.ntmarms.NtmMeshHits;

// NTM's gas masks, goggles and hats are models of its own, drawn in the armour's place: while one is drawn, what is taken for
// the hitbox is head gear (LayerParts.HEAD_GEAR). By their parts' names alone a shot on a mask was a shot on the body, and the
// head's zone grew around it as around a helmet nobody had seen drawn.
@Mixin(value = ArmorHeadRenderer.class, remap = false)
public abstract class MixinHeadGearHits {
    @Inject(method = "submit", at = @At("HEAD"))
    private static void ntmarms$worn(CallbackInfoReturnable<Boolean> ci) {
        NtmMeshHits.headGear(true);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private static void ntmarms$drawn(CallbackInfoReturnable<Boolean> ci) {
        NtmMeshHits.headGear(false);
    }

    // a mask fitted to a helmet as its upgrade
    @Inject(method = "submitAttachment", at = @At("HEAD"))
    private static void ntmarms$fitted(CallbackInfo ci) {
        NtmMeshHits.headGear(true);
    }

    @Inject(method = "submitAttachment", at = @At("RETURN"))
    private static void ntmarms$fittedDrawn(CallbackInfo ci) {
        NtmMeshHits.headGear(false);
    }
}
