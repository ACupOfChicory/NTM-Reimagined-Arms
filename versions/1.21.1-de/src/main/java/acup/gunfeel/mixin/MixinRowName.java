package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.RowFile;
import acup.gunfeel.StackRows;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemGunBaseNT.class)
public abstract class MixinRowName {
    @Inject(method = "getName", at = @At("HEAD"), cancellable = true)
    private void gunfeel$name(ItemStack stack, CallbackInfoReturnable<Component> cir) {
        RowFile.Row row = StackRows.of(stack);
        if (row != null) cir.setReturnValue(Component.literal(row.name()));
    }
}
