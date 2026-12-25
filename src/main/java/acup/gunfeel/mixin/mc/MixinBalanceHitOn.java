package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.BalanceFinal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// a turret's hit (MixinBalanceTurretSource) is the scheme's on a player alone: known here, before NTM's own checks of
// the hurt (LivingIncomingDamageEvent) ask the balance about it
@Mixin(LivingEntity.class)
public abstract class MixinBalanceHitOn {
    @Inject(method = "hurtServer", at = @At("HEAD"))
    private void gunfeel$on(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        BalanceFinal.hitOn((LivingEntity) (Object) this, source);
    }
}
