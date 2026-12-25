package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.explosion.vanillant.ComposableExplosion;

import acup.gunfeel.water.WaterBlast;

// Server: an NTM explosion at water tells the players near (WaterBlastPayload), for the plume and the bubble
@Mixin(value = ComposableExplosion.class, remap = false)
public abstract class MixinWaterBlast {
    @Inject(method = "explode", at = @At("HEAD"), require = 1)
    //? if >=26 {
    private void gunfeel$water(CallbackInfoReturnable<Integer> ci) {
    //?} else {
    /*private void gunfeel$water(CallbackInfo ci) {
    *///?}
        ComposableExplosion e = (ComposableExplosion) (Object) this;
        if (!acup.gunfeel.nuke.WastePass.is(e)) WaterBlast.announce(e);
    }
}
