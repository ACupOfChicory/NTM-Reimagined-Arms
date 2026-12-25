package acup.gunfeel.mixin;

import com.hbm.extprop.HbmLivingProps;
import com.hbm.handler.EntityEffectHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.fire.FlamerHits;

// NTM's burning (fire, its ordinal 0; balefire, 2) on a body a flamer pair's stream, puddle or lump lit: not NTM's 2 HP
// in 40 ticks and 5 in 20, the pair's own burning (FlamerScheme's journal) dealt at the tick's end. Phosphorus, black
// fire, lava and any other fire NTM's (the owner 12-12)
@Mixin(value = EntityEffectHandler.class, remap = false)
public abstract class MixinFlamerBurn {
    //? if >=26 {
    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$fire(LivingEntity e, net.minecraft.server.level.ServerLevel level, DamageSource source, float hp, Operation<Boolean> hurt) {
        return FlamerHits.ntmBurn(e, () -> hurt.call(e, level, source, hp));
    }

    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$balefire(LivingEntity e, net.minecraft.server.level.ServerLevel level, DamageSource source, float hp, Operation<Boolean> hurt) {
        return FlamerHits.ntmBurn(e, () -> hurt.call(e, level, source, hp));
    }
    //?} else {
    /*@WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$fire(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return FlamerHits.ntmBurn(e, () -> hurt.call(e, source, hp));
    }

    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$balefire(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return FlamerHits.ntmBurn(e, () -> hurt.call(e, source, hp));
    }
    *///?}

    @Inject(method = "handleTemperature", at = @At("RETURN"))
    private static void gunfeel$burn(LivingEntity e, HbmLivingProps props, CallbackInfo ci) {
        FlamerHits.burn(e, props);
    }
}
