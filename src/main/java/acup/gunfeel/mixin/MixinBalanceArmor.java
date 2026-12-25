package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.handler.resistance.DamageResistanceHandler;

import acup.gunfeel.BalanceArmor;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// The balance's armour (BalanceArmor): where NTM takes its threshold and resistance off a hit, the combat sets'
// formula C replaces NTM's result for bullets, beams and blasts. The hit's damage is taken at the head, whatever NTM
// does with its argument before it returns. NTM's early check (refuses, from LivingIncomingDamageEvent) calls a hit off
// when its threshold or resistance would leave nothing: the balance's hits it refuses none (its armour's own check
// before it, ArmorDamageHandler.filterAttack: Trenchmaster's block and the rest, stays).
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinBalanceArmor {
    @Unique private static float gunfeel$amount;

    @Inject(method = "refuses", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$allows(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Boolean> cir) {
        if (BalanceArmor.covers(entity, source)) cir.setReturnValue(false);
    }

    @Inject(method = "reduce", at = @At("HEAD"))
    private static void gunfeel$amount(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Float> cir) {
        gunfeel$amount = amount;
    }

    @Inject(method = "reduce", at = @At("RETURN"), cancellable = true)
    private static void gunfeel$balance(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Float> cir) {
        float ntm = cir.getReturnValueF();
        float out = BalanceArmor.apply(entity, source, gunfeel$amount, pierceDT, pierce, ntm);
        if (out != ntm) cir.setReturnValue(out);
    }
}
