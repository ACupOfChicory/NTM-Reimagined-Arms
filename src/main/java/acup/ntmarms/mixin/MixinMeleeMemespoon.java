package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.items.tool.MemespoonItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.MeleeHits;
//? if >=26 {
import net.minecraft.server.level.ServerLevel;
//?}
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// The Memespoon from high up on a player behind the one door (MeleeHits): no second hurt, and its blast is a blow of the spoon
@Mixin(value = MemespoonItem.class, remap = false)
public abstract class MixinMeleeMemespoon {
    //? if >=26 {
    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private boolean ntmarms$second(LivingEntity victim, ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt) {
        return !MeleeHits.holds(victim) && hurt.call(victim, level, source, damage);
    }

    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE", target = "Lcom/hbm/explosion/vanillant/ComposableExplosion;explode()I"), require = 1)
    private int ntmarms$blast(ComposableExplosion blast, Operation<Integer> explode) {
        int[] done = {0};
        MeleeHits.blast("memespoon", () -> done[0] = explode.call(blast));
        return done[0];
    }
    //?} else {
    /*@WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private boolean ntmarms$second(LivingEntity victim, DamageSource source, float damage, Operation<Boolean> hurt) {
        return !MeleeHits.holds(victim) && hurt.call(victim, source, damage);
    }

    @WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE", target = "Lcom/hbm/explosion/vanillant/ComposableExplosion;explode()V"), require = 1)
    private void ntmarms$blast(ComposableExplosion blast, Operation<Void> explode) {
        MeleeHits.blast("memespoon", () -> explode.call(blast));
    }
    *///?}
}
