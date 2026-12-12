package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.GunHitClient;
import net.minecraft.entity.EntityLivingBase;

/** The game tells the client of a hit (the entity status 2): the one GunHitClient had marked is no longer the last. */
@Mixin(EntityLivingBase.class)
public abstract class MixinHurtStatus {
    @Inject(method = "handleHealthUpdate(B)V", at = @At("HEAD"))
    private void gunfeel$hurt(byte status, CallbackInfo ci) {
        if (status == 2) GunHitClient.hurt((EntityLivingBase) (Object) this);
    }
}
