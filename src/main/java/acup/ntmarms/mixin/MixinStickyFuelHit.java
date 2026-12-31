package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.ntmarms.fire.StickyFuel;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

// Server: a flamethrower's napalm or balefire hitting a living thing sticks to it (StickyFuel), hitting a block lies
// there in lumps (FireLumps), before NTM's own onImpact (which sets it burning, lays its lingering fire, as before); in
// flight it drops lumps (FireLumps)
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinStickyFuelHit {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void ntmarms$stick(HitResult mop, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (self.level().isClientSide()) return;
        // the stand: where the server's bullet hit, held against where its stream ended on the client
        if (acup.ntmarms.ParticleStandHooks.ON) StickyFuel.standImpact(self, mop);
        if (mop instanceof EntityHitResult hit) StickyFuel.hit(self, hit);
        else if (mop instanceof net.minecraft.world.phys.BlockHitResult hit) acup.ntmarms.fire.FireLumps.impact(self, hit);
    }

    // its tick flown: a drop may break off it (FireLumps)
    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$shed(CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (!self.level().isClientSide()) acup.ntmarms.fire.FireLumps.flight(self);
    }
}
