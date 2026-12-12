package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorFSB;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ArmorAbilities;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.potion.PotionEffect;

// The balance's armour abilities (ArmorAbilities): a full set's potion effects, cut to its tier as NTM puts them on
// each tick, both sides. Its dashes: MixinArmorDashes.
@Mixin(value = ArmorFSB.class, remap = false)
public abstract class MixinArmorAbilities {
    @WrapOperation(method = "handleTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/potion/PotionEffect;getAmplifier()I", remap = true), require = 1)
    private int gunfeel$amplifier(PotionEffect effect, Operation<Integer> original, TickEvent.PlayerTickEvent event) {
        // NTM takes the effects of the chestplate worn, which need not be this item
        return ArmorAbilities.amplifier(event.player.inventory.armorInventory[2].getItem(), effect.getPotionID(), original.call(effect));
    }
}
