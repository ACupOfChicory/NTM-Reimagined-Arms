package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.hbm.items.weapon.sedna.mags.MagazineSingleReload;

import acup.ntmarms.ShellsAtOnce;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

// A push of the hand loads as many shells as the gun takes at a time (ShellsAtOnce), one without the count
@Mixin(value = MagazineSingleReload.class, remap = false)
public abstract class MixinShellsAtOnce {
    @ModifyArg(method = "reloadAction", index = 2, at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/mags/MagazineSingleReload;standardReload(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;I)V"))
    private int ntmarms$atOnce(ItemStack stack, Container inventory, int one) {
        return one * ShellsAtOnce.of(stack);
    }
}
