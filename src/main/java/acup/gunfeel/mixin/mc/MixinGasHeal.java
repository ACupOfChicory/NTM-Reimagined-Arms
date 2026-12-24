package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.gas.GasServer;
import net.minecraft.world.entity.LivingEntity;

// A heal the hunger bar gives (MixinGasFoodHeal) is withheld while a mustard dose shuts it; every other one is let be
@Mixin(LivingEntity.class)
public abstract class MixinGasHeal {
    @Inject(method = "heal", at = @At("HEAD"), cancellable = true)
    private void gunfeel$fed(float hp, CallbackInfo ci) {
        if (GasServer.hungerShut((LivingEntity) (Object) this)) ci.cancel();
    }
}
