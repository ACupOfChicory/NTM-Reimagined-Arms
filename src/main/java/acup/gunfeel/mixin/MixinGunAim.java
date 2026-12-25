package acup.gunfeel.mixin;

//? if >=26 {
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.item.weapon.sedna.GunRenderDefinition;

import acup.gunfeel.HipPlace;

// The step of a gun's description that places it between the hip and the eye: HipPlace.
@Mixin(targets = "com.hbm.render.item.weapon.sedna.GunRenderDefinition$Aim", remap = false)
public abstract class MixinGunAim {
    @Shadow
    @Final
    private double restX, restY, restZ, aimX, aimY, aimZ;

    // the drawing is NTM's private class behind a public interface
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void gunfeel$hip(@Coerce Object live, CallbackInfo ci) {
        GunRenderDefinition.Drawing d = (GunRenderDefinition.Drawing) live;
        if (HipPlace.placed(d.stack(), d.pose(), restX, restY, restZ, aimX, aimY, aimZ)) ci.cancel();
    }
}
//?}
