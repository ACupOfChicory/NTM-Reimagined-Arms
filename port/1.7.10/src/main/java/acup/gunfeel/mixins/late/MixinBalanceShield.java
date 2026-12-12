package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ItemModShield;

import acup.gunfeel.BalanceKit;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

// The balance's shield (BalanceKit): the most shield a player has is the balance's count of NTM's flasks and mod,
// under the balance's cap. NTM keeps its own count of flasks; the key off gives NTM's numbers back.
@Mixin(value = HbmPlayerProps.class, remap = false)
public abstract class MixinBalanceShield {
    @Shadow
    public EntityPlayer player;
    @Shadow
    public float maxShield;

    @Inject(method = "getEffectiveMaxShield", at = @At("RETURN"), cancellable = true, require = 1)
    private void gunfeel$max(CallbackInfoReturnable<Float> cir) {
        if (!BalanceKit.shieldOn()) return;
        ItemStack chest = player.getEquipmentInSlot(3);
        ItemStack mod = chest == null ? null : ArmorModHandler.pryMod(chest, ArmorModHandler.kevlar);
        cir.setReturnValue(BalanceKit.maxShield(maxShield, mod != null && mod.getItem() instanceof ItemModShield shield ? shield.shield : 0F, BalanceKit.shield()));
    }
}
