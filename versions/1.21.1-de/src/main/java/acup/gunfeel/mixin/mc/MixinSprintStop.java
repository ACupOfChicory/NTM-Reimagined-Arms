package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.SprintFire;
import net.minecraft.client.player.LocalPlayer;

// 1.21.1-de's copy of the shared MixinSprintStop: 1.21.1's LocalPlayer has no shouldStopRunSprinting, so the sprint
// already running stops at the end of aiStep instead, before the tick sends the state to the server (as alpha's
// MixinGasSprint of the node). canStartSprinting is 26.2's.
// sprintFireDelay: no sprint while an NTM gun's fire key is held or it aims, so the delay after a sprint can run out
// (as TaCZ). The server's rule; SprintFire.stopsSprint says when.
@Mixin(LocalPlayer.class)
public abstract class MixinSprintStop {
    @Inject(method = "canStartSprinting", at = @At("RETURN"), cancellable = true)
    private void gunfeel$noStart(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && SprintFire.stopsSprint((LocalPlayer) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void gunfeel$stop(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        // a fast swim is a sprint too, and 26.2 asks shouldStopRunSprinting on land alone: firing under water leaves it
        if (self.isSprinting() && !self.isSwimming() && SprintFire.stopsSprint(self)) self.setSprinting(false);
    }
}
