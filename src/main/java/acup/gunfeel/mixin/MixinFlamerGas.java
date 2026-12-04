package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.FireBulletFlight;

/** Both sides: the gas bullet's rising sweep owns damage and impacts too. */
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinFlamerGas {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lcom/hbm/entity/projectile/EntityThrowableInterp;tick()V"))
    private void gunfeel$gasStep(CallbackInfo ci) {
        FireBulletFlight.gasTick((EntityBulletBaseMK4) (Object) this);
    }

    @Inject(method = "getGravityVelocity", at = @At("HEAD"), cancellable = true)
    private void gunfeel$gasFall(CallbackInfoReturnable<Double> ci) {
        if (FireBulletFlight.risingGas(((EntityBulletBaseMK4) (Object) this).config)) ci.setReturnValue(0.0);
    }
}
