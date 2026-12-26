package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.HealFight;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// A totem in a fight (HealFight): refused, and not spent, while the pause of the last revival lasts.
@Mixin(LivingEntity.class)
public abstract class MixinHealTotem {
    @WrapMethod(method = "checkTotemDeathProtection")
    private boolean gunfeel$revive(DamageSource killer, Operation<Boolean> original) {
        return HealFight.revives((LivingEntity) (Object) this, () -> original.call(killer));
    }
}
