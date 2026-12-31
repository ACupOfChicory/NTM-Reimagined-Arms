package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// where NTM's spent casing lies in the frame, relative to the camera (CasingCull); its kind and light (CasingInstances)
@Mixin(targets = "com.hbm.particle.CasingParticleGroup$Instance", remap = false)
public interface CasingInstanceAccess {
    @Accessor("relX")
    double ntmarms$relX();

    @Accessor("relY")
    double ntmarms$relY();

    @Accessor("relZ")
    double ntmarms$relZ();

    @Accessor("heightQuarter")
    float ntmarms$heightQuarter();

    @Accessor("scaleLift")
    float ntmarms$scaleLift();

    @Accessor("config")
    com.hbm.particle.SpentCasing ntmarms$config();

    @Accessor("light")
    int ntmarms$light();
}
