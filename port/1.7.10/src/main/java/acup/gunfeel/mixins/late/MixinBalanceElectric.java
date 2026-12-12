package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.hbm.util.DamageResistanceHandler;

import acup.gunfeel.BalanceArmor;

// NTM takes an electric hit on a powered chestplate five times: with the balance's armour on, balanceElectricPowered
// times instead (BalanceArmor.electricPowered). The formula takes that damage: five times made the Tesla Cannon's click
// past every set but DNS's rating.
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinBalanceElectric {
    @ModifyConstant(method = "onEntityDamaged", constant = @Constant(floatValue = 5F), require = 1)
    private float gunfeel$electricPowered(float ntm) {
        return BalanceArmor.electricPowered(ntm);
    }
}
