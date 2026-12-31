package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.items.armor.ModTeslaItem;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

// Server: the Back-Mounted Tesla Coil's bolt names nobody (HurtDoor)
@Mixin(value = ModTeslaItem.class, remap = false)
public abstract class MixinNamedBackTesla {
    @WrapMethod(method = "modUpdate", require = 1)
    private void ntmarms$named(LivingEntity wearer, ItemStack armor, Operation<Void> original) {
        if (wearer.level().isClientSide()) original.call(wearer, armor);
        else HurtDoor.goesOff("back_tesla", () -> original.call(wearer, armor));
    }
}
