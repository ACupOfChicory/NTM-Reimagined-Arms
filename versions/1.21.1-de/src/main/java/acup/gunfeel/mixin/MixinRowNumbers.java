package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.mods.IWeaponMod;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import acup.gunfeel.RowParts;
import net.minecraft.world.item.ItemStack;

@Mixin(value = XWeaponModManager.class, remap = false)
public abstract class MixinRowNumbers {
    @Inject(method = "init", at = @At("TAIL"))
    private static void gunfeel$rows(CallbackInfo ci) {
        RowParts.register();
    }

    @Inject(method = "eval", at = @At("RETURN"), cancellable = true)
    private static void gunfeel$number(Object base, ItemStack stack, String key, Object parent, int cfg, CallbackInfoReturnable<Object> cir) {
        Object ntm = cir.getReturnValue(), own = RowParts.number(ntm, stack, key);
        if (own != ntm) cir.setReturnValue(own);
    }

    @Inject(method = "modFromStack", at = @At("RETURN"), cancellable = true)
    private static void gunfeel$fits(ItemStack gun, ItemStack mod, int cfg, CallbackInfoReturnable<IWeaponMod> cir) {
        if (!RowParts.fits(cir.getReturnValue(), gun)) cir.setReturnValue(null);
    }

    @Inject(method = "getUpgradeItems", at = @At("RETURN"), cancellable = true)
    private static void gunfeel$unknown(ItemStack stack, int cfg, CallbackInfoReturnable<ItemStack[]> cir) {
        ItemStack[] mods = cir.getReturnValue();
        for (ItemStack mod : mods) if (mod == null) {
            cir.setReturnValue(java.util.Arrays.stream(mods).filter(java.util.Objects::nonNull).toArray(ItemStack[]::new));
            return;
        }
    }
}
