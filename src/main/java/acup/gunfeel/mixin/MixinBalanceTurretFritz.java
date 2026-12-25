package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretFritzBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceFinal;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

// the Fritz makes its flame itself (MixinBalanceTurretShot for the others' bullets)
@Mixin(value = TurretFritzBlockEntity.class, remap = false)
public abstract class MixinBalanceTurretFritz {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean gunfeel$fired(Level level, Entity flame, Operation<Boolean> add) {
        BalanceFinal.turretFired((TurretBaseNTBlockEntity) (Object) this, flame);
        return add.call(level, flame);
    }
}
