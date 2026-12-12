package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.fire.VoxelFire;

// NTM's flame bullet's client tick: FireStream knows it (the stream drawn on it) and the flame it makes then is the
// stream's (MixinFireFlame does not draw it while ours is drawn)
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinFireBullet {
    @Unique
    private boolean gunfeel$flame;

    @Inject(method = "onUpdate", at = @At("HEAD"), remap = true)
    private void gunfeel$streamIn(CallbackInfo ci) {
        EntityBulletBaseMK4 self = (EntityBulletBaseMK4) (Object) this;
        gunfeel$flame = self.worldObj.isRemote && VoxelFire.bulletTick(self);
        if (gunfeel$flame) VoxelFire.streaming++;
    }

    @Inject(method = "onUpdate", at = @At("RETURN"), remap = true)
    private void gunfeel$streamOut(CallbackInfo ci) {
        if (gunfeel$flame) VoxelFire.streaming--;
        gunfeel$flame = false;
    }
}
