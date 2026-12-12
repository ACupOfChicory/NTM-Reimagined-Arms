package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.tool.ItemAmmoBag;

import acup.gunfeel.ammo.AmmoBagOurs;
import net.minecraft.item.ItemStack;

// NTM's ammo bags (the infinite one too) take only NTM's own rounds; the mod's go in as well, plain stacks only as NTM's
// (AmmoBagOurs). A gun reloads from the bag by its configs' ammo, which knows the mod's rounds already.
@Mixin(value = ItemAmmoBag.InventoryAmmoBag.class, remap = false)
public abstract class MixinAmmoBagOurs {
    @Inject(method = "isItemValidForSlot", at = @At("HEAD"), cancellable = true, require = 1, remap = true)
    private void gunfeel$ours(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (AmmoBagOurs.takes(stack)) cir.setReturnValue(true);
    }
}
