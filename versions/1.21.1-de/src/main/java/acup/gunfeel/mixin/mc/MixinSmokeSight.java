package acup.gunfeel.mixin.mc;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 1.21.1's copy (the shared one is 26.2's): a mob's line of sight ends in thick smoke (acup.gunfeel.smoke.SmokeSight,
// behind a server key). 1.21.1's hasLineOfSight takes the target alone and looks at its eyes, which 26.2 hands over.
@Mixin(LivingEntity.class)
public abstract class MixinSmokeSight {
    @Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"), cancellable = true)
    private void gunfeel$smoke(Entity target, CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ()) return;
        if (acup.gunfeel.smoke.SmokeSight.hides((LivingEntity) (Object) this, target, target.getEyeY())) ci.setReturnValue(false);
    }
}
