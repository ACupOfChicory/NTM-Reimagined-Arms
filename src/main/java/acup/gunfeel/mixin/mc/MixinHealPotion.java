package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HealFight;
import net.minecraft.world.entity.LivingEntity;

// A potion of healing, drunk or splashed, tells its heal is a potion's (HealFight).
@Mixin(targets = "net.minecraft.world.effect.HealOrHarmMobEffect")
public abstract class MixinHealPotion {
    //? if >=26 {
    @WrapOperation(method = {"applyEffectTick", "applyInstantaneousEffect"},
    //?} else {
    /*@WrapOperation(method = {"applyEffectTick", "applyInstantenousEffect"},
    *///?}
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"), require = 2)
    private void gunfeel$heals(LivingEntity who, float hp, Operation<Void> original) {
        HealFight.potion(() -> original.call(who, hp));
    }
}
