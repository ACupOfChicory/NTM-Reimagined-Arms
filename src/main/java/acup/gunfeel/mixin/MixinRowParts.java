package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.sedna.mods.InstalledWeaponMods;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.RowParts;
import net.minecraft.world.item.ItemStack;

// NTM works a gun's numbers out once for its parts: a row's own go in as one more of them.
@Mixin(value = InstalledWeaponMods.class, remap = false)
public abstract class MixinRowParts {
    @ModifyReturnValue(method = "of(Lnet/minecraft/world/item/ItemStack;I)Lcom/hbm/items/weapon/sedna/mods/InstalledWeaponMods;", at = @At("RETURN"))
    private static InstalledWeaponMods gunfeel$numbers(InstalledWeaponMods ntm, @Local(argsOnly = true) ItemStack stack) {
        return RowParts.numbers(ntm, stack);
    }
}
