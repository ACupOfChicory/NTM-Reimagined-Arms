package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;

// a weapon's blast has a damage of its own at its middle (TurretBlasts)
@Mixin(value = WeaponExplosionEntityProcessor.class, remap = false)
public interface WeaponBlastAccess {
    @Accessor("damage")
    float gunfeel$damage();
}
