package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.client.GasClient;
import net.minecraft.client.entity.EntityPlayerSP;

// Client: a player with a dose of chlorine does not sprint (the server asked: GasClient.noSprint); a sprint already on
// ends. Not applied: sprinting in the gas as ever.
@Mixin(EntityPlayerSP.class)
public abstract class MixinGasSprint {
    @Inject(method = "onLivingUpdate", at = @At("HEAD"))
    private void gunfeel$end(CallbackInfo ci) {
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        if (GasClient.noSprint() && self.isSprinting()) self.setSprinting(false);
    }

    @WrapOperation(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setSprinting(Z)V"))
    private void gunfeel$start(EntityPlayerSP self, boolean sprint, Operation<Void> original) {
        if (!sprint || !GasClient.noSprint()) original.call(self, sprint);
    }
}
