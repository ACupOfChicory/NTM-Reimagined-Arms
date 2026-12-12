package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.util.DamageResistanceHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceArmor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The balance's armour (BalanceArmor): where NTM takes its threshold and resistance off a hit, the combat sets'
// formula C replaces NTM's result for bullets, beams and blasts. The hit's damage is taken at the head: NTM takes its
// threshold off the same local before it returns. NTM's early check (LivingAttackEvent) calls a hit off when its
// threshold or resistance would leave nothing: for the balance's hits that check sees no threshold and no resistance
// (the armour's own check, ArmorFSB.handleAttack: Trenchmaster's block and the rest, stays).
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinBalanceArmor {
    @Unique private static float gunfeel$amount;

    @WrapOperation(method = "onEntityAttacked", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/DamageResistanceHandler;getDTDR(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FFF)[F"), require = 1)
    private float[] gunfeel$allows(EntityLivingBase entity, DamageSource source, float amount, float pierceDT, float pierce, Operation<float[]> original) {
        // the client asks the event too (a player hit by hand); the hurt itself is the server's
        if (!entity.worldObj.isRemote && BalanceArmor.covers(entity, source)) return new float[] {0F, 0F};
        return original.call(entity, source, amount, pierceDT, pierce);
    }

    @Inject(method = "calculateDamage", at = @At("HEAD"), require = 1)
    private static void gunfeel$amount(EntityLivingBase entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Float> cir) {
        gunfeel$amount = amount;
    }

    @Inject(method = "calculateDamage", at = @At("RETURN"), cancellable = true, require = 3)
    private static void gunfeel$balance(EntityLivingBase entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Float> cir) {
        float ntm = cir.getReturnValueF();
        float out = BalanceArmor.apply(entity, source, gunfeel$amount, pierceDT, pierce, ntm);
        if (out != ntm) cir.setReturnValue(out);
    }
}
