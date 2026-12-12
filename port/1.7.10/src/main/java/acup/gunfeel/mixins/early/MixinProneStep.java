package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.Prone;
import net.minecraft.client.entity.EntityPlayerSP;

// Client: a lying player goes at the sneaking pace, as 26.2's crawl (which is the game's own there); too slow to sprint.
// The sneak key held as well slows it no further and does not lower its eyes: they are at the crawl's height already.
@Mixin(EntityPlayerSP.class)
public abstract class MixinProneStep {
    @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MovementInput;updatePlayerMoveState()V",
            shift = At.Shift.AFTER))
    private void gunfeel$crawl(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        if (self.movementInput.sneak || !Prone.lying(self)) return;
        self.movementInput.moveStrafe *= 0.3F;
        self.movementInput.moveForward *= 0.3F;
    }

    @ModifyExpressionValue(method = "onLivingUpdate", at = @At(value = "FIELD", target = "Lnet/minecraft/util/MovementInput;sneak:Z", ordinal = 0))
    private boolean gunfeel$eyes(boolean sneak) {
        return sneak && !Prone.lying((EntityPlayerSP) (Object) this);
    }
}
