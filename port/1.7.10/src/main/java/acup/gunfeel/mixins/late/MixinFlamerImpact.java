package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.FlamerHits;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;

// a flamer pair's bullet (a hand flamer's stream, the Daybreaker's) hits a living thing (the server, before NTM's
// ignition and hurt): where on the stream it was (FlamerHits)
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinFlamerImpact {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$streamHit(MovingObjectPosition mop, CallbackInfo ci) {
        EntityBulletBaseMK4 self = (EntityBulletBaseMK4) (Object) this;
        if (self.worldObj.isRemote || mop == null || !(mop.entityHit instanceof EntityLivingBase living)) return;
        if (FlamerHits.pairs(self)) FlamerHits.impact(self, living);
    }
}
