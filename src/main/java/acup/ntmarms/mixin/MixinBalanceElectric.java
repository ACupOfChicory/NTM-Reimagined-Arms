package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;


import acup.ntmarms.BalanceArmor;

// NTM takes an electric hit on a powered chestplate five times (modifyAcceptedDamage): with the balance's armour on,
// balanceElectricPowered times instead (BalanceArmor.electricPowered). The formula takes that damage: five times made
// the Tesla Cannon's click past every set but DNS's rating.
//? if >=26 {
@Mixin(value = com.hbm.items.armor.ArmorDamageHandler.class, remap = false)
//?} else {
/*@Mixin(value = com.hbm.util.EntityDamageUtil.class, remap = false)
*///?}
public abstract class MixinBalanceElectric {
    @ModifyConstant(method = "modifyAcceptedDamage", constant = @Constant(floatValue = 5.0F), require = 1)
    private static float ntmarms$electricPowered(float ntm) {
        return BalanceArmor.electricPowered(ntm);
    }
}
