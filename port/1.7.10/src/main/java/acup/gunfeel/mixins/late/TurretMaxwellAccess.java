package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.tileentity.turret.TileEntityTurretMaxwell;

/** A Maxwell's upgrades its beam's damage comes from (BeamTurrets.damage). */
@Mixin(value = TileEntityTurretMaxwell.class, remap = false)
public interface TurretMaxwellAccess {
    @Accessor("redLevel")
    int gunfeel$red();

    @Accessor("blackLevel")
    int gunfeel$black();
}
