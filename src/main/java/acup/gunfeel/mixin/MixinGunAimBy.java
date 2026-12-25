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

// MixinGunAim for the guns whose places move: HipPlace.
@Mixin(targets = "com.hbm.render.item.weapon.sedna.GunRenderDefinition$AimBy", remap = false)
public abstract class MixinGunAimBy {
    @Shadow
    @Final
    private GunRenderDefinition.Drive restX, restY, restZ, aimX, aimY, aimZ;

    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void gunfeel$hip(@Coerce Object live, CallbackInfo ci) {
        GunRenderDefinition.Drawing d = (GunRenderDefinition.Drawing) live;
        if (HipPlace.placed(d.stack(), d.pose(), restX.at(d), restY.at(d), restZ.at(d), aimX.at(d), aimY.at(d), aimZ.at(d))) ci.cancel();
    }
}
//?}
