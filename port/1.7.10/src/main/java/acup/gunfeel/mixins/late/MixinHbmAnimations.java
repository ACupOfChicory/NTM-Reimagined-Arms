package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.render.anim.HbmAnimations;

import acup.gunfeel.Arms;
import acup.gunfeel.ModelRecoil;
import acup.gunfeel.Wiring;

@Mixin(value = HbmAnimations.class, remap = false)
public abstract class MixinHbmAnimations {
    // Arms.measuring: the gun as it is with no animation playing
    @Inject(method = "getRelevantAnim(I)Lcom/hbm/render/anim/HbmAnimations$Animation;", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$still(int index, CallbackInfoReturnable<HbmAnimations.Animation> cir) {
        if (Arms.measuring) cir.setReturnValue(null);
        else if (index == 0 && Wiring.checks().armPreview()) cir.setReturnValue((HbmAnimations.Animation) Wiring.checks().armPreviewAnimation());
    }

    @Inject(method = "getRelevantTransformation(Ljava/lang/String;I)[D", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$previewBus(String bus, int index, CallbackInfoReturnable<double[]> cir) {
        if (!Arms.measuring && index == 0 && Wiring.checks().armPreview()) cir.setReturnValue(Wiring.checks().armPreviewTransform(bus));
    }

    // NTM's own "RECOIL" animation bus toned down in first person; the spring kick replaces most of it.
    @Inject(method = "getRelevantTransformation(Ljava/lang/String;I)[D", at = @At("RETURN"), cancellable = true)
    private static void gunfeel$recoilBus(String bus, int index, CallbackInfoReturnable<double[]> cir) {
        float strength = "RECOIL".equals(bus) ? ModelRecoil.ntmShare() : 1F;
        double[] t = cir.getReturnValue();
        if (strength == 1F || t == null) return;
        double[] scaled = t.clone();
        for (int i = 0; i < Math.min(3, scaled.length); i++) scaled[i] *= strength;
        cir.setReturnValue(scaled);
    }
}
