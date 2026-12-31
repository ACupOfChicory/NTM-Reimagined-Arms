package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if <26
/*import com.hbm.items.weapon.sedna.mods.IWeaponMod;*/
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
//? if >=26 {
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
//?}

import acup.ntmarms.RowParts;
//? if >=26 {
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
//?}
import net.minecraft.world.item.ItemStack;

@Mixin(value = XWeaponModManager.class, remap = false)
public abstract class MixinRowNumbers {
    @Inject(method = "init", at = @At("TAIL"))
    private static void ntmarms$rows(CallbackInfo ci) {
        RowParts.register();
    }

    //? if >=26 {
    @ModifyReturnValue(method = "installed", at = @At("RETURN"))
    private static java.util.List<Identifier> ntmarms$parts(java.util.List<Identifier> ids) {
        return RowParts.parts(ids);
    }

    @WrapOperation(method = {"isApplicable", "install"}, at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/mods/XWeaponModManager;declarationFor(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/Item;)Lcom/hbm/items/weapon/sedna/mods/XWeaponModManager$Declaration;"))
    private static XWeaponModManager.Declaration ntmarms$fits(Item gun, Item part, Operation<XWeaponModManager.Declaration> ntm,
            @Local(argsOnly = true, ordinal = 0) ItemStack stack) {
        XWeaponModManager.Declaration found = ntm.call(gun, part);
        return found == null || RowParts.fits(found.modifier, stack) ? found : null;
    }
    //?} else {
    /*@Inject(method = "eval", at = @At("RETURN"), cancellable = true)
    private static void ntmarms$number(Object base, ItemStack stack, String key, Object parent, int cfg, CallbackInfoReturnable<Object> cir) {
        Object ntm = cir.getReturnValue(), own = RowParts.number(ntm, stack, key);
        if (own != ntm) cir.setReturnValue(own);
    }

    @Inject(method = "modFromStack", at = @At("RETURN"), cancellable = true)
    private static void ntmarms$fits(ItemStack gun, ItemStack mod, int cfg, CallbackInfoReturnable<IWeaponMod> cir) {
        if (!RowParts.fits(cir.getReturnValue(), gun)) cir.setReturnValue(null);
    }
    *///?}

    @Inject(method = "getUpgradeItems", at = @At("RETURN"), cancellable = true)
    private static void ntmarms$unknown(ItemStack stack, int cfg, CallbackInfoReturnable<ItemStack[]> cir) {
        ItemStack[] mods = cir.getReturnValue();
        for (ItemStack mod : mods) if (mod == null) {
            cir.setReturnValue(java.util.Arrays.stream(mods).filter(java.util.Objects::nonNull).toArray(ItemStack[]::new));
            return;
        }
    }
}
