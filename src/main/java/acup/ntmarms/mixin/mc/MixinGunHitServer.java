package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.ntmarms.GunHit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// Server: a player hit by an NTM gun is not thrown back nor has their motion resent (GunHit), and their client is told
// the hit was a gun's (the view's tilt)
@Mixin(LivingEntity.class)
public abstract class MixinGunHitServer {
    @WrapWithCondition(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;markHurt()V"))
    private boolean ntmarms$mark(LivingEntity self, @Local(argsOnly = true) DamageSource source) {
        return !GunHit.still(self, source);
    }

    @WrapWithCondition(method = "dealDefaultKnockback", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V"))
    private boolean ntmarms$knockback(LivingEntity self, double power, double xd, double zd, DamageSource source, float damage) {
        return !GunHit.still(self, source);
    }

    // where the hit came from, for the view's tilt: a turret's shot names nobody and a burning comes from nowhere
    @WrapOperation(method = "dealDefaultKnockback", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;indicateDamage(DD)V"))
    private void ntmarms$from(LivingEntity self, double xd, double zd, Operation<Void> tell, @Local(argsOnly = true) DamageSource source) {
        GunHit.indicate(self, source, xd, zd, (x, z) -> tell.call(self, x, z));
    }

    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void ntmarms$told(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) GunHit.hurt((LivingEntity) (Object) this, source);
    }
}
