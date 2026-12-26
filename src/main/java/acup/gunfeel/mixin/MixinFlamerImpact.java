package acup.gunfeel.mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.fire.FlamerHits;

// a flamer pair's bullet (a hand flamer's stream, the Daybreaker's) hits a living thing (the server, before NTM's ignition and hurt): where on the stream it
// was, the pair's burning left on it (FlamerHits)
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinFlamerImpact {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$streamHit(HitResult hit, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (self.level().isClientSide() || !(hit instanceof EntityHitResult e) || !(e.getEntity() instanceof LivingEntity living)) return;
        acup.gunfeel.HurtDoor.touched(living, self);
        if (FlamerHits.pairs(self)) FlamerHits.impact(self, living);
    }
}
