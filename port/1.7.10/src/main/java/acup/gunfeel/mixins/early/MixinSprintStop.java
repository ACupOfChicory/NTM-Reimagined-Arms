package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.SprintFire;
import net.minecraft.client.entity.EntityPlayerSP;

// Client: no sprint while the gun in hand aims or a fire key is held, when its sprintFireDelay is on (SprintFire): after
// the game's own starts and stops of the sprint, before the tick's movement (26.2: shouldStopRunSprinting)
@Mixin(EntityPlayerSP.class)
public abstract class MixinSprintStop {
    @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/AbstractClientPlayer;onLivingUpdate()V"))
    private void gunfeel$fireStopsSprint(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        if (self.isSprinting() && SprintFire.stopsSprint(self)) self.setSprinting(false);
    }
}
