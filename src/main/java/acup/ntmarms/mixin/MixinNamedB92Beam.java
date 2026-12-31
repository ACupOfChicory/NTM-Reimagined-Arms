package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.B92BeamEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.server.level.ServerLevel;

// Server: the wave a B92's beam leaves is the shooter's (HurtDoor)
@Mixin(value = B92BeamEntity.class, remap = false)
public abstract class MixinNamedB92Beam {
    //? if >=26 {
    @WrapMethod(method = "explode", require = 1)
    private void ntmarms$named(ServerLevel level, Operation<Void> original) {
        HurtDoor.goesOff("b92", ((B92BeamEntity) (Object) this).getThrower(), () -> original.call(level));
    }
    //?} else {
    /*// called on the client too, where NTM's does nothing
    @WrapMethod(method = "explode", require = 1)
    private void ntmarms$named(Operation<Void> original) {
        B92BeamEntity beam = (B92BeamEntity) (Object) this;
        if (beam.level() instanceof ServerLevel) HurtDoor.goesOff("b92", beam.shootingEntity, () -> original.call());
        else original.call();
    }
    *///?}
}
