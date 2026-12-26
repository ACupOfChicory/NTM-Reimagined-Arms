package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.GunHit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1 only (delta's part): 26.2's MixinGunHitServer for 1.21.1's LivingEntity, where the server's hurt is hurt()
// (it returns false on a client) and the knockback is knockback(DDD) called from it, with no damage source of its own.
// Server: a player hit by an NTM gun is not thrown back nor has their motion resent (GunHit), and their client is told
// the hit was a gun's (the view's tilt)
@Mixin(LivingEntity.class)
public abstract class MixinGunHitServer {
    @WrapWithCondition(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;markHurt()V"))
    private boolean gunfeel$mark(LivingEntity self, @Local(argsOnly = true) DamageSource source) {
        return !GunHit.still(self, source);
    }

    @WrapWithCondition(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private boolean gunfeel$knockback(LivingEntity self, double power, double xd, double zd, @Local(argsOnly = true) DamageSource source) {
        return !GunHit.still(self, source);
    }

    // where the hit came from, for the view's tilt: a turret's shot names nobody and a burning comes from nowhere
    @WrapOperation(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;indicateDamage(DD)V"))
    private void gunfeel$from(LivingEntity self, double xd, double zd, Operation<Void> tell, @Local(argsOnly = true) DamageSource source) {
        GunHit.indicate(self, source, xd, zd, (x, z) -> tell.call(self, x, z));
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void gunfeel$told(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) GunHit.hurt((LivingEntity) (Object) this, source);
    }
}
