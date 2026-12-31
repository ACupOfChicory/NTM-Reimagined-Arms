package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretMaxwellBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BalanceFinal;
import acup.ntmarms.BeamServer;
import acup.ntmarms.BeamTurrets;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// a Maxwell's beam gets to its target through blocks by the bullet rules, with what is left of its damage and the
// zone of the place it meets (BeamTurrets.hit); stopped on the way, it hurts no one
@Mixin(value = TurretMaxwellBlockEntity.class, remap = false)
public abstract class MixinBeamMaxwell {
    //? if >=26 {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$shot(Entity target, net.minecraft.server.level.ServerLevel level, DamageSource source, float damage, Operation<Boolean> original) {
        if (!BeamServer.on()) return original.call(target, level, source, damage);
        float left = BeamTurrets.hit((TurretBaseNTBlockEntity) (Object) this, target, damage);
        if (left > 0F) BalanceFinal.turretBeamLeft(source, left / damage);
        return left > 0F && BeamTurrets.hurt(target, left, d -> original.call(target, level, source, d));
    }
    //?} else {
    /*// 1.21.1: DE's hurt by EntityDamageUtil
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromIgnoreIFrame(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$shot(Entity target, DamageSource source, float damage, Operation<Boolean> original) {
        if (!BeamServer.on()) return original.call(target, source, damage);
        float left = BeamTurrets.hit((TurretBaseNTBlockEntity) (Object) this, target, damage);
        if (left > 0F) BalanceFinal.turretBeamLeft(source, left / damage);
        return left > 0F && BeamTurrets.hurt(target, left, d -> original.call(target, source, d));
    }
    *///?}
}
