package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.tool.BoltgunItem;
//? if >=26 {
import com.hbm.lib.ModifiedDamageSource;
//?}
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//? if >=26 {
import com.llamalad7.mixinextras.sugar.Local;
//?}

import acup.gunfeel.MeleeHits;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// The boltgun drives a bolt in at every click, past the half second a body is safe after a hurt. Into a player behind the
// one door (MeleeHits) it goes no more often than any blow
@Mixin(value = BoltgunItem.class, remap = false)
public abstract class MixinMeleeBoltgun {
    //? if >=26 {
    @WrapOperation(method = "handleAttack", at = @At(value = "INVOKE",
            target = "Lcom/hbm/lib/ModifiedDamageSource;bypassingCooldown(Lnet/minecraft/world/damagesource/DamageSource;)Lcom/hbm/lib/ModifiedDamageSource;"), require = 1)
    private static ModifiedDamageSource gunfeel$bolt(DamageSource bolt, Operation<ModifiedDamageSource> past, @Local(argsOnly = true) Entity victim) {
        return MeleeHits.holds(victim) ? ModifiedDamageSource.of(bolt, false, Double.NaN, 0F, 0F) : past.call(bolt);
    }
    //?} else {
    /*@WrapOperation(method = "handleAttack", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromIgnoreIFrame(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private static boolean gunfeel$bolt(Entity victim, DamageSource bolt, float damage, Operation<Boolean> past) {
        return MeleeHits.holds(victim) ? victim.hurt(bolt, damage) : past.call(victim, bolt, damage);
    }
    *///?}
}
