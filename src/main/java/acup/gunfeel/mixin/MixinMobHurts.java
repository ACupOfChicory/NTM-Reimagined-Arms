package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.handler.resistance.DamageResistanceHandler;

import acup.gunfeel.MobHurts;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// A mob hurt under the one balance (MobHurts): NTM calls a hurt off before it is dealt when a threshold or a resistance
// would leave nothing of it; one that has a least share is let through to get it
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinMobHurts {
    @Inject(method = "refuses", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gunfeel$floored(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Boolean> cir) {
        if (MobHurts.floored(entity, source)) cir.setReturnValue(false);
    }
}
