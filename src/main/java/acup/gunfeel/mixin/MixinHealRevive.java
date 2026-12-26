package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.handler.ArmorModHandler;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.HealFight;
import net.minecraft.world.entity.LivingEntity;

// NTM's revival by an armour mod in a fight (HealFight): refused, and nothing spent, while the pause of the last one lasts.
@Mixin(value = ArmorModHandler.class, remap = false)
public abstract class MixinHealRevive {
    @WrapMethod(method = "tryRevive")
    private static boolean gunfeel$revive(LivingEntity who, Operation<Boolean> original) {
        return HealFight.revives(who, () -> original.call(who));
    }
}
