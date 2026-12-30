package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.HandNearPack;

// Iris draws the hands before a shader pack lights the solid things: a gun's far part is made known to the pack as the
// hand between the two (HandNearPack).
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pathways.HandRenderer", remap = false)
public abstract class MixinIrisHand {
    @Inject(method = "renderSolid", at = @At("TAIL"), require = 0)
    private void gunfeel$drawn(CallbackInfo ci) {
        HandNearPack.drawn();
    }
}
