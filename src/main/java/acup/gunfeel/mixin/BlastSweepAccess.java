package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.ExplosionEntityProcessor;

// what an NTM blast does to creatures, for what it does to a turret (TurretBlasts)
@Mixin(value = ComposableExplosion.class, remap = false)
public interface BlastSweepAccess {
    @Accessor("sweep")
    @Nullable ExplosionEntityProcessor gunfeel$sweep();
}
