package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.armor.ModArmorItem;

import acup.gunfeel.SuitShock;
import net.minecraft.world.entity.player.Player;

// An electric shock (SuitShock): the set's own weapons, a fist or a shoulder rocket, which NTM lends without a charge.
// DE asks the chestplate itself for them; 26.2 has one method for both (ArmorPAWeapons.lent)
@Mixin(value = ModArmorItem.class, remap = false)
public abstract class MixinSuitWeapons {
    @Inject(method = {"getMeleeComponent", "getRangedComponent"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void gunfeel$shocked(Player player, CallbackInfoReturnable<Object> cir) {
        if (player != null && SuitShock.on(player)) cir.setReturnValue(null);
    }
}
