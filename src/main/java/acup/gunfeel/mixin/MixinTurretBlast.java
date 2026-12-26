package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.explosion.vanillant.ComposableExplosion;

import acup.gunfeel.TurretBlasts;

// Server: an NTM blast takes its part of the turrets round it before it breaks blocks: what stood between still stands
@Mixin(value = ComposableExplosion.class, remap = false)
public abstract class MixinTurretBlast {
    @Inject(method = "explode", at = @At("HEAD"), require = 1)
    //? if >=26 {
    private void gunfeel$turrets(CallbackInfoReturnable<Integer> ci) {
    //?} else {
    /*private void gunfeel$turrets(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
    *///?}
        TurretBlasts.ntm((ComposableExplosion) (Object) this);
    }
}
