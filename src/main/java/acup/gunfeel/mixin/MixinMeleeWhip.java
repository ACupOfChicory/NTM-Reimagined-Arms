package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.sedna.factory.GunAnimationActions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.MeleeHits;
//? if >=26 {
import net.minecraft.server.level.ServerLevel;
//?}
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// The Hangman's grip strikes though the gun has no bayonet: a line of its own in the balance's table
@Mixin(value = GunAnimationActions.class, remap = false)
public abstract class MixinMeleeWhip {
    //? if >=26 {
    @WrapOperation(method = "pistolWhip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private static boolean gunfeel$whip(Entity victim, ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt) {
        return MeleeHits.blow("hangman_smack", victim, () -> hurt.call(victim, level, source, damage));
    }
    //?} else {
    /*// 1.21.1: the Hangman's part of the orchestra is the one place there that hurts an Entity
    @WrapOperation(method = "lambda$static$6", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private static boolean gunfeel$whip(Entity victim, DamageSource source, float damage, Operation<Boolean> hurt) {
        return MeleeHits.blow("hangman_smack", victim, () -> hurt.call(victim, source, damage));
    }
    *///?}
}
