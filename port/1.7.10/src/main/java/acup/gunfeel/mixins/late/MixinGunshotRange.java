package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.sedna.Receiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.GunshotRange;
import net.minecraft.item.ItemStack;

/**
 * A shot heard as far as its gun's class carries (GunshotRange; 26.2: MixinGunshotRange): the volume NTM plays it at, for
 * players and AI mobs both (the server sends a sound to the players within 16 blocks a unit of its volume).
 */
@Mixin(value = Receiver.class, remap = false)
public abstract class MixinGunshotRange {
    @Shadow
    public abstract String getFireSound(ItemStack stack);

    @ModifyReturnValue(method = "getFireVolume(Lnet/minecraft/item/ItemStack;)F", at = @At("RETURN"))
    private float gunfeel$range(float volume, ItemStack stack) {
        String sound = getFireSound(stack);
        return sound == null ? volume : GunshotRange.volume(sound, volume, GunshotRange.scale());
    }
}
