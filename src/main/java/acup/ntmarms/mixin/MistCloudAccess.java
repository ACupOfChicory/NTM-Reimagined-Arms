package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.entity.FluidContact;
import com.hbm.entity.effect.MistEntity;

// What NTM's mist keeps of its fluid (MistAccess): here, what it does to one in it
@Mixin(targets = "com.hbm.entity.effect.MistEntity$Cloud", remap = false)
public interface MistCloudAccess {
    @Accessor("contact")
    FluidContact<MistEntity> ntmarms$contact();
}
