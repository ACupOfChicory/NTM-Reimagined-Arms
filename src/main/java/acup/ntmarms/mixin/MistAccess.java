package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.entity.FluidContact;
import com.hbm.entity.effect.MistEntity;

// What a tick of NTM's mist of a fluid does to one in it (its damage, effects and contamination by the fluid's
// traits): the rule an NTM gas's cloud of this mod applies by its density (ChemClouds). NTM works it out once a fluid
// and keeps it here (MistCloudAccess).
@Mixin(value = MistEntity.class, remap = false)
public interface MistAccess {
    @Accessor("memo")
    FluidContact.Memo<?> ntmarms$memo();
}
