package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.explosion.vanillant.standard.ExplosionEntityProcessor;

// how far an NTM blast reaches, in shares of twice its size (TurretBlasts)
@Mixin(value = ExplosionEntityProcessor.class, remap = false)
public interface BlastRangeAccess {
    @Accessor("rangeMultiplier")
    float gunfeel$range();
}
