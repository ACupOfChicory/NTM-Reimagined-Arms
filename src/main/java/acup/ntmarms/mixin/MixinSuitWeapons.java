package acup.ntmarms.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.armor.ArmorPAWeapons;
import com.hbm.items.armor.ModArmorItem;

import acup.ntmarms.SuitShock;
import net.minecraft.world.entity.player.Player;

// An electric shock (SuitShock): the set's own weapons, a fist or a shoulder rocket, which NTM lends without a charge
@Mixin(value = ArmorPAWeapons.class, remap = false)
public abstract class MixinSuitWeapons {
    @Inject(method = "lent", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$shocked(Player player, Map<ModArmorItem.Suit, ?> weapons, CallbackInfoReturnable<Object> cir) {
        if (player != null && SuitShock.on(player)) cir.setReturnValue(null);
    }
}
