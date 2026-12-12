package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.FireBulletFlight;

// Both sides: the flamer's gas bullet rises as the client's stream draws it (FireBulletFlight.gasTick), its hits and
// damage on that way too; no gravity of NTM's on it
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinFlamerGas {
    @Inject(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true, target = "Lcom/hbm/entity/projectile/EntityThrowableInterp;onUpdate()V"))
    private void gunfeel$gasStep(CallbackInfo ci) {
        FireBulletFlight.gasTick((EntityBulletBaseMK4) (Object) this);
    }

    @Inject(method = "getGravityVelocity", at = @At("HEAD"), cancellable = true)
    private void gunfeel$gasFall(CallbackInfoReturnable<Double> ci) {
        if (FireBulletFlight.risingGas(((EntityBulletBaseMK4) (Object) this).config)) ci.setReturnValue(0.0);
    }
}
