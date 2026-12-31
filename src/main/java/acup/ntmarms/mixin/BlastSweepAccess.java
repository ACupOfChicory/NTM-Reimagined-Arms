package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.explosion.vanillant.ComposableExplosion;
//? if >=26 {
import com.hbm.explosion.vanillant.standard.ExplosionEntityProcessor;
//?} else {
/*import com.hbm.explosion.vanillant.interfaces.IEntityProcessor;
*///?}

// what an NTM blast does to creatures, for what it does to a turret (TurretBlasts)
@Mixin(value = ComposableExplosion.class, remap = false)
public interface BlastSweepAccess {
    //? if >=26 {
    @Accessor("sweep")
    @Nullable ExplosionEntityProcessor ntmarms$sweep();
    //?} else {
    /*@Accessor("entityProcessor")
    @Nullable IEntityProcessor ntmarms$sweep();
    *///?}
}
