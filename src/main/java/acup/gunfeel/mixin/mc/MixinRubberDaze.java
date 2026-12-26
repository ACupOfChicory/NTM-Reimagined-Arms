package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ammo.RubberServerBase;
import net.minecraft.world.entity.LivingEntity;

// A mob dazed by a rubber slug: immobile to the game, so its mind and its legs rest while the push still carries it
@Mixin(LivingEntity.class)
public abstract class MixinRubberDaze {
    @Inject(method = "isImmobile", at = @At("RETURN"), cancellable = true)
    private void gunfeel$dazed(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity e = (LivingEntity) (Object) this;
        // the client's entities are equal to the server's by their ids
        if (!cir.getReturnValueZ() && !e.level().isClientSide() && RubberServerBase.dazed(e)) cir.setReturnValue(true);
    }
}
