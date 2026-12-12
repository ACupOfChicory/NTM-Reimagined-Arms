package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.GunHit;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// Server: a player hit by an NTM gun is not thrown back nor has their motion resent (GunHit; 26.2: markHurt and
// dealDefaultKnockback, 1.7.10: setBeenAttacked and knockBack in attackEntityFrom), and their client is told the hit was
// a gun's (the view's tilt)
@Mixin(EntityLivingBase.class)
public abstract class MixinGunHitServer {
    @WrapWithCondition(method = "attackEntityFrom", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;setBeenAttacked()V"))
    private boolean gunfeel$mark(EntityLivingBase self, @Local(argsOnly = true) DamageSource source) {
        return !GunHit.still(self, source);
    }

    @WrapWithCondition(method = "attackEntityFrom", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;knockBack(Lnet/minecraft/entity/Entity;FDD)V"))
    private boolean gunfeel$knockback(EntityLivingBase self, Entity from, float damage, double dx, double dz, @Local(argsOnly = true) DamageSource source) {
        return !GunHit.still(self, source);
    }

    @Inject(method = "attackEntityFrom", at = @At("RETURN"))
    private void gunfeel$told(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (cir.getReturnValueZ() && !self.worldObj.isRemote) GunHit.hurt(self, source);
    }
}
