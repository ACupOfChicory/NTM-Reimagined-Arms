package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.FireLumps;
import acup.gunfeel.fire.StickyFuel;
import net.minecraft.util.MovingObjectPosition;

// Server: a flamethrower's napalm or balefire hitting a living thing sticks to it (StickyFuel), hitting a block lies
// there in lumps (FireLumps), before NTM's own onImpact (which sets it burning, lays its lingering fire, as before); in
// flight it drops lumps (FireLumps)
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinStickyFuelHit {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$stick(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = (EntityBulletBaseMK4) (Object) this;
        if (self.worldObj.isRemote || mop == null) return;
        if (mop.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) StickyFuel.hit(self, mop.entityHit);
        else FireLumps.impact(self, mop);
    }

    // its tick flown: a drop may break off it (FireLumps)
    @Inject(method = "onUpdate", at = @At("RETURN"), remap = true)
    private void gunfeel$shed(CallbackInfo ci) {
        EntityBulletBaseMK4 self = (EntityBulletBaseMK4) (Object) this;
        if (!self.worldObj.isRemote) FireLumps.flight(self);
    }
}
