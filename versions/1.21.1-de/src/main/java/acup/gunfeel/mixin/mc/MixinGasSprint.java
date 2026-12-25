package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.gas.client.GasClient;
import net.minecraft.client.player.LocalPlayer;

// 1.21.1's copy (the shared one is 26.2's): chlorine, no sprint while the server says so (a dose of it on the player).
// 1.21.1 has no shouldStopRunSprinting: a run is stopped at the end of aiStep instead, before the tick tells the
// server, and canStartSprinting keeps it from starting again.
@Mixin(LocalPlayer.class)
public abstract class MixinGasSprint {
    @Inject(method = "canStartSprinting", at = @At("RETURN"), cancellable = true)
    private void gunfeel$gasNoStart(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && GasClient.noSprint()) cir.setReturnValue(false);
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void gunfeel$gasStop(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        // a fast swim is a sprint too, and 26.2 asks shouldStopRunSprinting on land alone: chlorine leaves it
        if (self.isSprinting() && !self.isSwimming() && GasClient.noSprint()) self.setSprinting(false);
    }
}
