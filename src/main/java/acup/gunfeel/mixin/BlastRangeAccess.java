package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

//? if >=26 {
import com.hbm.explosion.vanillant.standard.ExplosionEntityProcessor;
//?} else {
/*import com.hbm.explosion.vanillant.interfaces.IEntityRangeMutator;
import com.hbm.explosion.vanillant.standard.EntityProcessorCross;
import com.hbm.explosion.vanillant.standard.EntityProcessorStandard;
*///?}

// how far an NTM blast reaches, in shares of twice its size (TurretBlasts); 1.21.1: what makes its reach of that
//? if >=26 {
@Mixin(value = ExplosionEntityProcessor.class, remap = false)
//?} else {
/*@Mixin(value = {EntityProcessorCross.class, EntityProcessorStandard.class}, remap = false)
*///?}
public interface BlastRangeAccess {
    //? if >=26 {
    @Accessor("rangeMultiplier")
    float gunfeel$range();
    //?} else {
    /*@Accessor("range")
    @org.jspecify.annotations.Nullable IEntityRangeMutator gunfeel$range();
    *///?}
}
