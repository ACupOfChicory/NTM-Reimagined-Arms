package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretRichardBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BalanceFinal;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

// a turret's bullet, shell or rocket comes into the world: the balance knows it by its turret and ammo (TurretRule), as
// NTM gives it no shooter
@Mixin(value = {TurretBaseNTBlockEntity.class, TurretRichardBlockEntity.class}, remap = false)
public abstract class MixinBalanceTurretShot {
    @WrapOperation(method = "spawnBullet", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean ntmarms$fired(Level level, Entity bullet, Operation<Boolean> add) {
        BalanceFinal.turretFired((TurretBaseNTBlockEntity) (Object) this, bullet);
        return add.call(level, bullet);
    }
}
