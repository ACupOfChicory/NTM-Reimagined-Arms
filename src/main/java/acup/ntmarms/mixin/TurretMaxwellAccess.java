package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.blockentity.turret.TurretMaxwellBlockEntity;

// a Maxwell's upgrades its beam's damage comes from (BeamTurrets.damage)
@Mixin(value = TurretMaxwellBlockEntity.class, remap = false)
public interface TurretMaxwellAccess {
    @Accessor("redLevel")
    int ntmarms$red();

    @Accessor("blackLevel")
    int ntmarms$black();
}
