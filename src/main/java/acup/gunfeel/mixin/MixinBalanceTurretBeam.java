package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blockentity.turret.BlockEntityTurretBaseNT;
import com.hbm.blockentity.turret.BlockEntityTurretHoward;
import com.hbm.blockentity.turret.BlockEntityTurretHowardDamaged;
import com.hbm.blockentity.turret.BlockEntityTurretMaxwell;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceFinal;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

// the Howard and the Maxwell hurt their target with no projectile between: on a player by the balance (TurretRule). The
// Maxwell's way through blocks (MixinBeamMaxwell) stays: only the hurt's source is noted here
@Mixin(value = {BlockEntityTurretHoward.class, BlockEntityTurretHowardDamaged.class, BlockEntityTurretMaxwell.class}, remap = false)
public abstract class MixinBalanceTurretBeam {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromIgnoreIFrame(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean gunfeel$beam(Entity target, DamageSource source, float damage, Operation<Boolean> hurt) {
        BalanceFinal.turretBeam((BlockEntityTurretBaseNT) (Object) this, target, source);
        return hurt.call(target, source, damage);
    }
}
