package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretHowardBlockEntity;
import com.hbm.blockentity.turret.TurretHowardDamagedBlockEntity;
import com.hbm.blockentity.turret.TurretMaxwellBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BalanceFinal;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// the Howard and the Maxwell hurt their target with no projectile between: on a player by the balance (TurretRule). The
// Maxwell's way through blocks (MixinBeamMaxwell) stays: only the hurt's source is noted here
@Mixin(value = {TurretHowardBlockEntity.class, TurretHowardDamagedBlockEntity.class, TurretMaxwellBlockEntity.class}, remap = false)
public abstract class MixinBalanceTurretBeam {
    //? if >=26 {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$beam(Entity target, net.minecraft.server.level.ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt) {
        BalanceFinal.turretBeam((TurretBaseNTBlockEntity) (Object) this, target, source);
        return hurt.call(target, level, source, damage);
    }
    //?} else {
    /*// 1.21.1: DE's hurt by EntityDamageUtil
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromIgnoreIFrame(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$beam(Entity target, DamageSource source, float damage, Operation<Boolean> hurt) {
        BalanceFinal.turretBeam((TurretBaseNTBlockEntity) (Object) this, target, source);
        return hurt.call(target, source, damage);
    }
    *///?}
}
