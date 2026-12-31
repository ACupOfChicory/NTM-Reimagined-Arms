package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.BulletBeamBaseEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.phys.HitResult;

// Server: a beam that goes off where it strikes (the laser Missile Launcher's): the blast is the beam's (HurtDoor)
@Mixin(value = BulletBeamBaseEntity.class, remap = false)
public abstract class MixinNamedBeam {
    @WrapMethod(method = "onImpact", require = 1)
    private void ntmarms$named(HitResult hit, Operation<Void> original) {
        HurtDoor.beamStrikes(this, () -> original.call(hit));
    }
}
