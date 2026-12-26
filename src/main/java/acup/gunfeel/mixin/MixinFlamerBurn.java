package acup.gunfeel.mixin;

import com.hbm.extprop.LivingHazards;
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
    //? if <26 {
    /*// 26.2: MixinFlamerBurnTick
    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$fire(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return gunfeel$told("FIRE", 40, e, () -> FlamerHits.ntmBurn(e, () -> hurt.call(e, source, hp)));
    }

    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$phosphorus(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return gunfeel$told("PHOSPHORUS", 40, e, () -> hurt.call(e, source, hp));
    }

    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$balefire(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return gunfeel$told("BALEFIRE", 20, e, () -> FlamerHits.ntmBurn(e, () -> hurt.call(e, source, hp)));
    }

    @WrapOperation(method = "handleTemperature", at = @At(value = "INVOKE", ordinal = 3,
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private static boolean gunfeel$blackFire(LivingEntity e, DamageSource source, float hp, Operation<Boolean> hurt) {
        return gunfeel$told("BLACK_FIRE", 10, e, () -> hurt.call(e, source, hp));
    }

    // the source is the game's fire for all four kinds: the door is told which, and in how many ticks NTM hurts by it
    @org.spongepowered.asm.mixin.Unique
    private static boolean gunfeel$told(String kind, int period, LivingEntity e, java.util.function.BooleanSupplier hurt) {
        if (!(e instanceof net.minecraft.world.entity.player.Player)) return hurt.getAsBoolean();
        boolean[] done = {false};
        acup.gunfeel.HurtDoor.burning(e, kind, period, () -> done[0] = hurt.getAsBoolean());
        return done[0];
    }
    *///?}

    // who has lit a player since the last tick (HurtDoor)
    @Inject(method = "handleTemperature", at = @At("HEAD"))
    private static void gunfeel$lit(LivingEntity e, LivingHazards props, CallbackInfo ci) {
        acup.gunfeel.HurtDoor.beforeBurns(e, props);
    }

    @Inject(method = "handleTemperature", at = @At("RETURN"))
    private static void gunfeel$burn(LivingEntity e, LivingHazards props, CallbackInfo ci) {
        FlamerHits.burn(e, props);
    }
}
