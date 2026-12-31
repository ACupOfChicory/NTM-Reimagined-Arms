package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.lib.ModifiedDamageSource;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.ntmarms.BalanceFinal;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// a hit with NTM's own knockback throws a body up by the game's limit since NTM NEXT 1.0.5, twice as high as before at
// a multiplier of 1: with the balance on, the limit it was made with (BalanceFinal.knockLift)
@Mixin(LivingEntity.class)
public abstract class MixinBalanceKnockLift {
    @WrapOperation(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(DD)D"))
    private double ntmarms$lift(double limit, double lift, Operation<Double> original, @Local(argsOnly = true) DamageSource source) {
        double limited = original.call(limit, lift);
        return source instanceof ModifiedDamageSource hit ? BalanceFinal.knockLift(lift, limited, hit.knockbackMultiplier) : limited;
    }
}
