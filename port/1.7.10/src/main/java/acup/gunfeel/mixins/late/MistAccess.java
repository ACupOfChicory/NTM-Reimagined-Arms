package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.hbm.entity.effect.EntityMist;

import net.minecraft.entity.Entity;

// What a tick of NTM's mist of a fluid does to one in it (its damage, effects and contamination by the fluid's traits):
// the rule an NTM gas's cloud of this mod applies by its density (ChemClouds). 1.7.10's mist has its fluid on it.
@Mixin(value = EntityMist.class, remap = false)
public interface MistAccess {
    @Invoker("affect")
    void gunfeel$affect(Entity e, double intensity);
}
