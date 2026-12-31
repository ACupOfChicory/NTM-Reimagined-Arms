package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ModInsertItem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.BalanceKit;

// The balance's inserts (BalanceKit): an insert takes at most balance.inserts.bullets off a bullet, in the hit and in
// its tooltips; its damage and blast shares are NTM's.
@Mixin(value = ModInsertItem.class, remap = false)
public abstract class MixinBalanceInsert {
    @ModifyExpressionValue(method = {"modDamage", "addSpecificTooltip", "addDescription"},
            at = @At(value = "FIELD", target = "Lcom/hbm/items/armor/ModInsertItem;projectileMod:F", opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 3)
    private float ntmarms$bullets(float ntm) {
        return BalanceKit.insertBulletsNow(ntm);
    }
}
