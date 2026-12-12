package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ammo.client.RubberClient;
import net.minecraft.client.entity.EntityPlayerSP;

// 26.2's MovementInputUpdateEvent, which this Forge has not: the player's input just read from the keys
@Mixin(EntityPlayerSP.class)
public abstract class MixinRubberInput {
    @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MovementInput;updatePlayerMoveState()V",
            shift = At.Shift.AFTER))
    private void gunfeel$confused(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        RubberClient.input(self.movementInput, self.isRiding());
    }
}
