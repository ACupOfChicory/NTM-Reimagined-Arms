package acup.gunfeel.mixin;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.extprop.HbmLivingProps;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.gunfeel.fire.FlamerHits;

// NTM's lingering fire a flamer pair's stream let out (MixinFlamerPuddleSpawn) lights a body: the pair's burning on it
// (FlamerScheme), NTM's own timer set as before
@Mixin(value = EntityFireLingering.class, remap = false)
public abstract class MixinFlamerPuddle {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/extprop/HbmLivingProps;getData(Lnet/minecraft/world/entity/LivingEntity;)Lcom/hbm/extprop/HbmLivingProps;"))
    private HbmLivingProps gunfeel$lights(LivingEntity living, Operation<HbmLivingProps> data) {
        FlamerHits.puddleOn((EntityFireLingering) (Object) this, living);
        return data.call(living);
    }
}
