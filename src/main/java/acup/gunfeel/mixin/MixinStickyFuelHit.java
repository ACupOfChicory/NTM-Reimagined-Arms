package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.StickyFuel;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Server: a flamethrower's napalm or balefire hitting a living thing sticks to it (StickyFuel), before NTM's own
// onImpact (which sets it burning as before)
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinStickyFuelHit {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$stick(HitResult mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = (EntityBulletBaseMK4) (Object) this;
        if (!self.level().isClientSide() && mop instanceof EntityHitResult hit) StickyFuel.hit(self, hit);
    }
}
