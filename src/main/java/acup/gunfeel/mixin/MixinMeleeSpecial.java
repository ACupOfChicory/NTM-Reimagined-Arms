package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.tool.WeaponSpecialItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.MeleeHits;
import net.minecraft.server.level.ServerLevel;
//? if >=26 {
import net.minecraft.world.damagesource.DamageSource;
//?}
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// NTM's special weapons on a player behind the one door (MeleeHits): the second hurt of Instant Kill and Halve is left out,
// the table's blow has it; the Shimmer Sledge's throw comes to the player's client; the Ullapool Caber's blast, which NTM
// lets off in nobody's name, has the caber's
@Mixin(value = WeaponSpecialItem.class, remap = false)
public abstract class MixinMeleeSpecial {
    //? if >=26 {
    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 2)
    private boolean gunfeel$second(LivingEntity victim, ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt) {
        return !MeleeHits.holds(victim) && hurt.call(victim, level, source, damage);
    }

    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"), require = 1)
    private void gunfeel$thrown(LivingEntity victim, Vec3 motion, Operation<Void> set) {
        set.call(victim, MeleeHits.thrown(victim, motion));
    }

    @WrapOperation(method = "hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)V"), require = 1)
    private void gunfeel$caber(ServerLevel level, Entity by, double x, double y, double z, float power, Level.ExplosionInteraction way, Operation<Void> explode) {
        MeleeHits.blast("ullapool_caber", () -> explode.call(level, by, x, y, z, power, way));
    }
    //?} else {
    /*// 1.21.1: Instant Kill and Halve set the health past any hurt
    @WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"), require = 2)
    private void gunfeel$second(LivingEntity victim, float health, Operation<Void> set) {
        if (!MeleeHits.holds(victim)) set.call(victim, health);
    }

    @WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"), require = 1)
    private void gunfeel$thrown(LivingEntity victim, Vec3 motion, Operation<Void> set) {
        set.call(victim, MeleeHits.thrown(victim, motion));
    }

    @WrapOperation(method = "backport$hurtEnemy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"), require = 1)
    private net.minecraft.world.level.Explosion gunfeel$caber(ServerLevel level, Entity by, double x, double y, double z, float power, Level.ExplosionInteraction way,
            Operation<net.minecraft.world.level.Explosion> explode) {
        var blast = new net.minecraft.world.level.Explosion[1];
        MeleeHits.blast("ullapool_caber", () -> blast[0] = explode.call(level, by, x, y, z, power, way));
        return blast[0];
    }
    *///?}
}
