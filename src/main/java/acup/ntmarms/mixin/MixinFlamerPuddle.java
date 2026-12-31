package acup.ntmarms.mixin;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.extprop.LivingHazards;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.ntmarms.fire.FlamerHits;

// NTM's lingering fire a flamer pair's stream let out (MixinFlamerPuddleSpawn) lights a body: the pair's burning on it
// (FlamerScheme), NTM's own timer set as before
@Mixin(value = FireLingeringEntity.class, remap = false)
public abstract class MixinFlamerPuddle {
    //? if >=26 {
    @WrapOperation(method = "scorch", at = @At(value = "INVOKE",
            target = "Lcom/hbm/extprop/LivingHazards;getOrCreate(Lnet/minecraft/world/entity/LivingEntity;)Lcom/hbm/extprop/LivingHazards;"))
    //?} else {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/extprop/LivingHazards;getData(Lnet/minecraft/world/entity/LivingEntity;)Lcom/hbm/extprop/LivingHazards;"))
    *///?}
    private LivingHazards ntmarms$lights(LivingEntity living, Operation<LivingHazards> data) {
        FlamerHits.puddleOn((FireLingeringEntity) (Object) this, living);
        return data.call(living);
    }
}
