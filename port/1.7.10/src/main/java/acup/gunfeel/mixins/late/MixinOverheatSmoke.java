package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.items.weapon.sedna.factory.Lego;

import acup.gunfeel.heat.OverheatSmoke;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

// The client's part of 26.2's MixinOverheat: NTM's smoke after a shot (milliseconds it lasts), longer as the barrel is hot
@Mixin(value = Lego.class, remap = false, priority = 1100)
public abstract class MixinOverheatSmoke {
    @ModifyVariable(method = "handleStandardSmoke", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static int gunfeel$heatSmoke(int duration, EntityLivingBase entity, ItemStack stack) {
        return duration + OverheatSmoke.extraMillis(stack, entity);
    }
}
