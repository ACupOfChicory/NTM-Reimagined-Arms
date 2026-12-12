package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.items.food.ItemFlask;

import acup.gunfeel.BalanceKit;

// The balance's shield (BalanceKit): a shield flask can no longer be drunk once the flasks alone reach the cap (NTM:
// 100 of its count), and it tops the shield up by the balance's flask (NTM: 5). NTM's own count still goes up by 5.
@Mixin(value = ItemFlask.class, remap = false)
public abstract class MixinBalanceShieldFlask {
    @ModifyConstant(method = "onItemRightClick", constant = @Constant(floatValue = 100F), require = 1, remap = true)
    private float gunfeel$limit(float ntm) {
        return BalanceKit.shieldOn() ? BalanceKit.flaskLimit(BalanceKit.shield()) : ntm;
    }

    // NTM's one local of 5: read for its count first, for the shield second
    @ModifyVariable(method = "onEaten", at = @At(value = "LOAD", ordinal = 1), ordinal = 0, require = 1, remap = true)
    private float gunfeel$topUp(float ntm) {
        return BalanceKit.shieldOn() ? BalanceKit.shield().flask() : ntm;
    }
}
