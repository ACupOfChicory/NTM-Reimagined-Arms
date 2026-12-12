package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.tileentity.turret.TileEntityTurretTauon;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BeamServer;
import acup.gunfeel.BeamTurrets;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;

/**
 * A Tauon's shot gets to its target through blocks by the bullet rules, with what is left of its damage
 * (BeamTurrets.hit); stopped on the way, it hurts no one.
 */
@Mixin(value = TileEntityTurretTauon.class, remap = false)
public abstract class MixinBeamTauon {
    @WrapOperation(method = "updateFiringTick", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/Entity;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"))
    private boolean gunfeel$shot(Entity target, DamageSource source, float damage, Operation<Boolean> original) {
        if (!BeamServer.on()) return original.call(target, source, damage);
        float left = BeamTurrets.hit((TileEntityTurretBaseNT) (Object) this, target, damage);
        return left > 0F && BeamTurrets.hurt(target, left, d -> original.call(target, source, d));
    }
}
