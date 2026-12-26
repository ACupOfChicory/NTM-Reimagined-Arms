package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.food.MedicalSyringeItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HealFight;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// NTM's syringes and the first aid bag in a fight (HealFight). One's own use during the pause is stopped before the item is
// asked; an injection into another is refused here, before anything is spent.
@Mixin(value = MedicalSyringeItem.class, remap = false)
public abstract class MixinHealSyringe {
    @Shadow
    @Final
    private MedicalSyringeItem.Type type;

    //? if >=26 {
    @Inject(method = "hurtEnemy", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "backport$hurtEnemy", at = @At("HEAD"), cancellable = true)
    *///?}
    private void gunfeel$waits(ItemStack stack, LivingEntity target, LivingEntity attacker, CallbackInfo ci) {
        if (HealFight.medicine(type) != null && HealFight.refuses(target, attacker)) ci.cancel();
    }

    //? if >=26 {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"), require = 2)
    //?} else {
    /*@WrapOperation(method = "backport$use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"), require = 2)
    *///?}
    private void gunfeel$doseSelf(Player player, float hp, Operation<Void> original) {
        gunfeel$dose(player, () -> original.call(player, hp));
    }

    //? if >=26 {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"), require = 1)
    //?} else {
    /*@WrapOperation(method = "backport$use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"), require = 1)
    *///?}
    private void gunfeel$bag(Player player, float hp, Operation<Void> original) {
        gunfeel$dose(player, () -> original.call(player, hp));
    }

    //? if >=26 {
    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"), require = 2)
    //?} else {
    /*@WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"), require = 2)
    *///?}
    private void gunfeel$doseOther(LivingEntity target, float hp, Operation<Void> original) {
        gunfeel$dose(target, () -> original.call(target, hp));
    }

    //? if >=26 {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
    //?} else {
    /*@WrapOperation(method = "backport$use", at = @At(value = "INVOKE",
    *///?}
            target = "Lnet/minecraft/world/entity/player/Player;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"), require = 1)
    private boolean gunfeel$slowSelf(Player player, MobEffectInstance effect, Operation<Boolean> original) {
        return !gunfeel$noSlowness(player, effect) && original.call(player, effect);
    }

    //? if >=26 {
    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE",
    //?} else {
    /*@WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE",
    *///?}
            target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"), require = 1)
    private boolean gunfeel$slowOther(LivingEntity target, MobEffectInstance effect, Operation<Boolean> original) {
        return !gunfeel$noSlowness(target, effect) && original.call(target, effect);
    }

    @WrapOperation(method = "awesome", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"), require = 1)
    private static boolean gunfeel$awesome(LivingEntity who, MobEffectInstance effect, Operation<Boolean> original) {
        return original.call(who, HealFight.awesome(who, effect));
    }

    private void gunfeel$dose(LivingEntity who, Runnable ntm) {
        String id = HealFight.medicine(type);
        if (id == null) ntm.run();
        else HealFight.dose(who, id, ntm);
    }

    // the super stimpak's price in a fight is the pause
    private boolean gunfeel$noSlowness(LivingEntity who, MobEffectInstance effect) {
        //? if >=26 {
        return type == MedicalSyringeItem.Type.SUPER_STIMPAK && effect.is(MobEffects.SLOWNESS) && HealFight.fights(who);
        //?} else {
        /*return type == MedicalSyringeItem.Type.SUPER_STIMPAK && effect.is(MobEffects.MOVEMENT_SLOWDOWN) && HealFight.fights(who);
        *///?}
    }
}
