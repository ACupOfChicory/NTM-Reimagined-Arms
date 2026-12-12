package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ItemModInsert;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.BalanceKit;

// The balance's inserts (BalanceKit): an insert takes at most balance.inserts.bullets off a bullet, in the hit and in
// its tooltips (which read it twice, to ask and to show); its damage and blast shares are NTM's.
@Mixin(value = ItemModInsert.class, remap = false)
public abstract class MixinBalanceInsert {
    @ModifyExpressionValue(method = {"modDamage", "addDesc"},
            at = @At(value = "FIELD", target = "Lcom/hbm/items/armor/ItemModInsert;projectileMod:F", opcode = Opcodes.GETFIELD), require = 3)
    private float gunfeel$insertBullets(float ntm) {
        return BalanceKit.insertBulletsNow(ntm);
    }

    // the game's own method, by another name outside a dev run
    @ModifyExpressionValue(method = "addInformation",
            at = @At(value = "FIELD", target = "Lcom/hbm/items/armor/ItemModInsert;projectileMod:F", opcode = Opcodes.GETFIELD, remap = false), remap = true, require = 2)
    private float gunfeel$insertBulletsTip(float ntm) {
        return BalanceKit.insertBulletsNow(ntm);
    }
}
