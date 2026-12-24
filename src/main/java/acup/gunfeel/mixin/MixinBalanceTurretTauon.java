package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.BlockEntityTurretBaseNT;
import com.hbm.blockentity.turret.BlockEntityTurretTauon;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceFinal;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// the Tauon hurts its target with no projectile between: on a player by the balance (TurretRule), as MixinBalanceTurretBeam
@Mixin(value = BlockEntityTurretTauon.class, remap = false)
public abstract class MixinBalanceTurretTauon {
    //? if >=26 {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean gunfeel$beam(Entity target, net.minecraft.server.level.ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt) {
        BalanceFinal.turretBeam((BlockEntityTurretBaseNT) (Object) this, target, source);
        return hurt.call(target, level, source, damage);
    }
    //?} else {
    /*// 1.21.1: DE's Tauon hurts by hurt(DamageSource, float)
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean gunfeel$beam(Entity target, DamageSource source, float damage, Operation<Boolean> hurt) {
        BalanceFinal.turretBeam((BlockEntityTurretBaseNT) (Object) this, target, source);
        return hurt.call(target, source, damage);
    }
    *///?}
}
